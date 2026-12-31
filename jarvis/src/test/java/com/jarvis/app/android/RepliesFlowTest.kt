package com.jarvis.app.android

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.CalendarContract
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jarvis.app.Routes
import com.jarvis.app.ai.Assistant
import com.jarvis.app.ai.CloudAi
import com.jarvis.app.ai.FakeAiServer
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Task
import com.jarvis.app.inbox.CatchUp
import com.jarvis.app.inbox.InboxStore
import com.jarvis.app.inbox.ReplyAssist
import com.jarvis.app.logic.CatchUpLogic
import com.jarvis.app.logic.DraftIntent
import com.jarvis.app.logic.ReplyDrafts
import com.jarvis.app.reminders.Notifications
import com.jarvis.app.reminders.ReminderScheduler
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Responder con ayuda: el aviso de "Catch up" al terminar un evento del
 * calendario y la IA que redacta (solo con el chat y cuando estas libre).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RepliesFlowTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val app get() = context as Application
    private val zone = ZoneId.systemDefault()
    private val notifications get() = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val server = FakeAiServer()
    private val realFactory = Assistant.cloudFactory

    private val now = System.currentTimeMillis()
    private val start = now - 30 * 60_000L
    private val end = now + 30 * 60_000L

    @Before
    fun setUp() = runBlocking {
        com.jarvis.app.JarvisApp.startup?.join()
        FakeCalendar.reset()
        Robolectric.setupContentProvider(FakeCalendar::class.java, CalendarContract.AUTHORITY)
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        AppGraph.settings.update { it.copy(setupDone = true, inboxEnabled = true, calendarEnabled = true) }
        // Ninguna prueba sale a internet.
        Assistant.cloudFactory = { url, key -> CloudAi(if (url.startsWith("http://127.0.0.1")) url else "http://127.0.0.1:1/v1", key) }
        FakeCalendar.instance(1, "Team meeting", start, end)
        Unit
    }

    @After
    fun tearDown() {
        server.close()
        Assistant.cloudFactory = realFactory
        Assistant.clearCache()
        Routes.consume()
    }

    private fun local(millis: Long) = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), zone)

    private fun replyIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, 1, Intent("test.REPLY").setPackage(context.packageName), PendingIntent.FLAG_MUTABLE
    )

    private fun chat(title: String, vararg messages: Pair<String, String>): Notification {
        val style = NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
        messages.forEachIndexed { i, (who, text) ->
            style.addMessage(text, now - 60_000L + i * 1_000L, Person.Builder().setName(who).build())
        }
        if (messages.any { it.first != title }) style.setConversationTitle(title).setGroupConversation(true)
        val reply = NotificationCompat.Action.Builder(0, "Reply", replyIntent())
            .addRemoteInput(RemoteInput.Builder("reply_text").setLabel("Reply").build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()
        return NotificationCompat.Builder(context, "test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setStyle(style)
            .addAction(reply)
            .build()
    }

    private suspend fun receive(pkg: String, key: String, n: Notification) {
        val sbn = StatusBarNotification(pkg, pkg, 1, key, 10_123, 0, 0, n, Process.myUserHandle(), now)
        InboxStore.save(context, InboxStore.read(pkg, sbn.key, now, n))
    }

    private fun catchUpAlarm() = alarms.scheduledAlarms.firstOrNull {
        shadowOf(it.operation!!).savedIntent.data.toString() == "jarvis://reminder/${ReminderScheduler.KIND_CATCH_UP}/1"
    }

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    // ------------------------------------------------------------ Catch up

    @Test
    fun `a message during a calendar event arms a notice for when it ends`() = runBlocking {
        // Un correo no cuenta: solo apps de chat.
        val mail = NotificationCompat.Builder(context, "test").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Bancolombia").setContentText("Tu extracto").build()
        receive("com.google.android.gm", "g", mail)
        assertNull(CatchUp.pending(context))
        assertNull(catchUpAlarm())

        receive("com.whatsapp", "ana", chat("Ana", "Ana" to "¿Vienes a cenar?"))
        val window = CatchUp.pending(context)
        assertNotNull(window)
        assertEquals(start, window!!.start)
        assertEquals(end, window.end)
        assertEquals("Team meeting", window.label)
        assertEquals(end + CatchUpLogic.DELAY_MS, catchUpAlarm()!!.triggerAtMs)
    }

    @Test
    fun `when the event ends JARVIS says who is waiting and opens Catch up`() = runBlocking {
        receive("com.whatsapp", "ana", chat("Ana", "Ana" to "¿Vienes a cenar?"))
        receive("com.whatsapp", "fam", chat("Familia", "Papá" to "¿Quién trae el pan?"))
        // Termino la reunion (el evento ya no esta pasando).
        assertTrue(CatchUp.fire(context, end + CatchUpLogic.DELAY_MS))

        val n = notifications.getNotification(Notifications.ID_CATCH_UP)
        assertNotNull(n)
        assertEquals(Notifications.CHANNEL_CATCH_UP, n.channelId)
        assertEquals("2 chats are waiting for you", n.title())
        assertEquals("Familia and Ana wrote while you were in Team meeting. Tap to reply.", n.text())
        assertEquals(listOf("Catch up"), n.actions.map { it.title.toString() })
        assertNull("only once", CatchUp.pending(context))

        // Tocarla abre "Catch up" desde el inicio de la reunion.
        val intent = shadowOf(n.contentIntent).savedIntent
        Routes.handle(intent)
        assertEquals(Routes.Route.CatchUp(start), Routes.pending.value)
    }

    @Test
    fun `no notice if you already read them or switched it off`() = runBlocking {
        receive("com.whatsapp", "ana", chat("Ana", "Ana" to "¿Vienes a cenar?"))
        AppGraph.inbox.markConversationRead("com.whatsapp", "Ana")
        assertFalse(CatchUp.fire(context, end + CatchUpLogic.DELAY_MS))
        assertNull(notifications.getNotification(Notifications.ID_CATCH_UP))

        AppGraph.settings.update { it.copy(catchUpEnabled = false) }
        receive("com.whatsapp", "luis", chat("Luis", "Luis" to "¿Hablamos?"))
        assertNull(CatchUp.pending(context))
    }

    @Test
    fun `if the meeting runs longer the notice waits for the new end`() = runBlocking {
        receive("com.whatsapp", "ana", chat("Ana", "Ana" to "¿Vienes a cenar?"))
        // Se agrego otro evento justo despues.
        val later = end + 45 * 60_000L
        FakeCalendar.instance(1, "Client call", end, later)
        assertFalse(CatchUp.fire(context, end + CatchUpLogic.DELAY_MS))
        assertEquals(later, CatchUp.pending(context)!!.end)
        ReminderScheduler.sync(context)
        assertEquals(later + CatchUpLogic.DELAY_MS, catchUpAlarm()!!.triggerAtMs)
    }

    @Test
    fun `busy now comes from the calendar, unless the event is marked free`() = runBlocking {
        val settings = AppGraph.settings.value
        assertEquals("Team meeting", ReplyAssist.busyNow(context, settings, local(now))!!.label)
        assertNull(ReplyAssist.busyNow(context, settings, local(end + 60_000L)))
        FakeCalendar.reset()
        FakeCalendar.instance(1, "Focus time", start, end, availability = CalendarContract.Events.AVAILABILITY_FREE)
        assertNull(ReplyAssist.busyNow(context, settings, local(now)))
        assertNull(ReplyAssist.busyNow(context, settings.copy(calendarEnabled = false), local(now)))
    }

    // ------------------------------------------------------------ IA

    @Test
    fun `the AI draft gets only the chat and when you're free, never your data`() = runBlocking {
        AppGraph.repo.saveTask(Task(title = "Call the bank"), emptyList())
        FakeCalendar.reset()
        FakeCalendar.instance(1, "Therapy", start, end)
        receive("com.whatsapp", "ana", chat("Ana", "Ana" to "¿Me ayudas con la mudanza?"))
        server.handler = { request ->
            when (request.path) {
                "/v1/models" -> 200 to """{"data":[{"id":"llama3.2"}]}"""
                "/v1/chat/completions" -> 200 to FakeAiServer.chatReply("Respuesta: \"¡Claro! Salgo a las 5 y te ayudo.\"")
                else -> 404 to "{}"
            }
        }
        AppGraph.settings.update {
            it.copy(aiEngine = "CLOUD", aiProvider = "CUSTOM", aiBaseUrl = server.baseUrl, aiModel = "", userName = "Julian")
        }
        val settings = AppGraph.settings.value
        assertTrue("cloud asks first", ReplyAssist.needsConfirm(settings))
        assertFalse(ReplyAssist.needsConfirm(settings.copy(aiShareInbox = true)))

        val items = AppGraph.inbox.conversation("com.whatsapp", "Ana")
        val draft = ReplyAssist.draft(context, settings, "WhatsApp", "Ana", items, DraftIntent.YES, now = local(now))
        assertEquals("¡Claro! Salgo a las 5 y te ayudo.", draft)

        val body = JSONObject(server.requests.single { it.path == "/v1/chat/completions" }.body)
        val messages = body.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals(ReplyDrafts.system("Julian"), messages.getJSONObject(0).getString("content"))
        val prompt = messages.getJSONObject(1).getString("content")
        assertTrue(prompt, "Ana: ¿Me ayudas con la mudanza?" in prompt)
        assertTrue(prompt, "Right now I'm busy until" in prompt)
        assertTrue(prompt, DraftIntent.YES.instruction in prompt)
        val all = messages.toString()
        assertFalse(all, "Call the bank" in all)
        assertFalse(all, "Therapy" in all)
        assertFalse(all, "You are JARVIS" in all)

        // Sin permiso para el calendario en la IA, tampoco va cuando estas libre.
        server.requests.clear()
        ReplyAssist.draft(context, settings.copy(aiShareCalendar = false), "WhatsApp", "Ana", items, DraftIntent.REPLY)
        val second = server.requests.single { it.path == "/v1/chat/completions" }.body
        assertFalse(second, "My availability:" in second)
    }
}
