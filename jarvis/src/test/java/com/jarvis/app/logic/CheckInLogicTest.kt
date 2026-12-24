package com.jarvis.app.logic

import com.jarvis.app.data.Habit
import com.jarvis.app.data.HabitCheck
import com.jarvis.app.data.RoutineStep
import com.jarvis.app.logic.CheckInLogic.Item
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Cada habito y cada paso de la rutina, a su hora: que se pregunta y con que palabras. */
class CheckInLogicTest {

    // 16 nov 2026 es lunes.
    private val today = LocalDate.of(2026, 11, 16)
    private val day = today.toEpochDay()

    private val reading = Habit(id = 1, name = "Reading", emoji = "📖", behavior = "read 10 pages", position = 0, askTimes = "1260")
    private val sleep = Habit(id = 2, name = "Go to Sleep early", emoji = "😴", position = 1, askTimes = "1350")
    private val water = Habit(id = 4, name = "Water", emoji = "💧", target = 8, unit = "glasses", position = 3, askTimes = "600,780,960")
    private val gratitude = Habit(id = 10, name = "Night gratitude", position = 9, askTimes = "")
    private val habits = listOf(gratitude, water, sleep, reading) // desordenados a proposito

    private val bed = RoutineStep(id = 1, title = "Make your bed", position = 0, askMinutes = 5 * 60 + 20)
    private val pushUps = RoutineStep(id = 2, title = "Do your push-ups", position = 1, askMinutes = 5 * 60 + 30)
    private val space = RoutineStep(id = 3, title = "Organize your space", position = 2)
    private val steps = listOf(space, pushUps, bed)

    private fun names(items: List<Item>) = items.map {
        when (it) {
            is Item.OfHabit -> it.habit.name
            is Item.OfStep -> it.step.title
        }
    }

    private fun pending(
        now: Int,
        checks: List<HabitCheck> = emptyList(),
        doneSteps: Set<Long> = emptySet(),
        skipped: Set<String> = emptySet(),
        list: List<Habit> = habits
    ) = names(CheckInLogic.pending(list, steps, CheckIndex(checks), doneSteps, today, now, skipped))

    @Test
    fun `times are read, cleaned and written back`() {
        assertEquals(listOf(600, 780), CheckInLogic.parse("780, 600,600,abc,-5,1440"))
        assertEquals(emptyList<Int>(), CheckInLogic.parse(""))
        assertEquals("600,780", CheckInLogic.format(listOf(780, 600)))
        assertEquals(CheckInLogic.MAX_TIMES, CheckInLogic.normalize((0 until 20).map { it * 60 }).size)
        assertEquals(listOf(600, 780, 960), CheckInLogic.times(water))
        // Apagado en el habito: no se pregunta, aunque guarde sus horas.
        assertEquals(emptyList<Int>(), CheckInLogic.times(water.copy(askInCheckIns = false)))
        assertEquals(listOf(320), CheckInLogic.times(bed))
        assertEquals(emptyList<Int>(), CheckInLogic.times(space))
    }

    @Test
    fun `each item waits for its own time`() {
        assertEquals(emptyList<String>(), pending(now = 5 * 60))
        assertEquals(listOf("Make your bed"), pending(now = 5 * 60 + 20))
        // A las 10:00 toca el agua; la rutina sin responder sigue detras.
        assertEquals(listOf("Water", "Do your push-ups", "Make your bed"), pending(now = 10 * 60))
        // A las 9:00 PM: lectura primero (es su hora), luego lo que quedo antes.
        assertEquals(listOf("Reading", "Water", "Do your push-ups", "Make your bed"), pending(now = 21 * 60))
        // Gratitud y "Organize your space" no tienen hora: nunca se preguntan.
        assertFalse("Night gratitude" in pending(now = 23 * 60 + 59))
        assertFalse("Organize your space" in pending(now = 23 * 60 + 59))
    }

    @Test
    fun `done, not today, archived and other days are not asked`() {
        val done = listOf(HabitCheck(1, day, 1), HabitCheck(4, day, 3))
        // El agua a medias (3 de 8) sigue pendiente.
        assertEquals(listOf("Water", "Do your push-ups"), pending(now = 21 * 60, checks = done, doneSteps = setOf(1L)))
        assertEquals(listOf("Make your bed"), pending(now = 21 * 60, checks = done + HabitCheck(4, day, 8), doneSteps = setOf(2L)))
        // Lo de ayer no cuenta para hoy.
        assertTrue("Reading" in pending(now = 21 * 60, checks = listOf(HabitCheck(1, day - 1, 1))))
        assertEquals(
            listOf("Reading"),
            pending(now = 21 * 60, skipped = setOf("habit:4", "routine:1", "routine:2"))
        )
        val other = listOf(reading.copy(archived = true), water.copy(days = Days.WEEKEND), sleep.copy(askInCheckIns = false))
        assertEquals(listOf("Do your push-ups", "Make your bed"), pending(now = 23 * 60, list = other))
    }

