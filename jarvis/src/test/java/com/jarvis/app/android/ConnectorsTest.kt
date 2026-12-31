package com.jarvis.app.android

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.PendingIntent
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Process
import android.provider.CalendarContract
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jarvis.app.ai.ActionRunner
import com.jarvis.app.ai.AiAction
import com.jarvis.app.alarm.BriefingLoader
import com.jarvis.app.calendar.PhoneCalendar
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.InboxItem
import com.jarvis.app.inbox.InboxListener
import com.jarvis.app.inbox.InboxReply
import com.jarvis.app.inbox.InboxStore
import com.jarvis.app.logic.InboxApps
import kotlinx.coroutines.delay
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
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Los conectores con un Android simulado: un calendario falso (como el de
 * Google Calendar en el celular) y notificaciones de "WhatsApp" y "Gmail"
 * construidas como las construyen esas apps.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ConnectorsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val app get() = context as Application
    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now()

    @Before
    fun setUp() = runBlocking {
        com.jarvis.app.JarvisApp.startup?.join()
        FakeCalendar.reset()
        Robolectric.setupContentProvider(FakeCalendar::class.java, CalendarContract.AUTHORITY)
        InboxReply.activeSource = null
        Unit
    }

    @After
    fun tearDown() {
        InboxReply.activeSource = null
    }

    private fun grantCalendar() =
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

    private fun millis(t: LocalDateTime) = t.atZone(zone).toInstant().toEpochMilli()

    // ------------------------------------------------------------ Calendario

    @Test
    fun `without permission the calendar stays empty`() = runBlocking {
        AppGraph.settings.update { it.copy(calendarEnabled = true) }
        FakeCalendar.instance(1, "Dentist", millis(today.atTime(15, 0)), millis(today.atTime(16, 0)))
        assertFalse(PhoneCalendar.isOn(context, AppGraph.settings.value))
        assertTrue(PhoneCalendar.events(context, AppGraph.settings.value, today, 1).isEmpty())
    }

    @Test
    fun `events come from the phone calendars, without hidden, canceled or declined ones`() = runBlocking {
        grantCalendar()
        AppGraph.settings.update { it.copy(calendarEnabled = true) }
        FakeCalendar.calendar(1, "Personal", primary = true)
        FakeCalendar.calendar(2, "Holidays in Colombia", writable = false)
        FakeCalendar.instance(1, "Dentist", millis(today.atTime(15, 0)), millis(today.atTime(16, 0)), location = "Calle 100")
        FakeCalendar.instance(1, "Standup", millis(today.atTime(9, 0)), millis(today.atTime(9, 15)))
        FakeCalendar.instance(2, "Holiday", utc(today), utc(today.plusDays(1)), allDay = true)
        FakeCalendar.instance(1, "Canceled", millis(today.atTime(11, 0)), millis(today.atTime(12, 0)), status = CalendarContract.Events.STATUS_CANCELED)
        FakeCalendar.instance(
            1, "Declined", millis(today.atTime(13, 0)), millis(today.atTime(14, 0)),
            attendee = CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED
        )

        val settings = AppGraph.settings.value
        val events = PhoneCalendar.events(context, settings, today, 1)
        assertEquals(setOf("Dentist", "Standup", "Holiday"), events.map { it.title }.toSet())
        val holiday = events.first { it.title == "Holiday" }
        assertTrue(holiday.allDay)
        assertEquals(today.atStartOfDay(), holiday.start)
        assertEquals("Calle 100", events.first { it.title == "Dentist" }.location)

        // Ocultar un calendario en Ajustes lo saca de todo.
        AppGraph.settings.update { it.copy(calendarHidden = setOf(2L)) }
        assertFalse(PhoneCalendar.events(context, AppGraph.settings.value, today, 1).any { it.title == "Holiday" })

        val calendars = PhoneCalendar.calendars(context)
        assertEquals(listOf("Personal", "Holidays in Colombia"), calendars.map { it.name })
        assertTrue(calendars[0].writable && calendars[0].primary)
        assertFalse(calendars[1].writable)

        // El resumen de la manana los menciona antes de las tareas.
        val briefing = BriefingLoader.load(today.atTime(5, 15))
        assertTrue(briefing.lines.any { it.startsWith("You have 2 events on your calendar today: at 9:00 AM, Standup;") })
    }

    @Test
    fun `the AI adds an event to the calendar and undo removes it`() = runBlocking {
        grantCalendar()
        AppGraph.settings.update { it.copy(calendarEnabled = true) }
        FakeCalendar.calendar(1, "Holidays", writable = false)
        FakeCalendar.calendar(7, "Personal", primary = true)
        val date = today.plusDays(2)

        val done = ActionRunner.run(
            listOf(AiAction.AddEvent("Cita con el médico", date, 15 * 60, 30, "Clínica")),
            today.atTime(8, 0)
        )
        assertTrue(done.lines.single(), done.lines.single().startsWith("✓ Event added: Cita con el médico"))
        assertTrue(done.confirmations.single().startsWith("I put Cita con el médico on your calendar"))
        val event = FakeCalendar.events.values.single()
        assertEquals(7L, event.getAsLong(CalendarContract.Events.CALENDAR_ID))
        assertEquals("Cita con el médico", event.getAsString(CalendarContract.Events.TITLE))
        assertEquals(millis(date.atTime(15, 0)), event.getAsLong(CalendarContract.Events.DTSTART))
        assertEquals(millis(date.atTime(15, 30)), event.getAsLong(CalendarContract.Events.DTEND))
        assertEquals("Clínica", event.getAsString(CalendarContract.Events.EVENT_LOCATION))
        assertEquals(10, FakeCalendar.reminders.single().getAsInteger(CalendarContract.Reminders.MINUTES))
        // Ninguna tarea: fue al calendario.
        assertTrue(AppGraph.repo.tasks.all().none { it.title == "Cita con el médico" })

        done.undo!!.invoke()
        assertTrue(FakeCalendar.events.isEmpty())
    }

    @Test
    fun `without a connected calendar the event becomes a task`() = runBlocking {
        val done = ActionRunner.run(
            listOf(AiAction.AddEvent("Reunión con Ana", today.plusDays(1), 10 * 60, null, "")),
            today.atTime(8, 0)
        )
        assertTrue(done.lines.single().startsWith("✓ Task added (calendar not connected): Reunión con Ana"))
        val task = AppGraph.repo.tasks.all().single { it.title == "Reunión con Ana" }
        assertEquals(today.plusDays(1).toEpochDay(), task.dueDate)
        assertEquals(600, task.dueMinutes)
        done.undo!!.invoke()
        assertTrue(AppGraph.repo.tasks.all().none { it.title == "Reunión con Ana" })
    }

    private fun utc(d: LocalDate) = d.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()

    // ------------------------------------------------------------ Bandeja

    private val now = System.currentTimeMillis()

    private fun replyIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, 1, Intent("test.REPLY").setPackage(context.packageName), PendingIntent.FLAG_MUTABLE
    )

    /** Una notificacion de chat como la de WhatsApp, con boton "Responder". */
    private fun whatsappNotification(vararg messages: Pair<String?, String>): Notification {
        val me = Person.Builder().setName("You").build()
        val style = NotificationCompat.MessagingStyle(me)
        messages.forEachIndexed { i, (who, text) ->
            // Hora fija por posicion: al volver a publicarla, los mensajes viejos conservan su hora.
            style.addMessage(text, now - 600_000L + i * 60_000L, who?.let { Person.Builder().setName(it).build() })
        }
        val reply = NotificationCompat.Action.Builder(0, "Reply", replyIntent())
            .addRemoteInput(RemoteInput.Builder("reply_text").setLabel("Reply").build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .build()
        return NotificationCompat.Builder(context, "test")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Ana")
            .setContentText(messages.last().second)
            .setStyle(style)
            .addAction(reply)
            .build()
    }

    private fun gmailNotification(): Notification = NotificationCompat.Builder(context, "test")
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("Bancolombia")
        .setContentText("Tu extracto de diciembre")
        .setStyle(NotificationCompat.BigTextStyle().bigText("Tu extracto de diciembre\nYa puedes consultarlo."))
        .setSubText("someone@example.com")
        .build()

    private fun sbn(pkg: String, n: Notification, tag: String = "chat") =
        StatusBarNotification(pkg, pkg, 1, tag, 10_123, 0, 0, n, Process.myUserHandle(), now)

    private fun inboxOn() = AppGraph.settings.update { it.copy(inboxEnabled = true) }

    @Test
    fun `nothing is saved while the inbox is off`() = runBlocking {
        val raw = InboxStore.read("com.whatsapp", "k", now, whatsappNotification("Ana" to "Hola"))
        assertEquals(0, InboxStore.save(context, raw))
        assertEquals(0, AppGraph.inbox.count())
    }

    @Test
    fun `whatsapp messages are saved once each, without my replies`() = runBlocking {
        inboxOn()
        val first = whatsappNotification("Ana" to "¿Me mandas el informe mañana?", null to "Claro")
        assertEquals(1, InboxStore.save(context, InboxStore.read("com.whatsapp", "k1", now, first)))
        // WhatsApp vuelve a publicar la notificacion con lo anterior y un mensaje nuevo.
        val again = whatsappNotification("Ana" to "¿Me mandas el informe mañana?", null to "Claro", "Ana" to "Gracias 🙏")
        assertEquals(1, InboxStore.save(context, InboxStore.read("com.whatsapp", "k1", now, again)))

        val items = AppGraph.inbox.recent()
        assertEquals(listOf("Gracias 🙏", "¿Me mandas el informe mañana?"), items.map { it.text })
        assertTrue(items.all { it.app == "WhatsApp" && it.conversation == "Ana" && !it.read })
        assertEquals(mapOf("com.whatsapp" to "WhatsApp"), InboxStore.seenApps(context))

        // La quitaste (la leiste en WhatsApp): sus mensajes quedan leidos.
        AppGraph.inbox.markReadByKey("k1")
        assertTrue(AppGraph.inbox.recent().all { it.read })
    }

    @Test
    fun `gmail keeps the sender and the text but not the account`() = runBlocking {
        inboxOn()
        InboxStore.save(context, InboxStore.read("com.google.android.gm", "g1", now, gmailNotification()))
        val item = AppGraph.inbox.recent().single()
        assertEquals("Gmail", item.app)
        assertEquals("Bancolombia", item.conversation)
        assertEquals("Tu extracto de diciembre\nYa puedes consultarlo.", item.text)
        assertFalse(item.text.contains("@"))
    }

    @Test
    fun `apps you didn't turn on only show up in Settings`() = runBlocking {
        inboxOn()
        val bank = NotificationCompat.Builder(context, "t").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Compra aprobada").setContentText("$25.000 en Éxito").build()
        assertEquals(0, InboxStore.save(context, InboxStore.read("com.bancolombia.app", "b1", now, bank)))
        assertTrue("com.bancolombia.app" in InboxStore.seenApps(context))
        AppGraph.settings.update { InboxApps.set(it, "com.bancolombia.app", true) }
        assertEquals(1, InboxStore.save(context, InboxStore.read("com.bancolombia.app", "b1", now, bank)))
        // Fijas y resumenes de grupo no cuentan; JARVIS nunca se guarda a si mismo.
        val ongoing = NotificationCompat.Builder(context, "t").setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("WhatsApp").setContentText("Checking for new messages").setOngoing(true).build()
        assertEquals(0, InboxStore.save(context, InboxStore.read("com.whatsapp", "o", now, ongoing)))
        assertEquals(0, InboxStore.save(context, InboxStore.read(context.packageName, "j", now, bank)))
    }

    @Test
    fun `the listener service saves posted notifications and marks removed ones as read`() = runBlocking {
        inboxOn()
        val service = Robolectric.setupService(InboxListener::class.java)
        service.onListenerConnected()
        val posted = sbn("com.whatsapp", whatsappNotification("Ana" to "¿Vienes hoy?"))
        service.onNotificationPosted(posted)
        waitUntil { AppGraph.inbox.count() == 1 }
        assertEquals(posted.key, AppGraph.inbox.recent().single().notificationKey)

        val ranking = NotificationListenerService.RankingMap::class.java.getDeclaredConstructor()
            .apply { isAccessible = true }.newInstance()
        service.onNotificationRemoved(posted, ranking, NotificationListenerService.REASON_APP_CANCEL)
        waitUntil { AppGraph.inbox.recent().single().read }
        service.onListenerDisconnected()
    }

    @Test
    fun `replying uses the notification's own reply button and keeps my message`() = runBlocking {
        inboxOn()
        val n = whatsappNotification("Ana" to "¿Me mandas el informe?")
        val active = sbn("com.whatsapp", n)
        InboxStore.save(context, InboxStore.read("com.whatsapp", active.key, now, n))

        // Sin la notificacion en la cortina, no se puede responder desde JARVIS.
        InboxReply.activeSource = { emptyList() }
        assertFalse(InboxReply.canReply(context, "com.whatsapp", "Ana", active.key))
        assertFalse(InboxReply.send(context, "com.whatsapp", "Ana", active.key, "WhatsApp", "Hola"))

        InboxReply.activeSource = { listOf(active) }
        assertTrue(InboxReply.canReply(context, "com.whatsapp", "Ana"))
        assertTrue(InboxReply.send(context, "com.whatsapp", "Ana", active.key, "WhatsApp", "Te lo mando a las 9"))

        val sent = shadowOf(app).broadcastIntents.last { it.action == "test.REPLY" }
        val results = android.app.RemoteInput.getResultsFromIntent(sent)
        assertNotNull(results)
        assertEquals("Te lo mando a las 9", results!!.getCharSequence("reply_text").toString())

        val chat = AppGraph.inbox.conversation("com.whatsapp", "Ana")
        assertEquals(listOf("¿Me mandas el informe?", "Te lo mando a las 9"), chat.map { it.text })
        assertEquals(InboxItem.SELF, chat.last().sender)
        assertTrue(chat.all { it.read })
    }

    @Test
    fun `unread messages reach the morning briefing`() = runBlocking {
        inboxOn()
        InboxStore.save(context, InboxStore.read("com.whatsapp", "k", now, whatsappNotification("Ana" to "Hola", "Ana" to "¿Estás?")))
        InboxStore.save(context, InboxStore.read("com.google.android.gm", "g", now, gmailNotification()))
        val briefing = BriefingLoader.load(LocalDateTime.now())
        assertTrue(
            briefing.lines.toString(),
            briefing.lines.contains("You have 3 unread messages: 2 on WhatsApp, from Ana; and 1 on Gmail, from Bancolombia.")
        )
    }

    @Test
    fun `old messages are cleaned up`() = runBlocking {
        inboxOn()
        AppGraph.settings.update { it.copy(inboxKeepDays = 7) }
        AppGraph.inbox.insertAll(
            listOf(
                InboxItem(pkg = "p", app = "A", conversation = "c", sender = "s", text = "old", postedAt = now - 8 * 86_400_000L, dedupe = "1"),
                InboxItem(pkg = "p", app = "A", conversation = "c", sender = "s", text = "new", postedAt = now - 86_400_000L, dedupe = "2")
            )
        )
        InboxStore.prune(context, now)
        assertEquals(listOf("new"), AppGraph.inbox.recent().map { it.text })
    }

    private suspend fun waitUntil(check: suspend () -> Boolean) {
        repeat(100) {
            if (check()) return
            delay(50)
        }
        assertTrue("timed out", check())
    }
}

