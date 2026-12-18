package com.jarvis.app.voice

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings as AndroidSettings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jarvis.app.R
import com.jarvis.app.alarm.Speaker
import com.jarvis.app.alarm.VoiceStyle
import com.jarvis.app.capture.CaptureActivity
import com.jarvis.app.capture.Dictation
import com.jarvis.app.capture.VoiceActions
import com.jarvis.app.data.AppGraph
import com.jarvis.app.reminders.Notifications
import kotlinx.coroutines.launch

/**
 * "Hey Jarvis": escucha el microfono en segundo plano (sin internet) y, al oir
 * la frase, abre la ventana de voz de JARVIS para que digas tu orden.
 *
 *  - Es un "servicio en primer plano" de tipo microfono: mientras funciona hay
 *    una notificacion fija y Android muestra el indicador de microfono.
 *  - El audio NUNCA sale del celular: solo los modelos de openWakeWord lo
 *    escuchan para reconocer la frase. Lo que dices DESPUES lo transcribe el
 *    reconocimiento de voz de Android, como cuando tocas el microfono.
 *  - Si el celular esta bloqueado o JARVIS no puede mostrar su ventana
 *    encima de otras apps, responde solo con la voz (y una notificacion).
 */
class WakeWordService : Service() {

    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var running = false

    @Volatile
    private var paused = false

    @Volatile
    private var resumeAt = 0L

