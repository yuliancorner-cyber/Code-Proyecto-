package com.jarvis.app.android

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Habit
import com.jarvis.app.data.RoutineStep
import com.jarvis.app.logic.CheckInLogic
import com.jarvis.app.logic.Days
import com.jarvis.app.logic.HabitReminders
import com.jarvis.app.reminders.CheckIns
import com.jarvis.app.reminders.Notifications
import com.jarvis.app.reminders.ReminderReceiver
import com.jarvis.app.reminders.ReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Los check-ins en un Android simulado: cada habito y cada paso de la rutina
 * pregunta a SU hora, en su propia notificacion, y los botones lo marcan sin
 * abrir la app. Los botones se pulsan de verdad: se toma el "sobre"
 * (PendingIntent) de cada boton y se entrega a JARVIS tal como lo haria Android.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CheckInsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifications get() = shadowOf(context.getSystemService(NotificationManager::class.java))
    private val alarms get() = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val repo get() = AppGraph.repo
    private val day get() = LocalDate.now().toEpochDay()

    @Before
    fun setUp() {
        // Que la app termine de arrancar (programa la alarma de la manana y los
        // avisos) antes de cambiar nada; si no, puede colarse a mitad de la prueba.
        runBlocking { com.jarvis.app.JarvisApp.startup?.join() }
        AppGraph.settings.update { it.copy(setupDone = true) }
    }

    private fun habit(name: String): Habit = runBlocking { repo.habits.all().first { it.name == name } }
    private fun step(title: String): RoutineStep = runBlocking { repo.routine.steps().first { it.title == title } }
    private fun count(name: String): Int = runBlocking { repo.habits.check(habit(name).id, day)?.count ?: 0 }

    private fun questionFor(habit: Habit): Notification? =
        notifications.getNotification(CheckInLogic.habitKey(habit.id), Notifications.ID_CHECKIN)

    private fun questionFor(step: RoutineStep): Notification? =
        notifications.getNotification(CheckInLogic.stepKey(step.id), Notifications.ID_CHECKIN)

    private fun checkIns() = notifications.allNotifications.filter { it.channelId == Notifications.CHANNEL_CHECKINS }

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()
    private fun Notification.subText() = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()
    private fun Notification.buttons() = actions.orEmpty().map { it.title.toString() }

    /** Pulsa un boton de una notificacion. */
    private fun Notification.press(label: String) = runBlocking {
        val action = actions.first { it.title.toString() == label }
        val intent: Intent = shadowOf(action.actionIntent).savedIntent
        CheckIns.handle(context, intent)
    }

    /** Llega la hora de un habito (lo que haria su alarma). */
    private fun timeOf(habit: Habit): Boolean = runBlocking { CheckIns.ask(context, CheckInLogic.KIND_HABIT, habit.id) }

    private fun timeOf(step: RoutineStep): Boolean = runBlocking { CheckIns.ask(context, CheckInLogic.KIND_ROUTINE, step.id) }

    /** Deja las horas de pregunta de los habitos asi (los demas, sin hora). */
    private fun times(vararg pairs: Pair<String, String>) = runBlocking {
        val wanted = pairs.toMap()
        for (h in repo.habits.all()) repo.saveHabit(h.copy(askTimes = wanted[h.name] ?: ""))
    }

    @Test
    fun `a new install asks each habit at 9 PM and water four times`() {
        assertEquals(listOf(21 * 60), CheckInLogic.times(habit("Reading")))
        assertEquals(listOf(600, 780, 960, 1140), CheckInLogic.times(habit("Water")))
        // La rutina empieza sin horas: se eligen en Today › ✎.
        assertTrue(runBlocking { repo.routine.steps() }.all { it.askMinutes == null })
    }

    @Test
    fun `at its time JARVIS asks only about that habit`() {
        assertTrue(timeOf(habit("Reading")))

        val n = questionFor(habit("Reading"))!!
        assertEquals("📖 Reading", n.title())
        assertEquals("Did you keep this habit today?", n.text())
        assertEquals("Habit check-in", n.subText())
        assertEquals(listOf("Yes", "Not today", "Later"), n.buttons())
        assertEquals(Notifications.CHANNEL_CHECKINS, n.channelId)
        // Con el celular bloqueado no se ve el nombre del habito.
        assertEquals("Habit check-in", n.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        // Solo esa: ninguna pregunta por los demas habitos.
        assertEquals(1, checkIns().size)
    }

    @Test
    fun `two habits keep their own questions`() {
        timeOf(habit("Reading"))
        timeOf(habit("Diary"))
        assertEquals(2, checkIns().size)
        questionFor(habit("Diary"))!!.press("Yes")
        // Responder una no toca la otra.
        assertEquals(listOf("Yes", "Not today", "Later"), questionFor(habit("Reading"))!!.buttons())
        assertEquals(0, count("Reading"))
        assertEquals(1, count("Diary"))
    }

    @Test
    fun `Yes fills the habit tracker and leaves a short summary`() {
        timeOf(habit("Reading"))
        questionFor(habit("Reading"))!!.press("Yes")

        assertEquals(1, count("Reading"))
        val summary = questionFor(habit("Reading"))!!
        assertEquals("Got it", summary.title())
        assertEquals("📖 Reading is done. 1 of 10 habits done today.", summary.text())
        assertTrue("the summary disappears by itself", summary.timeoutAfter > 0)
        assertTrue(summary.buttons().isEmpty())
    }

    @Test
    fun `the water counter can be filled from the notification`() {
        timeOf(habit("Water"))
        val n = questionFor(habit("Water"))!!
        assertEquals("💧 Water", n.title())
        assertEquals("0 of 8 glasses so far today.", n.text())
        assertEquals(listOf("+1", "All 8", "Later"), n.buttons())

        n.press("+1")
        questionFor(habit("Water"))!!.press("+1")
        assertEquals(2, count("Water"))
        assertEquals("2 of 8 glasses so far today.", questionFor(habit("Water"))!!.text())

        questionFor(habit("Water"))!!.press("All 8")
        assertEquals(8, count("Water"))
        assertEquals("Got it", questionFor(habit("Water"))!!.title())
    }

    @Test
    fun `Not today is not asked again today`() {
        timeOf(habit("Reading"))
        questionFor(habit("Reading"))!!.press("Not today")
        assertNull(questionFor(habit("Reading")))
        assertEquals(0, count("Reading"))
        assertFalse(timeOf(habit("Reading")))
    }

    @Test
    fun `Later asks again in one hour`() {
        timeOf(habit("Reading"))
        val before = System.currentTimeMillis()
        questionFor(habit("Reading"))!!.press("Later")
        assertNull(questionFor(habit("Reading")))

        val later = alarms.scheduledAlarms.filter {
            shadowOf(it.operation!!).savedIntent.data.toString().endsWith("/habit/${habit("Reading").id}/later")
        }
        val sameDay = LocalDateTime.now().plusHours(1).toLocalDate() == LocalDate.now()
        if (sameDay) {
            val at = later.single().triggerAtMs
            assertTrue(at - before in (59 * 60_000L)..(61 * 60_000L))
        } else {
            // Pasada la medianoche ya es otro dia: no se repite.
            assertTrue(later.isEmpty())
        }
        // Cuando suena, la pregunta vuelve.
        assertTrue(timeOf(habit("Reading")))
    }

    @Test
    fun `a routine step asks at its own time`() {
        val bed = step("Make your bed")
        runBlocking { repo.setRoutineAskTime(bed.id, 5 * 60 + 20) }
        assertTrue(timeOf(step("Make your bed")))

        val n = questionFor(bed)!!
        assertEquals("Make your bed", n.title())
        assertEquals("Did you make your bed?", n.text())
        assertEquals("Morning routine · 0 of 4 done", n.subText())
        assertEquals(listOf("Yes", "Not today", "Later"), n.buttons())
        assertEquals("Morning routine", n.publicVersion.extras.getCharSequence(Notification.EXTRA_TITLE).toString())

        n.press("Yes")
        assertTrue(runBlocking { repo.routine.allChecks() }.any { it.stepId == bed.id && it.date == day })
        val summary = questionFor(bed)!!
        assertEquals("Got it", summary.title())
        assertEquals("Morning routine: 1 of 4 steps done.", summary.text())
    }

    @Test
    fun `items without a time are never asked`() {
        times("Diary" to "1260")
        assertFalse(timeOf(habit("Reading")))
        assertFalse(timeOf(step("Make your bed")))
        assertTrue(timeOf(habit("Diary")))
    }

    @Test
    fun `checking it in the app removes its question`() {
        timeOf(habit("Reading"))
        timeOf(habit("Diary"))
        runBlocking { repo.toggleHabit(habit("Reading"), day) }
        assertNull(questionFor(habit("Reading")))
        assertNotNull(questionFor(habit("Diary")))

        val bed = step("Make your bed")
        runBlocking { repo.setRoutineAskTime(bed.id, 5 * 60 + 20) }
        timeOf(bed)
        assertNotNull(questionFor(bed))
        runBlocking { repo.setRoutineDone(bed.id, day, true) }
        assertNull(questionFor(bed))

        // Quitarle la hora a un habito tambien quita su pregunta.
        runBlocking { repo.setHabitAskTimes(habit("Diary").id, emptyList()) }
        assertNull(questionFor(habit("Diary")))
    }

    @Test
    fun `switched off in Settings only Check in now asks`() {
        // A medianoche: su hora ya paso, sea la hora que sea de la prueba.
        times("Reading" to "0", "Diary" to "0")
        val bed = step("Make your bed")
        runBlocking { repo.setRoutineAskTime(bed.id, 0) }
        AppGraph.settings.update { it.copy(checkInsEnabled = false) }

        assertFalse(timeOf(habit("Reading")))
        assertEquals(3, runBlocking { CheckIns.askNow(context) })
        assertNotNull(questionFor(habit("Reading")))
        assertNotNull(questionFor(habit("Diary")))
        assertNotNull(questionFor(bed))
    }

    @Test
    fun `Check in now with nothing due says what comes next`() {
        times("Reading" to "1439")
        val now = LocalDateTime.now()
        if (now.hour == 23 && now.minute == 59) return // justo a esa hora ya toca
        assertEquals(0, runBlocking { CheckIns.askNow(context) })
        val next = runBlocking { CheckIns.next(context) }!!
        assertEquals("📖 Reading" to 1439, next)
    }

    @Test
    fun `each habit and step time is its own alarm, removed when switched off`() {
        times("Reading" to "600,1260", "Water" to "780")
        val bed = step("Make your bed")
        runBlocking { repo.setRoutineAskTime(bed.id, 5 * 60 + 20) }
        runBlocking { ReminderScheduler.sync(context) }

        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now()
        val reading = habit("Reading")
        val water = habit("Water")
        val expected = mapOf(
            "habit/${reading.id}/600" to HabitReminders.next(reading.days, 600, false, now)!!,
            "habit/${reading.id}/1260" to HabitReminders.next(reading.days, 1260, false, now)!!,
            "habit/${water.id}/780" to HabitReminders.next(water.days, 780, false, now)!!,
            "routine/${bed.id}/320" to HabitReminders.next(Days.ALL, 320, false, now)!!
        ).mapValues { it.value.atZone(zone).toInstant().toEpochMilli() }
        val scheduled = alarms.scheduledAlarms.associate {
            shadowOf(it.operation!!).savedIntent.data!!.path!!.removePrefix("/") to it.triggerAtMs
        }
        assertEquals(expected, scheduled)

        // Hecho hoy: su proxima pregunta es manana.
        runBlocking { repo.toggleHabit(water, day) }
        val tomorrow = HabitReminders.next(water.days, 780, true, LocalDateTime.now())!!
        val waterAlarm = alarms.scheduledAlarms.single {
            shadowOf(it.operation!!).savedIntent.data!!.path == "/habit/${water.id}/780"
        }
        assertEquals(tomorrow.atZone(zone).toInstant().toEpochMilli(), waterAlarm.triggerAtMs)

        AppGraph.settings.update { it.copy(checkInsEnabled = false) }
        runBlocking { ReminderScheduler.sync(context) }
        assertTrue(alarms.scheduledAlarms.isEmpty())
    }

    @Test
    fun `a scheduled alarm shows that question`() {
        times("Diary" to "1260")
        runBlocking { ReminderScheduler.sync(context) }
        val alarm = alarms.scheduledAlarms.single()
        val intent = shadowOf(alarm.operation!!).savedIntent

        // 1) El "sobre" va dirigido a ReminderReceiver, declarado en el manifest.
        val receivers = context.packageManager.queryBroadcastReceivers(intent, 0)
        assertEquals(listOf(ReminderReceiver::class.java.name), receivers.map { it.activityInfo.name })

        // 2) Android lo entregaria a las 9:00 PM. Desde AGP 8.13 Robolectric ya no
        //    registra solo los receptores del manifest, asi que se registra aqui.
        context.registerReceiver(
            ReminderReceiver(),
            IntentFilter(ReminderScheduler.ACTION_REMIND).apply { addDataScheme("jarvis") },
            Context.RECEIVER_NOT_EXPORTED
        )
        alarm.operation!!.send()
        val deadline = System.currentTimeMillis() + 10_000
        while (questionFor(habit("Diary")) == null && System.currentTimeMillis() < deadline) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertEquals("📓 Diary", questionFor(habit("Diary"))!!.title())
        assertEquals(1, checkIns().size)
    }
}