    @Test
    fun `what comes next today`() {
        val index = CheckIndex(emptyList())
        val next = CheckInLogic.upcoming(habits, steps, index, emptySet(), today, 11 * 60, emptySet())!!
        assertEquals("Water", (next.first as Item.OfHabit).habit.name)
        assertEquals(13 * 60, next.second)
        val first = CheckInLogic.upcoming(habits, steps, index, emptySet(), today, 0, emptySet())!!
        assertEquals("Make your bed", (first.first as Item.OfStep).step.title)
        assertNull(CheckInLogic.upcoming(habits, steps, index, emptySet(), today, 23 * 60, emptySet()))
        assertEquals(13 * 60, CheckInLogic.nextToday(listOf(600, 780), 600))
        assertEquals(600, CheckInLogic.lastDue(listOf(600, 780), 700))
        assertNull(CheckInLogic.lastDue(listOf(600, 780), 500))
    }

    @Test
    fun `old backups get the same times as the database update`() {
        assertEquals("480", CheckInLogic.legacyTimes(askInCheckIns = false, reminderMinutes = 480, cue = Habit.CUE_TIME, timeMinutes = 600))
        assertEquals("600", CheckInLogic.legacyTimes(askInCheckIns = true, reminderMinutes = null, cue = Habit.CUE_TIME, timeMinutes = 600))
        assertEquals("1260", CheckInLogic.legacyTimes(askInCheckIns = true, reminderMinutes = null, cue = Habit.CUE_STACK, timeMinutes = 600))
        assertEquals("", CheckInLogic.legacyTimes(askInCheckIns = false, reminderMinutes = null, cue = Habit.CUE_TIME, timeMinutes = 600))
    }

    @Test
    fun `labels for the settings list`() {
        assertEquals("9:00 PM", CheckInLogic.label(listOf(1260), false))
        assertEquals("10:00 AM · 1:00 PM", CheckInLogic.label(listOf(780, 600), false))
        assertEquals("21:00", CheckInLogic.label(listOf(1260), true))
        assertEquals("Not asked", CheckInLogic.label(emptyList(), false))
    }

    @Test
    fun `questions read naturally`() {
        assertEquals("Did you read 10 pages today?", CheckInLogic.question(reading, 0))
        assertEquals("Did you keep this habit today?", CheckInLogic.question(sleep, 0))
        assertEquals("3 of 8 glasses so far today.", CheckInLogic.question(water, 3))
        assertEquals("0 of 3 times so far today.", CheckInLogic.question(water.copy(target = 3, unit = ""), 0))
        assertEquals("Did you make your bed?", CheckInLogic.question(bed))
        assertEquals("Did you drink a big glass of water?", CheckInLogic.question(RoutineStep(title = "Drink a big glass of water.")))
        assertEquals("📖 Reading", CheckInLogic.title(reading))
        assertEquals("Night gratitude", CheckInLogic.title(gratitude))
        assertTrue(CheckInLogic.isCounter(water))
        assertFalse(CheckInLogic.isCounter(reading))
        assertEquals("habit:4", Item.OfHabit(water).key)
        assertEquals("routine:1", Item.OfStep(bed).key)
    }

    @Test
    fun `the hint prefers never miss twice, then the plan, then the tiny version`() {
        val planned = reading.copy(timeMinutes = 21 * 60, location = "my bedroom", tinyVersion = "read one page")
        assertEquals("You missed it last time. Never miss twice.", CheckInLogic.hint(planned, true, false))
        assertEquals("I will read 10 pages at 9:00 PM in my bedroom.", CheckInLogic.hint(planned, false, false))
        assertEquals("Two-minute version: read one page", CheckInLogic.hint(reading.copy(tinyVersion = "read one page"), false, false))
        assertNull(CheckInLogic.hint(sleep, false, false))
    }

    @Test
    fun `the message after answering`() {
        assertEquals("All caught up" to "10 of 10 habits done today. Great work.", CheckInLogic.habitSummary(reading, 10, 10))
        assertEquals("Got it" to "📖 Reading is done. 7 of 10 habits done today.", CheckInLogic.habitSummary(reading, 7, 10))
        assertEquals("Got it" to "Morning routine: 2 of 4 steps done.", CheckInLogic.routineSummary(2, 4))
        assertEquals(
            "Morning routine complete" to "4 of 4 steps done. Great start.",
            CheckInLogic.routineSummary(4, 4)
        )
    }
}
