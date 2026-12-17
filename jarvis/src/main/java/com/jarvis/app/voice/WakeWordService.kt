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
            ACTION_PAUSE -> pauseFor(PAUSE_MS)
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
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (!locked && canShowWindow(this)) {
            try {
                startActivity(CaptureActivity.intent(this, CaptureActivity.MODE_VOICE).putExtra(EXTRA_FROM_WAKE, true))
                return
            } catch (e: Exception) {
                // Android no dejo abrir la ventana: se responde solo con la voz.
            }
        }
        listenHeadless()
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