/** Un calendario de mentira con la misma "forma" que el de Android. */
class FakeCalendar : ContentProvider() {

    companion object {
        val calendars = mutableListOf<Map<String, Any?>>()
        val instances = mutableListOf<Map<String, Any?>>()
        val events = linkedMapOf<Long, ContentValues>()
        val reminders = mutableListOf<ContentValues>()
        private var nextId = 100L

        fun reset() {
            calendars.clear(); instances.clear(); events.clear(); reminders.clear(); nextId = 100L
        }

        fun calendar(id: Long, name: String, writable: Boolean = true, primary: Boolean = false) {
            calendars += mapOf(
                CalendarContract.Calendars._ID to id,
                CalendarContract.Calendars.CALENDAR_DISPLAY_NAME to name,
                CalendarContract.Calendars.ACCOUNT_NAME to "someone@example.com",
                CalendarContract.Calendars.ACCOUNT_TYPE to "com.google",
                CalendarContract.Calendars.CALENDAR_COLOR to 0x4285F4,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL to if (writable) 700 else 200,
                CalendarContract.Calendars.IS_PRIMARY to if (primary) 1 else 0,
                CalendarContract.Calendars.VISIBLE to 1
            )
        }

        fun instance(
            calendarId: Long,
            title: String,
            begin: Long,
            end: Long,
            allDay: Boolean = false,
            location: String = "",
            status: Int = CalendarContract.Events.STATUS_CONFIRMED,
            attendee: Int = CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED,
            availability: Int = CalendarContract.Events.AVAILABILITY_BUSY
        ) {
            val id = nextId++
            instances += mapOf(
                CalendarContract.Instances._ID to id,
                CalendarContract.Instances.EVENT_ID to id,
                CalendarContract.Instances.BEGIN to begin,
                CalendarContract.Instances.END to end,
                CalendarContract.Instances.TITLE to title,
                CalendarContract.Instances.EVENT_LOCATION to location,
                CalendarContract.Instances.ALL_DAY to if (allDay) 1 else 0,
                CalendarContract.Instances.CALENDAR_ID to calendarId,
                CalendarContract.Instances.CALENDAR_DISPLAY_NAME to "Cal $calendarId",
                CalendarContract.Instances.DISPLAY_COLOR to 0x0B8043,
                CalendarContract.Instances.SELF_ATTENDEE_STATUS to attendee,
                CalendarContract.Instances.STATUS to status,
                CalendarContract.Instances.VISIBLE to 1,
                CalendarContract.Instances.AVAILABILITY to availability
            )
        }
    }

    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<String>?, selection: String?, args: Array<String>?, sort: String?): Cursor {
        val rows = when (uri.pathSegments.firstOrNull()) {
            "calendars" -> calendars
            "instances" -> instances
            else -> emptyList()
        }
        val columns = projection ?: rows.firstOrNull()?.keys?.toTypedArray() ?: emptyArray()
        return MatrixCursor(columns).apply { for (row in rows) addRow(columns.map { row[it] }) }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val id = nextId++
        when (uri.pathSegments.firstOrNull()) {
            "events" -> events[id] = ContentValues(values)
            "reminders" -> reminders += ContentValues(values)
        }
        return ContentUris.withAppendedId(uri, id)
    }

    override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int {
        if (uri.pathSegments.firstOrNull() != "events") return 0
        return if (events.remove(ContentUris.parseId(uri)) != null) 1 else 0
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?) = 0
    override fun getType(uri: Uri): String? = null
}
