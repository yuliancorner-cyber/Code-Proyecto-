package com.jarvis.app.android

import android.Manifest
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.widget.TextView
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.jarvis.app.R
import com.jarvis.app.capture.CaptureActivity
import com.jarvis.app.capture.CaptureWidget
import com.jarvis.app.ai.AiException
import com.jarvis.app.ai.AiReply
import com.jarvis.app.capture.VoiceActions
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Task
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSpeechRecognizer
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Captura rapida en un Android simulado: ordenes de voz, la ventana de
 * captura (escribir, dictar, compartir) y el widget.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h900dp-xhdpi")
class CaptureTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val context: Context = app
    private val repo get() = AppGraph.repo
    private val today: LocalDate get() = LocalDate.now()

    @After
    fun tearDown() {
        VoiceActions.askAi = null
    }

    private fun waitFor(what: String, timeoutMs: Long = 15_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        throw AssertionError("Timed out waiting for: $what")
    }

    private fun waitForText(text: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    // ----------------------------------------------------- Ordenes de voz

    @Test
    fun `voice adds a task with date, time and reminder, and undo removes it`() = runBlocking {
        val now = LocalDateTime.of(2026, 12, 16, 10, 0)
        val result = VoiceActions.run(
            "Oye Jarvis, agrega a tareas buscar información sobre redes neuronales mañana a las 3",
            now
        )
        assertEquals(listOf("Done. I added the task for tomorrow at 3:00 PM."), result.spoken)
        val task = repo.tasks.all().single()
        assertEquals("Buscar información sobre redes neuronales", task.title)
        assertEquals(now.toLocalDate().plusDays(1).toEpochDay(), task.dueDate)
        assertEquals(15 * 60, task.dueMinutes)
        assertEquals(0, task.reminderBefore)

        result.undo!!.invoke()
        assertTrue(repo.tasks.all().isEmpty())
    }

    @Test
    fun `voice notes, habits and questions`() = runBlocking {
        val note = VoiceActions.run("anota que el libro Deep Work es muy bueno")
        assertEquals(listOf("Got it. I saved that in your Inbox."), note.spoken)
        assertEquals("El libro Deep Work es muy bueno", repo.notes.all().single().body)

        val day = today.toEpochDay()
        val water = VoiceActions.run("tomé dos vasos de agua")
        assertEquals(listOf("Water: 2 of 8 glasses."), water.spoken)
        val waterId = repo.habits.all().first { it.name == "Water" }.id
        assertEquals(2, repo.habits.check(waterId, day)?.count)
        water.undo!!.invoke()
        assertNull(repo.habits.check(waterId, day))

        val reading = VoiceActions.run("marca lectura")
        assertEquals(listOf("Done. Reading is checked for today."), reading.spoken)

        val status = VoiceActions.run("¿cómo voy con mis hábitos?")
        assertTrue(status.spoken.single(), status.spoken.single().startsWith("You've done 1 of 10 habits today. Still to do: Go to Sleep early, Diary,"))

        val summary = VoiceActions.run("¿qué tengo hoy?")
        assertTrue(summary.spoken.first().startsWith("Good"))
    }

    @Test
    fun `unknown phrases go to the AI when there is one, otherwise to the inbox`() = runBlocking {
        val saved = VoiceActions.run("la reunión fue muy productiva")
        assertTrue(saved.spoken.single().contains("saved it as a note"))
        assertEquals("la reunión fue muy productiva", repo.notes.all().single().body)

        VoiceActions.askAi = { question, _ -> AiReply("**Respuesta:** preguntaste $question", "Test AI") }
        val answered = VoiceActions.run("Jarvis, ¿cuál es la capital de Francia?")
        assertEquals(listOf("Respuesta: preguntaste ¿cuál es la capital de Francia?"), answered.spoken)
        assertTrue(answered.spanish)
        assertEquals("Test AI", answered.aiSource)
        assertEquals(1, repo.notes.all().size)

        // IA apagada (devuelve null): a la bandeja, como antes.
        VoiceActions.askAi = { _, _ -> null }
        VoiceActions.run("otra idea")
        assertEquals(2, repo.notes.all().size)

        // Si la IA falla, se explica por que y no se pierde nada: va a la bandeja.
        VoiceActions.askAi = { _, _ -> throw AiException("No internet connection (or the service address is wrong).") }
        val failed = VoiceActions.run("otra idea suelta")
        assertEquals(
            listOf("No internet connection (or the service address is wrong).", "I saved it as a note in your Inbox."),
            failed.spoken
        )
        assertEquals(3, repo.notes.all().size)
        VoiceActions.askAi = { _, _ -> throw IllegalStateException("boom") }
        assertEquals("The AI failed.", VoiceActions.run("una mas").spoken.first())
    }

    // ------------------------------------------------ Ventana de captura

    @Test
    fun `sharing text from another app saves it as a note`() {
        AppGraph.settings.update { it.copy(setupDone = true) }
        val intent = Intent(context, CaptureActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Deep work tips")
            .putExtra(Intent.EXTRA_TEXT, "https://example.com/deep-work")
        ActivityScenario.launch<CaptureActivity>(intent).use {
            waitForText("Save note")
            compose.onNodeWithText("Deep work tips\nhttps://example.com/deep-work").assertExists()
            compose.onRoot().captureRoboImage("build/screenshots/13-capture-share.png")
            compose.onNodeWithText("Save note").performClick()
            waitFor("the shared note to be saved") { runBlocking { repo.notes.all().isNotEmpty() } }
            assertEquals("Deep work tips\nhttps://example.com/deep-work", runBlocking { repo.notes.all().single().body })
        }
    }

    @Test
    fun `typing a task understands the date and time`() {
        ActivityScenario.launch<CaptureActivity>(CaptureActivity.intent(context, CaptureActivity.MODE_TASK)).use {
            waitForText("Add task")
            compose.onNode(hasSetTextAction()).performTextInput("Llamar al banco mañana a las 3")
            waitForText("📅 Tomorrow · 3:00 PM")
            compose.onRoot().captureRoboImage("build/screenshots/14-capture-task.png")
            compose.onNodeWithText("Add task").performClick()
            waitFor("the task to be saved") { runBlocking { repo.tasks.all().isNotEmpty() } }
            val task: Task = runBlocking { repo.tasks.all().single() }
            assertEquals("Llamar al banco", task.title)
            assertEquals(today.plusDays(1).toEpochDay(), task.dueDate)
            assertEquals(15 * 60, task.dueMinutes)
        }
    }

    @Test
    fun `talking to JARVIS runs the command`() {
        // Hay un servicio de reconocimiento de voz y permiso de microfono.
        val service = ComponentName("com.google.android.tts", "com.google.android.speech.RecognitionService")
        shadowOf(context.packageManager).addServiceIfNotPresent(service)
        shadowOf(context.packageManager).addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))
        shadowOf(app).grantPermissions(Manifest.permission.RECORD_AUDIO)

        ActivityScenario.launch<CaptureActivity>(CaptureActivity.intent(context, CaptureActivity.MODE_VOICE)).use {
            waitForText("LISTENING")
            waitFor("JARVIS to start listening") { ShadowSpeechRecognizer.getLatestSpeechRecognizer() != null }
            val recognizer = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
            assertEquals("es-CO", recognizer.lastRecognizerIntent.getStringExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE))
            // Pantalla completa: el orbe escucha el volumen de tu voz.
            compose.onNodeWithContentDescription("Stop listening").assertExists()
            compose.runOnIdle { recognizer.triggerOnRmsChanged(8f) }
            compose.onRoot().captureRoboImage("build/screenshots/15-capture-voice.png")

            val results = Bundle().apply {
                putStringArrayList(
                    SpeechRecognizer.RESULTS_RECOGNITION,
                    arrayListOf("agrega a tareas buscar información acerca de la fotosíntesis")
                )
            }
            compose.runOnIdle { recognizer.triggerOnResults(results) }
            waitForText("Done. I added the task.")
            val task = runBlocking { repo.tasks.all().single() }
            assertEquals("Buscar información acerca de la fotosíntesis", task.title)
            compose.onNodeWithText("Undo").assertExists()
        }
    }

    // ------------------------------------------------------------ Widget

    @Test
    fun `the widget shows the day and opens the capture window`() = runBlocking {
        val widgets = shadowOf(AppWidgetManager.getInstance(context))
        val id = widgets.createWidget(CaptureWidget::class.java, R.layout.widget_capture)
        repo.saveTask(Task(title = "Pay the rent", dueDate = today.toEpochDay()), emptyList())
        repo.setHabitCount(repo.habits.all().first().id, today.toEpochDay(), 1)

        CaptureWidget.refresh(context, null)
        val view = widgets.getViewFor(id)
        // Rutina 0/4 + tareas 0/1 + habitos 1/10 = 1 de 15.
        assertEquals("Today 6%", view.findViewById<TextView>(R.id.widget_progress).text.toString())
        assertEquals("Next: Pay the rent", view.findViewById<TextView>(R.id.widget_next).text.toString())

        view.findViewById<TextView>(R.id.widget_talk).performClick()
        val started = shadowOf(app).nextStartedActivity
        assertNotNull(started)
        assertEquals(CaptureActivity::class.java.name, started.component?.className)
        assertEquals(CaptureActivity.MODE_VOICE, started.getStringExtra(CaptureActivity.EXTRA_MODE))
    }
}
