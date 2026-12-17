package com.jarvis.app.android

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jarvis.app.ai.AiException
import com.jarvis.app.ai.AskSession
import com.jarvis.app.ai.Assistant
import com.jarvis.app.ai.ClaudeShare
import com.jarvis.app.ai.FakeAiServer
import com.jarvis.app.ai.LocalModels
import com.jarvis.app.ai.ModelFiles
import com.jarvis.app.capture.VoiceActions
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.BackupCodec
import com.jarvis.app.data.Habit
import com.jarvis.app.data.Task
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * La IA con un Android simulado y un servicio "en la nube" falso en este PC:
 * que datos se envian, como se elige el modelo, la voz, la charla, la copia
 * de seguridad (sin la clave) y el mensaje para Claude.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AiFlowTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repo get() = AppGraph.repo
    private val server = FakeAiServer()
    private val day = LocalDate.now().toEpochDay()

    @After
    fun stop() {
        AskSession.clear()
        server.close()
    }

    /** IA en la nube apuntando al servidor falso; responde con [answer]. */
    private fun useFakeCloud(answer: (String) -> String = { "Start with the bank call." }) {
        server.handler = { request ->
            when (request.path) {
                "/v1/models" -> 200 to """{"data":[{"id":"text-embedding-3"},{"id":"llama3.2"}]}"""
                "/v1/chat/completions" -> {
                    val messages = JSONObject(request.body).getJSONArray("messages")
                    val last = messages.getJSONObject(messages.length() - 1).getString("content")
                    200 to FakeAiServer.chatReply(answer(last))
                }
                else -> 404 to "{}"
            }
        }
        AppGraph.settings.update {
            it.copy(setupDone = true, aiEngine = "CLOUD", aiProvider = "CUSTOM", aiBaseUrl = server.baseUrl, aiModel = "")
        }
    }

    private fun chatRequests() = server.requests.filter { it.path == "/v1/chat/completions" }

    @Test
    fun `what is missing before the AI can answer`() {
        val secrets = AppGraph.secrets
        fun missing() = Assistant.missingSetup(context, AppGraph.settings.value, secrets)

        assertEquals("The AI is off. Turn it on in Settings › AI.", missing())
        AppGraph.settings.update { it.copy(aiEngine = "LOCAL") }
        assertEquals("Choose an AI model in Settings › AI.", missing())
        AppGraph.settings.update { it.copy(aiLocalModel = LocalModels.QWEN3_SMALL.id) }
        assertTrue(missing()!!.startsWith("The AI model isn't on this phone yet"))
        // Un archivo a medio descargar no cuenta como listo.
        File(ModelFiles.dir(context), LocalModels.QWEN3_SMALL.fileName).writeBytes(ByteArray(10))
        assertFalse(ModelFiles.isReady(context, LocalModels.QWEN3_SMALL.id))

        AppGraph.settings.update { it.copy(aiEngine = "CLOUD", aiProvider = "GROQ") }
        assertEquals("Add your free Groq key in Settings › AI.", missing())
        secrets.setApiKey("GROQ", "  gsk_test  ")
        assertNull(missing())
        assertEquals("gsk_test", secrets.apiKey("GROQ"))
        AppGraph.settings.update { it.copy(aiProvider = "CUSTOM") }
        assertEquals("Add the service address in Settings › AI.", missing())

        assertEquals("Groq", Assistant.sourceLabel(AppGraph.settings.value.copy(aiProvider = "GROQ")))
        assertEquals("On this phone · Qwen3 0.6B", Assistant.sourceLabel(AppGraph.settings.value.copy(aiEngine = "LOCAL")))
    }

    @Test
    fun `the cloud AI gets your data, except what is private, and picks a model`() = runBlocking {
        repo.saveTask(Task(title = "Call the bank", dueDate = day, dueMinutes = 15 * 60), emptyList())
        repo.saveHabit(Habit(name = "Therapy sessions", aiPrivate = true))
        AppGraph.settings.update { it.copy(aboutMe = "I study engineering.") }
        useFakeCloud()

        val reply = Assistant.ask("What first?")
        assertEquals("Start with the bank call.", reply.text)
        assertEquals("Cloud · llama3.2", reply.source)
        assertEquals("llama3.2", AppGraph.settings.value.aiModel) // elegido de la lista y guardado

        val body = JSONObject(chatRequests().single().body)
        assertEquals("llama3.2", body.getString("model"))
        val system = body.getJSONArray("messages").getJSONObject(0).getString("content")
        assertTrue(system, system.startsWith("You are JARVIS"))
        assertTrue(system, "I study engineering." in system)
        assertTrue(system, "Call the bank, at 3:00 PM" in system)
        assertTrue(system, "Reading" in system)
        assertFalse(system, "Therapy" in system)

        // Sin permiso para ver tareas, no salen.
        AppGraph.settings.update { it.copy(aiShareTasks = false) }
        Assistant.ask("And now?")
        val second = JSONObject(chatRequests().last().body).getJSONArray("messages").getJSONObject(0).getString("content")
        assertFalse(second, "Call the bank" in second)
    }

    @Test
    fun `errors reach you in plain words`() = runBlocking {
        useFakeCloud()
        server.handler = { 429 to """{"error":{"message":"Rate limit"}}""" }
        try {
            Assistant.ask("Hi")
            fail()
        } catch (e: AiException) {
            assertTrue(e.message!!, e.message!!.startsWith("You reached the free limit"))
        }
        AppGraph.settings.update { it.copy(aiEngine = "OFF") }
        try {
            Assistant.ask("Hi")
            fail()
        } catch (e: AiException) {
            assertEquals("The AI is off. Turn it on in Settings › AI.", e.message)
        }
    }

    @Test
    fun `voice questions that are not commands are answered by the AI`() = runBlocking {
        useFakeCloud { "Primero llama al banco." }
        val result = VoiceActions.run("Oye Jarvis, ¿qué debería hacer primero?")
        assertEquals(listOf("Primero llama al banco."), result.spoken)
        assertTrue(result.spanish)
        assertEquals("Cloud · llama3.2", result.aiSource)
        assertTrue(repo.notes.all().isEmpty())

        // Las ordenes siguen funcionando sin pasar por la IA.
        VoiceActions.run("agrega a tareas buscar información sobre Kotlin")
        assertEquals("Buscar información sobre Kotlin", repo.tasks.all().single().title)
        assertEquals(1, chatRequests().size)

        // Con la IA apagada, lo que no es una orden va a la bandeja.
        AppGraph.settings.update { it.copy(aiEngine = "OFF") }
        VoiceActions.run("una idea para la tesis")
        assertEquals("una idea para la tesis", repo.notes.all().single().body)
    }

    @Test
    fun `the chat remembers the conversation`() {
        useFakeCloud { question -> "Answer to: $question" }
        AskSession.ask("Plan my day")
        waitUntil { AskSession.turns.value.none { it.pending } }
        AskSession.ask("And tomorrow?")
        waitUntil { AskSession.turns.value.size == 2 && AskSession.turns.value.none { it.pending } }

        assertEquals(listOf("Answer to: Plan my day", "Answer to: And tomorrow?"), AskSession.turns.value.map { it.answer })
        val messages = JSONObject(chatRequests().last().body).getJSONArray("messages")
        assertEquals(4, messages.length()) // instrucciones, pregunta 1, respuesta 1, pregunta 2
        assertEquals("Answer to: Plan my day", messages.getJSONObject(2).getString("content"))

        server.handler = { 500 to "{}" }
        AskSession.ask("Third")
        waitUntil { AskSession.turns.value.none { it.pending } }
        assertTrue(AskSession.turns.value.last().error!!.startsWith("The service is having problems"))
        AskSession.clear()
        assertTrue(AskSession.turns.value.isEmpty())
    }

    @Test
    fun `backups keep the AI settings but never the key`() = runBlocking {
        AppGraph.secrets.setApiKey("GROQ", "gsk_SUPER_SECRET")
        AppGraph.settings.update { it.copy(aiEngine = "CLOUD", aboutMe = "Coffee lover", aiShareNotes = false) }
        val json = BackupCodec.encode(repo.exportData(AppGraph.settings.value))
        assertFalse(json.contains("gsk_SUPER_SECRET"))
        val back = BackupCodec.decode(json).settings
        assertEquals("CLOUD", back.aiEngine)
        assertEquals("Coffee lover", back.aboutMe)
        assertFalse(back.aiShareNotes)
        // La clave vive en otro archivo, que las reglas de copia excluyen.
        val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
        assertTrue(File(prefsDir, "secrets.xml").readText().contains("gsk_SUPER_SECRET"))
        assertFalse(File(prefsDir, "settings.xml").readText().contains("gsk_SUPER_SECRET"))
    }

    @Test
    fun `the message for Claude has the data and asks for Spanish`() = runBlocking {
        repo.saveTask(Task(title = "Call the bank", dueDate = day), emptyList())
        repo.saveHabit(Habit(name = "Therapy sessions", aiPrivate = true))
        val text = ClaudeShare.text(repo.snapshot(), AppGraph.settings.value)
        assertTrue(text.startsWith("Hi Claude."))
        assertTrue("Respond in Spanish." in text)
        assertTrue("- Call the bank" in text)
        assertFalse("Therapy" in text)
        assertFalse(ClaudeShare.isClaudeInstalled(context))
    }

    private fun waitUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 15_000
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) fail("Timed out")
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
    }
}
