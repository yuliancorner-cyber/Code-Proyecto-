package com.jarvis.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** El calendario del celular dentro de JARVIS: dias, horas, resumen, IA y eventos nuevos. */
class CalendarLogicTest {

    private val day = LocalDate.of(2026, 12, 22)
    private val bogota = ZoneId.of("America/Bogota")

    private fun event(
        title: String,
        start: LocalDateTime,
        end: LocalDateTime = start.plusHours(1),
        allDay: Boolean = false,
        location: String = "",
        id: Long = title.hashCode().toLong()
    ) = CalEvent(id, id, title, start, end, allDay, location)

    private fun at(h: Int, m: Int = 0, d: LocalDate = day) = d.atTime(h, m)

    @Test
    fun `all-day events are read in UTC so they don't fall on the day before`() {
        val midnightUtc = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals(day.atStartOfDay(), CalendarLogic.toLocal(midnightUtc, allDay = true, zone = bogota))
        // Una hora normal si se pasa a la hora de Colombia (UTC-5).
        assertEquals(day.minusDays(1).atTime(19, 0), CalendarLogic.toLocal(midnightUtc, allDay = false, zone = bogota))
    }

    @Test
    fun `the events of a day, all-day first and then by time`() {
        val events = listOf(
            event("Dentist", at(15)),
            event("Holiday", day.atStartOfDay(), day.plusDays(1).atStartOfDay(), allDay = true),
            event("Standup", at(9), at(9, 15)),
            event("Yesterday's party", at(20, d = day.minusDays(1)), at(23, d = day.minusDays(1))),
            event("Night flight", at(22, d = day.minusDays(1)), at(2)),
            event("Tomorrow all day", day.plusDays(1).atStartOfDay(), day.plusDays(2).atStartOfDay(), allDay = true)
        )
        assertEquals(
            listOf("Holiday", "Night flight", "Standup", "Dentist"),
            CalendarLogic.forDay(events, day).map { it.title }
        )
    }

    @Test
    fun `time labels`() {
        assertEquals("9:00 AM – 10:30 AM", CalendarLogic.timeLabel(event("a", at(9), at(10, 30)), day))
        assertEquals("09:00 – 10:30", CalendarLogic.timeLabel(event("a", at(9), at(10, 30)), day, is24Hour = true))
        assertEquals("All day", CalendarLogic.timeLabel(event("a", day.atStartOfDay(), day.plusDays(1).atStartOfDay(), true), day))
        assertEquals("Until 2:00 AM", CalendarLogic.timeLabel(event("a", at(22, d = day.minusDays(1)), at(2)), day))
        assertEquals("From 11:00 PM", CalendarLogic.timeLabel(event("a", at(23), at(1, d = day.plusDays(1))), day))
        assertEquals("10:00 PM – 12:00 AM", CalendarLogic.timeLabel(event("a", at(22), day.plusDays(1).atStartOfDay()), day))
        assertEquals("Busy", CalendarLogic.title(event("  ", at(9))))
    }

    @Test
    fun `past events`() {
        val now = at(12)
        assertTrue(CalendarLogic.isPast(event("a", at(9), at(10)), now))
        assertFalse(CalendarLogic.isPast(event("a", at(11), at(13)), now))
        assertFalse(CalendarLogic.isPast(event("a", day.atStartOfDay(), day.plusDays(1).atStartOfDay(), true), now))
    }

    @Test
    fun `the spoken briefing lines`() {
        assertEquals(emptyList<String>(), CalendarLogic.briefingLines(emptyList(), day))
        assertEquals(
            listOf("On your calendar today: at 3:00 PM, Dentist, in Calle 100."),
            CalendarLogic.briefingLines(listOf(event("Dentist.", at(15), location = "Calle 100")), day)
        )
        val many = listOf(
            event("Standup", at(9)),
            event("Holiday", day.atStartOfDay(), day.plusDays(1).atStartOfDay(), allDay = true),
            event("Lunch with Ana", at(12, 30)),
            event("Gym", at(18)),
            event("Call mom", at(20))
        )
        assertEquals(
            listOf(
                "You have 5 events on your calendar today: Holiday (all day); at 9:00 AM, Standup; " +
                    "at 12:30 PM, Lunch with Ana; and at 6:00 PM, Gym.",
                "Plus 1 more in your calendar."
            ),
            CalendarLogic.briefingLines(many, day)
        )
    }

    @Test
    fun `the AI sees the next days, each event once`() {
        val events = listOf(
            event("Standup", at(9), location = "Zoom"),
            event("Trip", day.plusDays(1).atStartOfDay(), day.plusDays(4).atStartOfDay(), allDay = true),
            event("Exam", at(8, d = day.plusDays(2)))
        )
        assertEquals(
            "## Calendar (next 7 days, from the phone's calendar)\n" +
                "- Today: Standup (9:00 AM – 10:00 AM, in Zoom)\n" +
                "- Tomorrow: Trip (All day)\n" +
                "- Thu, Dec 24: Exam (8:00 AM – 9:00 AM)",
            CalendarLogic.aiSection(events, day)
        )
        assertTrue(CalendarLogic.aiSection(emptyList(), day).endsWith("- (no events)"))
    }

    @Test
    fun `a new event, with time or all day`() {
        val timed = CalendarLogic.newEvent(day, 15 * 60, null, bogota)
        assertEquals(day.atTime(15, 0).atZone(bogota).toInstant().toEpochMilli(), timed.startMillis)
        assertEquals(60 * 60_000L, timed.endMillis - timed.startMillis)
        assertFalse(timed.allDay)
        assertEquals("America/Bogota", timed.timeZone)
        assertEquals(30 * 60_000L, CalendarLogic.newEvent(day, 600, 30, bogota).let { it.endMillis - it.startMillis })

        val allDay = CalendarLogic.newEvent(day, null, null, bogota)
        assertTrue(allDay.allDay)
        assertEquals("UTC", allDay.timeZone)
        assertEquals(day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), allDay.startMillis)
        assertEquals(24 * 60 * 60_000L, allDay.endMillis - allDay.startMillis)
    }

    @Test
    fun `where new events go`() {
        val holidays = CalInfo(1, "Holidays in Colombia", "x", 0, writable = false, primary = false, google = true)
        val local = CalInfo(2, "Phone", "Phone", 0, writable = true, primary = true, google = false)
        val personal = CalInfo(3, "Personal", "me", 0, writable = true, primary = true, google = true)
        val work = CalInfo(4, "Work", "me", 0, writable = true, primary = false, google = true)
        val all = listOf(holidays, local, personal, work)
        assertEquals(personal, CalendarLogic.target(all, chosen = -1, hidden = emptySet()))
        assertEquals(work, CalendarLogic.target(all, chosen = 4, hidden = emptySet()))
        // Uno de solo lectura no sirve aunque se haya elegido.
        assertEquals(personal, CalendarLogic.target(all, chosen = 1, hidden = emptySet()))
        assertEquals(work, CalendarLogic.target(all, chosen = -1, hidden = setOf(3L)))
        assertEquals(local, CalendarLogic.target(listOf(holidays, local), chosen = -1, hidden = emptySet()))
        assertEquals(null, CalendarLogic.target(listOf(holidays), chosen = -1, hidden = emptySet()))
    }
}
