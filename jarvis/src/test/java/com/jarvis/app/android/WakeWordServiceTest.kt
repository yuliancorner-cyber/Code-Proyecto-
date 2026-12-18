package com.jarvis.app.android

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jarvis.app.capture.CaptureActivity
import com.jarvis.app.data.AppGraph
import com.jarvis.app.reminders.Notifications
import com.jarvis.app.voice.WakeScorer
import com.jarvis.app.voice.WakeWordDetectorTest
import com.jarvis.app.voice.WakeWordService
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAudioRecord
import org.robolectric.shadows.ShadowSettings
import org.robolectric.shadows.ShadowSpeechRecognizer
import kotlin.math.sqrt

/**
 * El servicio de "Hey Jarvis" en un Android simulado: se le da el clip real
 * "Hey Jarvis" por el microfono simulado y se comprueba lo que hace al oirlo.
 *
 * Los modelos ONNX no pueden cargarse dentro de Robolectric, asi que aqui el
 * detector es uno sencillo que reacciona a la voz (energia del audio); el
 * detector real se prueba aparte con los mismos clips (WakeWordDetectorTest).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WakeWordServiceTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val context: Context = app
    private var controller: ServiceController<WakeWordService>? = null

    /** Detector de prueba: "oye" la frase cuando hay voz (energia alta). */
    private class EnergyScorer : WakeScorer {
        var chunks = 0
        override fun process(chunk: ShortArray): Float {
            chunks++
            val rms = sqrt(chunk.sumOf { it.toDouble() * it } / chunk.size)
            return if (rms > 1_000) 0.95f else 0.01f
        }
        override fun reset() = Unit
        override fun close() = Unit
    }

    private val scorer = EnergyScorer()

    @Before
    fun setUp() {
        AppGraph.settings.update { it.copy(setupDone = true, wakeWordEnabled = true) }
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)
        WakeWordService.scorerFactory = { scorer }
        WakeWordService.windowFailures = 0
        WakeWordService.lastBlockedHintAt = 0
        CaptureActivity.lastShownAt = 0
        com.jarvis.app.alarm.Speaker.resetForTests()
        shadowOf(context.getSystemService(android.app.KeyguardManager::class.java)).setKeyguardLocked(false)
        // El microfono simulado "escucha" el clip real y despues silencio.
        val clip = WakeWordDetectorTest.readWav("hey_jarvis_ryan")
        var position = 0
        ShadowAudioRecord.setSource(object : ShadowAudioRecord.AudioRecordSource {
            override fun readInShortArray(audioData: ShortArray, offsetInShorts: Int, shortsToRead: Int, isBlocking: Boolean): Int {
                for (i in 0 until shortsToRead) {
                    audioData[offsetInShorts + i] = if (position < clip.size) clip[position++] else 0
                }
                Thread.sleep(2)
                return shortsToRead
            }
        })
    }

    @After
    fun tearDown() {
        controller?.destroy()
        ShadowAudioRecord.clearSource()
        WakeWordService.scorerFactory = { com.jarvis.app.voice.WakeWordDetector.fromAssets(it) }
    }

    private fun start(): WakeWordService {
        val c = Robolectric.buildService(
            WakeWordService::class.java,
            Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_START)
        ).create().startCommand(0, 1)
        controller = c
        return c.get()
    }

    private fun waitFor(what: String, timeoutMs: Long = 15_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("Timed out waiting for: $what")
    }

    @Test
    fun `it listens in the foreground with a clear notification`() {
        val service = start()
        assertTrue(WakeWordService.isRunning)
        val n: Notification = shadowOf(service).lastForegroundNotification
        assertEquals("Listening for “Hey Jarvis”", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals(Notifications.CHANNEL_WAKE, n.channelId)
        assertEquals(listOf("Turn off"), n.actions.map { it.title.toString() })
    }

    @Test
    fun `hearing Hey Jarvis opens the voice window`() {
        ShadowSettings.setCanDrawOverlays(true)
        start()
        waitFor("the voice window to open") {
            val started = shadowOf(app).nextStartedActivity
            started != null && started.component?.className == CaptureActivity::class.java.name &&
                started.getStringExtra(CaptureActivity.EXTRA_MODE) == CaptureActivity.MODE_VOICE &&
                started.getBooleanExtra(WakeWordService.EXTRA_FROM_WAKE, false)
        }
        assertTrue("it listened to the microphone", scorer.chunks > 10)
    }

    private fun addRecognizer() {
        val service = ComponentName("com.google.android.tts", "com.google.android.speech.RecognitionService")
        shadowOf(context.packageManager).addServiceIfNotPresent(service)
        shadowOf(context.packageManager).addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))
    }

    private fun notifications() = shadowOf(context.getSystemService(NotificationManager::class.java))

    private fun waitForVoiceWindow() = waitFor("the voice window to be started") {
        val started = shadowOf(app).nextStartedActivity
        started != null && started.component?.className == CaptureActivity::class.java.name
    }

    @Test
    fun `if the phone blocks the window, it still listens by voice and says how to fix it`() {
        ShadowSettings.setCanDrawOverlays(true)
        addRecognizer()
        start()
        waitForVoiceWindow()
        // La ventana nunca llega a mostrarse (asi lo bloquea HyperOS, sin avisar).
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
        waitFor("JARVIS to listen by voice") { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
        assertEquals(1, WakeWordService.windowFailures)
        val hint = notifications().getNotification(Notifications.ID_WAKE_BLOCKED)
        assertEquals("JARVIS couldn't open its voice screen", hint.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals(
            "Listening… say your command.",
            notifications().getNotification(Notifications.ID_VOICE_REPLY).extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        )
    }

    @Test
    fun `when the window opens in time there is no fallback`() {
        ShadowSettings.setCanDrawOverlays(true)
        start()
        waitForVoiceWindow()
        CaptureActivity.lastShownAt = System.currentTimeMillis() + 1_000
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3))
        assertEquals(0, WakeWordService.windowFailures)
        assertEquals(null, notifications().getNotification(Notifications.ID_WAKE_BLOCKED))
    }

    @Test
    @Config(sdk = [33])
    fun `with the phone locked it opens the voice screen over the lock screen`() {
        shadowOf(context.getSystemService(android.app.KeyguardManager::class.java)).setKeyguardLocked(true)
        start()
        waitFor("the full-screen notification") { notifications().getNotification(Notifications.ID_VOICE_WINDOW) != null }
        val n = notifications().getNotification(Notifications.ID_VOICE_WINDOW)
        assertEquals(Notifications.CHANNEL_VOICE, n.channelId)
        val opens = shadowOf(n.fullScreenIntent).savedIntent
        assertEquals(CaptureActivity::class.java.name, opens.component?.className)
        assertEquals(CaptureActivity.MODE_VOICE, opens.getStringExtra(CaptureActivity.EXTRA_MODE))
        assertTrue(opens.getBooleanExtra(WakeWordService.EXTRA_FROM_WAKE, false))
    }

    @Test
    fun `on Xiaomi without the pop-up permission it answers by voice right away`() {
        org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build::class.java, "MANUFACTURER", "Xiaomi")
        try {
            ShadowSettings.setCanDrawOverlays(true)
            addRecognizer()
            shadowOf(context.getSystemService(android.app.AppOpsManager::class.java))
                .setMode(10021, android.os.Process.myUid(), context.packageName, android.app.AppOpsManager.MODE_IGNORED)
            assertEquals(false, com.jarvis.app.voice.XiaomiPermissions.backgroundPopups(context))
            start()
            waitFor("JARVIS to listen by voice") { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
            assertEquals(null, shadowOf(app).nextStartedActivity) // ni lo intenta: perderia tu orden
            assertNotNull(notifications().getNotification(Notifications.ID_WAKE_BLOCKED))
        } finally {
            org.robolectric.util.ReflectionHelpers.setStaticField(android.os.Build::class.java, "MANUFACTURER", "robolectric")
        }
    }

    @Test
    fun `without permission to show a window it answers by voice`() {
        ShadowSettings.setCanDrawOverlays(false)
        val service = ComponentName("com.google.android.tts", "com.google.android.speech.RecognitionService")
        shadowOf(context.packageManager).addServiceIfNotPresent(service)
        shadowOf(context.packageManager).addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))

        start()
        waitFor("JARVIS to listen for the command") { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
        val recognizer = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        recognizer.triggerOnResults(Bundle().apply {
            putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf("agrega a tareas llamar a mamá"))
        })
        waitFor("the task to be created") { runBlocking { AppGraph.repo.tasks.all().isNotEmpty() } }
        assertEquals("Llamar a mamá", runBlocking { AppGraph.repo.tasks.all().single().title })

        val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
        waitFor("the spoken reply to be shown") {
            notifications.getNotification(Notifications.ID_VOICE_REPLY)?.extras?.getCharSequence(Notification.EXTRA_TEXT)
                ?.startsWith("Done") == true
        }
        val reply = notifications.getNotification(Notifications.ID_VOICE_REPLY)
        assertTrue(reply.extras.getCharSequence(Notification.EXTRA_TEXT).toString().startsWith("Done. I added the task."))
    }

    @Test
    fun `it does not start when switched off or without the microphone`() {
        AppGraph.settings.update { it.copy(wakeWordEnabled = false) }
        start()
        assertFalse(WakeWordService.isRunning)

        AppGraph.settings.update { it.copy(wakeWordEnabled = true) }
        shadowOf(app).denyPermissions(Manifest.permission.RECORD_AUDIO)
        start()
        assertFalse(WakeWordService.isRunning)
    }

    @Test
    fun `turn off from the notification disables it`() {
        start()
        controller!!.get().onStartCommand(
            Intent(context, WakeWordService::class.java).setAction(WakeWordService.ACTION_DISABLE), 0, 2
        )
        assertFalse(AppGraph.settings.value.wakeWordEnabled)
        assertFalse(WakeWordService.isRunning)
    }

    @Test
    fun `after a restart it asks to open the app`() {
        WakeWordService.showRestartHint(context)
        val n = shadowOf(context.getSystemService(NotificationManager::class.java)).getNotification(Notifications.ID_WAKE_RESTART)
        assertNotNull(n)
        assertEquals("Tap to turn “Hey Jarvis” back on", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
    }
}