    private var worker: Thread? = null
    private var dictation: Dictation? = null
    private var speaker: Speaker? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                // La ventana de voz se abrio: ella usa el microfono.
                main.removeCallbacksAndMessages(WINDOW_CHECK)
                dictation?.destroy()
                dictation = null
                pauseFor(PAUSE_MS)
            }
            ACTION_RESUME -> resume()
            ACTION_STOP -> {
                stopEverything()
                return START_NOT_STICKY
            }
            ACTION_DISABLE -> {
                AppGraph.settings.update { it.copy(wakeWordEnabled = false) }
                stopEverything()
                return START_NOT_STICKY
            }
            // ACTION_START, o Android reinicio el servicio.
            else -> {
                if (!canListen(this)) {
                    stopEverything()
                    return START_NOT_STICKY
                }
                try {
                    startForegroundCompat()
                } catch (e: Exception) {
                    // Android no deja usar el microfono desde segundo plano (p. ej. tras
                    // reiniciar el celular): hay que abrir la app una vez.
                    showRestartHint(this)
                    stopEverything()
                    return START_NOT_STICKY
                }
                startWorker()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        isRunning = false
        worker?.interrupt()
        dictation?.destroy()
        speaker?.shutdown()
        super.onDestroy()
    }

    // ------------------------------------------------------------- Escucha

    private fun startWorker() {
        if (running) return
        running = true
        isRunning = true
        worker = Thread({ listenLoop() }, "jarvis-wakeword").apply {
            isDaemon = true
            start()
        }
    }

    @SuppressLint("MissingPermission")
    private fun listenLoop() {
        val scorer = try {
            scorerFactory(this)
        } catch (e: Throwable) {
            main.post {
                showStatus("“Hey Jarvis” couldn't start on this phone.")
                stopEverything()
            }
            return
        }
        var record: AudioRecord? = null
        val chunk = ShortArray(WakeWordDetector.CHUNK)
        var lastWake = 0L
        try {
            while (running) {
                if (paused) {
                    record = release(record)
                    if (resumeAt in 1..System.currentTimeMillis()) resume()
                    Thread.sleep(150)
                    continue
                }
                if (record == null) {
                    record = openMic()
                    if (record == null) {
                        Thread.sleep(2_000)
                        continue
                    }
                    scorer.reset()
                }
                val read = record.read(chunk, 0, chunk.size)
                if (read < chunk.size) {
                    if (read < 0) record = release(record) // microfono perdido: se reabre
                    continue
                }
                // No escuchar mientras JARVIS habla (su propia voz no lo activa).
                if (Speaker.isSpeaking) continue

                val score = scorer.process(chunk)
                val now = System.currentTimeMillis()
                if (score >= AppGraph.settings.value.wakeWordThreshold && now - lastWake > COOLDOWN_MS) {
                    lastWake = now
                    pauseFor(PAUSE_MS)
                    record = release(record)
                    main.post { onWake() }
                }
            }
        } catch (e: InterruptedException) {
            // Se esta cerrando el servicio.
        } finally {
            release(record)
            scorer.close()
        }
    }

    @SuppressLint("MissingPermission")
    private fun openMic(): AudioRecord? {
        val min = AudioRecord.getMinBufferSize(
            WakeWordDetector.SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        return try {
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                WakeWordDetector.SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(min, WakeWordDetector.CHUNK * 2 * 4)
            )
            if (record.state != AudioRecord.STATE_INITIALIZED) {
                record.release()
                return null
            }
            record.startRecording()
            record
        } catch (e: Exception) {
            null
        }
    }

    private fun release(record: AudioRecord?): AudioRecord? {
        try {
            record?.stop()
        } catch (e: Exception) {
            // Ya estaba detenido.
        }
        record?.release()
        return null
    }

    private fun pauseFor(ms: Long) {
        paused = true
        resumeAt = System.currentTimeMillis() + ms
    }

    private fun resume() {
        paused = false
        resumeAt = 0
    }

    // ------------------------------------------------- "Hey Jarvis" oido

    private fun onWake() {
        if (!running) return
        acknowledge()
        val wokeAt = System.currentTimeMillis()
        val route = WakeRoute.choose(
            locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true,
            overlay = canShowWindow(this),
            xiaomiPopups = XiaomiPermissions.backgroundPopups(this),
            fullScreen = canUseFullScreen(this),
            recentFailures = windowFailures
        )
        when (route) {
            WakeRoute.WINDOW -> try {
                startActivity(voiceIntent(this))
            } catch (e: Exception) {
                windowFailed()
                return
            }
            WakeRoute.OVER_LOCK_SCREEN -> if (!showOverLockScreen()) {
                listenHeadless()
                return
            }
            WakeRoute.VOICE_ONLY -> {
                if (XiaomiPermissions.backgroundPopups(this) == false || windowFailures >= WakeRoute.MAX_FAILURES) showBlockedHint()
                listenHeadless()
                return
            }
        }
        // Android (o Xiaomi) puede bloquear la ventana SIN avisar: si no
        // aparece enseguida, JARVIS te escucha igual, solo con la voz.
        val wait = if (route == WakeRoute.OVER_LOCK_SCREEN) LOCKED_CHECK_MS else WINDOW_CHECK_MS
        main.postAtTime({
            if (running && CaptureActivity.lastShownAt < wokeAt) windowFailed()
        }, WINDOW_CHECK, android.os.SystemClock.uptimeMillis() + wait)
    }

    /** La ventana no se abrio: avisa como arreglarlo y escucha solo con la voz. */
    private fun windowFailed() {
        windowFailures++
        NotificationManagerCompat.from(this).cancel(Notifications.ID_VOICE_WINDOW)
        showBlockedHint()
        // Un segundo bip: "no pude abrir la ventana, pero te escucho".
        acknowledge()
        listenHeadless()
    }

    /** Notificacion de pantalla completa: con el celular bloqueado abre la ventana encima. */
    private fun showOverLockScreen(): Boolean {
        if (!Notifications.enabled(this)) return false
        val screen = PendingIntent.getActivity(
            this, 41, voiceIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, Notifications.CHANNEL_VOICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(Notifications.ACCENT)
            .setContentTitle("JARVIS is listening")
            .setContentText("Say your command.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(30_000)
            .setContentIntent(screen)
            .setFullScreenIntent(screen, true)
            .build()
        return try {
            NotificationManagerCompat.from(this).notify(Notifications.ID_VOICE_WINDOW, n)
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /** "JARVIS no pudo abrir su ventana": como mucho una vez cada 6 horas. */
    private fun showBlockedHint() {
        val now = System.currentTimeMillis()
        if (now - lastBlockedHintAt < 6 * 60 * 60_000L || !Notifications.enabled(this)) return
        lastBlockedHintAt = now
        val fix = PendingIntent.getActivity(
            this, 42, XiaomiPermissions.settingsIntent(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (XiaomiPermissions.isXiaomi()) {
            "Xiaomi blocked it. Tap › Other permissions › allow “Display pop-up windows while running in the background” " +
                "and “Show on Lock screen”. Until then JARVIS answers by voice."
        } else {
            "Tap › allow JARVIS to appear over other apps. Until then JARVIS answers by voice."
        }
        val n = NotificationCompat.Builder(this, Notifications.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(Notifications.ACCENT)
            .setContentTitle("JARVIS couldn't open its voice screen")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(fix)
            .build()
        try {
            NotificationManagerCompat.from(this).notify(Notifications.ID_WAKE_BLOCKED, n)
        } catch (e: SecurityException) {
            // Sin permiso de notificaciones.
        }
    }

    /** Un "bip" corto para avisar que JARVIS te escucha. */
    private fun acknowledge() {
        try {
            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70).apply {
                startTone(ToneGenerator.TONE_PROP_ACK, 150)
                main.postDelayed({ release() }, 400)
            }
        } catch (e: Exception) {
            // Sin sonido no pasa nada.
        }
    }

    /** Sin ventana: escucha la orden, la ejecuta y responde en voz alta. */
    private fun listenHeadless() {
        dictation?.destroy()
        val voice = speaker ?: Speaker(this, asAlarm = false).also { speaker = it }
        val d = Dictation(
            this,
            onListening = { },
            onPartial = { },
            onResult = { text ->
                AppGraph.scope.launch {
                    val result = VoiceActions.run(text)
                    showStatus(result.spoken.joinToString(" ") + (result.detail?.let { "\n$it" } ?: ""), reply = true)
                    voice.speak(result.spoken, VoiceStyle.from(AppGraph.settings.value, result.spanish))
                    main.post { resume() }
                }
            },
            onError = { message ->
                showStatus(message, reply = true)
                resume()
            }
        )
        dictation = d
        showStatus("Listening… say your command.")
        d.start(AppGraph.settings.value.voiceLanguage)
    }

    // -------------------------------------------------------- Notificaciones

    private fun startForegroundCompat() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
        ServiceCompat.startForeground(this, Notifications.ID_WAKE, listeningNotification(), type)
    }

    private fun listeningNotification(): Notification {
        val disable = PendingIntent.getService(
            this, 40, Intent(this, WakeWordService::class.java).setAction(ACTION_DISABLE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, Notifications.CHANNEL_WAKE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(Notifications.ACCENT)
            .setContentTitle("Listening for “Hey Jarvis”")
            .setContentText("Your voice stays on this phone until you say it.")
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(Notifications.openApp(this))
            .addAction(0, "Turn off", disable)
            .build()
    }

    private fun showStatus(text: String, reply: Boolean = false) {
        if (!Notifications.enabled(this)) return
        val n = NotificationCompat.Builder(this, Notifications.CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(Notifications.ACCENT)
            .setContentTitle("JARVIS")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(if (reply) 60_000 else 0)
            .setContentIntent(Notifications.openApp(this))
            .build()
        try {
            NotificationManagerCompat.from(this).notify(Notifications.ID_VOICE_REPLY, n)
        } catch (e: SecurityException) {
            // Sin permiso de notificaciones.
        }
    }

    private fun stopEverything() {
        running = false
        isRunning = false
        worker?.interrupt()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val ACTION_START = "com.jarvis.app.action.WAKE_START"
        const val ACTION_STOP = "com.jarvis.app.action.WAKE_STOP"
        const val ACTION_DISABLE = "com.jarvis.app.action.WAKE_DISABLE"
        const val ACTION_PAUSE = "com.jarvis.app.action.WAKE_PAUSE"
        const val ACTION_RESUME = "com.jarvis.app.action.WAKE_RESUME"
        const val EXTRA_FROM_WAKE = "fromWake"

        /** Cuanto se espera a que aparezca la ventana antes de seguir solo con la voz. */
        private const val WINDOW_CHECK_MS = 1_500L
        private const val LOCKED_CHECK_MS = 2_500L
        private val WINDOW_CHECK = Any()

        /** Veces seguidas que la ventana no se abrio (se reinicia al abrir la app). */
        @Volatile
        var windowFailures = 0

        /** Para no repetir el aviso de "no pude abrir la ventana" (internal: pruebas). */
        @Volatile
        internal var lastBlockedHintAt = 0L

        /** La ventana de voz, abierta por "Hey Jarvis". */
        fun voiceIntent(context: Context): Intent =
            CaptureActivity.intent(context, CaptureActivity.MODE_VOICE).putExtra(EXTRA_FROM_WAKE, true)

        /** ¿Puede abrir una ventana encima del bloqueo (Android 14+ lo pide aparte)? */
        fun canUseFullScreen(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                context.getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()

        /** Tras una deteccion no se vuelve a activar en este tiempo. */
        private const val COOLDOWN_MS = 3_000L

        /** Pausa maxima (p. ej. mientras la ventana de voz usa el microfono). */
        private const val PAUSE_MS = 60_000L

        @Volatile
        var isRunning = false
            private set

        /** Crea el detector. Las pruebas lo cambian por uno falso. */
        @Volatile
        var scorerFactory: (Context) -> WakeScorer = { WakeWordDetector.fromAssets(it) }

        fun hasMicPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

        fun canListen(context: Context): Boolean =
            AppGraph.settings.value.wakeWordEnabled && hasMicPermission(context)

        /** ¿Puede JARVIS abrir su ventana encima de otras apps? */
        fun canShowWindow(context: Context): Boolean = AndroidSettings.canDrawOverlays(context)

        /** Empieza a escuchar. Llamar solo con la app en pantalla (lo exige Android). */
        fun start(context: Context) {
            if (!canListen(context)) return
            try {
                ContextCompat.startForegroundService(
                    context, Intent(context, WakeWordService::class.java).setAction(ACTION_START)
                )
            } catch (e: Exception) {
                // Android no dejo iniciarlo ahora: se intentara al volver a abrir la app.
            }
        }

        /** Al abrir la app: si esta activado y no escucha, que escuche. */
        fun ensure(context: Context) {
            // Quizas arreglaste los permisos: se vuelve a intentar abrir la ventana.
            windowFailures = 0
            if (!isRunning) start(context)
        }

        fun stop(context: Context) = send(context, ACTION_STOP)

        /** Suelta el microfono un rato (la ventana de voz lo necesita). */
        fun pause(context: Context) = send(context, ACTION_PAUSE)

        fun resume(context: Context) = send(context, ACTION_RESUME)

        private fun send(context: Context, action: String) {
            if (!isRunning) return
            try {
                context.startService(Intent(context, WakeWordService::class.java).setAction(action))
            } catch (e: Exception) {
                // La app no esta en pantalla: el servicio se reanuda solo al acabar la pausa.
            }
        }

        /** Tras reiniciar el celular Android no deja escuchar hasta abrir la app. */
        fun showRestartHint(context: Context) {
            if (!Notifications.enabled(context)) return
            val n = NotificationCompat.Builder(context, Notifications.CHANNEL_REMINDERS)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(Notifications.ACCENT)
                .setContentTitle("Tap to turn “Hey Jarvis” back on")
                .setContentText("Android needs you to open JARVIS once after restarting the phone.")
                .setAutoCancel(true)
                .setContentIntent(Notifications.openApp(context))
                .build()
            try {
                NotificationManagerCompat.from(context).notify(Notifications.ID_WAKE_RESTART, n)
            } catch (e: SecurityException) {
                // Sin permiso de notificaciones.
            }
        }
    }
}
