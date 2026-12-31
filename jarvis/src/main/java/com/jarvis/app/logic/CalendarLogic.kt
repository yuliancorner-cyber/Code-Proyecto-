package com.jarvis.app.logic

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Un evento del calendario del celular (Google Calendar u otro), ya convertido
 * a la hora local. [id] es el de esta repeticion; [eventId], el del evento
 * (para abrirlo o borrarlo).
 */
data class CalEvent(
    val id: Long,
    val eventId: Long,
    val title: String,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val allDay: Boolean,
    val location: String = "",
    val calendar: String = "",
    val color: Int = 0,
    /** Te ocupa (en el calendario no esta marcado como "Libre"). */
    val busy: Boolean = true
)

/** Un calendario del celular ("Personal", "Trabajo", "Festivos en Colombia"). */
data class CalInfo(
    val id: Long,
    val name: String,
    val account: String,
    val color: Int,
    /** Se pueden crear eventos en el (no es de solo lectura, como los festivos). */
    val writable: Boolean,
    val primary: Boolean,
    /** Cuenta de Google (no un calendario solo de este celular). */
    val google: Boolean = false
)

/**
 * El calendario dentro de JARVIS: que mostrar hoy, que decir en el resumen,
 * que ve la IA y como guardar un evento nuevo. Logica pura, probada con tests.
 */
object CalendarLogic {

    /** Como mucho se leen en voz alta estos eventos. */
    const val MAX_SPOKEN = 4

    /**
     * Android guarda los eventos de "todo el dia" a medianoche en UTC: el dia
     * se lee en UTC (si no, en Colombia caeria el dia anterior a las 7 p. m.).
     */
    fun toLocal(millis: Long, allDay: Boolean, zone: ZoneId): LocalDateTime =
        if (allDay) Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDateTime()
        else Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    /** Los eventos que tocan el dia [day]: primero los de todo el dia, luego por hora. */
    fun forDay(events: List<CalEvent>, day: LocalDate): List<CalEvent> {
        val dayStart = day.atStartOfDay()
        val dayEnd = day.plusDays(1).atStartOfDay()
        return events
            .filter { e ->
                if (e.allDay) {
                    // Fin exclusivo: un evento de un dia va de 00:00 a 00:00 del siguiente.
                    !e.start.toLocalDate().isAfter(day) && e.end.toLocalDate().isAfter(day)
                } else {
                    e.start.isBefore(dayEnd) && (e.end.isAfter(dayStart) || e.start == dayStart)
                }
            }
            .sortedWith(compareByDescending<CalEvent> { it.allDay }.thenBy { it.start }.thenBy { it.title })
    }

    /** Ya termino (para mostrarlo apagado en la pantalla de Today). */
    fun isPast(event: CalEvent, now: LocalDateTime): Boolean =
        if (event.allDay) event.end.toLocalDate().let { !it.isAfter(now.toLocalDate()) }
        else !event.end.isAfter(now)

    /** "8:00 AM – 9:30 AM", "All day" o "Until 11:00 AM" (si empezo otro dia). */
    fun timeLabel(event: CalEvent, day: LocalDate, is24Hour: Boolean = false): String {
        if (event.allDay) return "All day"
        fun t(d: LocalDateTime) = Formats.time(d.hour * 60 + d.minute, is24Hour)
        val startsToday = event.start.toLocalDate() == day
        val endsToday = event.end.toLocalDate() == day ||
            (event.end.toLocalDate() == day.plusDays(1) && event.end.toLocalTime() == java.time.LocalTime.MIDNIGHT)
        return when {
            startsToday && event.end == event.start -> t(event.start)
            startsToday && endsToday -> "${t(event.start)} – ${t(event.end)}"
            startsToday -> "From ${t(event.start)}"
            endsToday -> "Until ${t(event.end)}"
            else -> "All day"
        }
    }

    /** El titulo a mostrar (un evento sin titulo sale como "(No title)" en Google Calendar). */
    fun title(event: CalEvent): String = event.title.trim().ifEmpty { "Busy" }

    /**
     * Para el resumen hablado:
     * "On your calendar today: at 10:00 AM, Team meeting, in Office 3; and at 3:00 PM, Dentist."
     */
    fun briefingLines(events: List<CalEvent>, day: LocalDate): List<String> {
        val today = forDay(events, day)
        if (today.isEmpty()) return emptyList()
        fun phrase(e: CalEvent): String {
            val name = Formats.stripEndPunctuation(title(e))
            val where = e.location.trim().takeIf { it.isNotEmpty() }?.let { ", in ${Formats.stripEndPunctuation(it)}" }.orEmpty()
            return if (e.allDay || e.start.toLocalDate() != day) "$name$where (all day)"
            else "at ${Formats.time(e.start.hour * 60 + e.start.minute)}, $name$where"
        }
        val spoken = today.take(MAX_SPOKEN).map(::phrase)
        val rest = today.size - spoken.size
        val list = if (spoken.size == 1) spoken[0] else spoken.dropLast(1).joinToString("; ") + "; and " + spoken.last()
        val lead = if (today.size == 1) "On your calendar today:" else "You have ${today.size} events on your calendar today:"
        val lines = mutableListOf("$lead $list.")
        if (rest > 0) lines += "Plus $rest more in your calendar."
        return lines
    }

    /** Para la IA: los proximos dias, un evento por linea. */
    fun aiSection(events: List<CalEvent>, today: LocalDate, days: Int = 7, max: Int = 30): String {
        val sb = StringBuilder("## Calendar (next $days days, from the phone's calendar)\n")
        var count = 0
        for (offset in 0 until days) {
            val day = today.plusDays(offset.toLong())
            for (e in forDay(events, day)) {
                if (count >= max) break
                // Un evento de varios dias solo se escribe el primer dia que aparece.
                if (offset > 0 && e.start.toLocalDate().isBefore(day)) continue
                val parts = mutableListOf(timeLabel(e, day))
                if (e.location.isNotBlank()) parts += "in ${e.location.trim()}"
                sb.append("- ${Formats.relativeDate(day, today)}: ${title(e)} (${parts.joinToString(", ")})\n")
                count++
            }
        }
        if (count == 0) sb.append("- (no events)\n")
        return sb.toString().trimEnd()
    }

    /** El inicio y el fin de un evento nuevo, en milisegundos, como los pide Android. */
    data class NewEvent(val startMillis: Long, val endMillis: Long, val allDay: Boolean, val timeZone: String)

    /**
     * Evento nuevo el dia [date] a la hora [minutes] (null = todo el dia), con
     * duracion [durationMinutes] (por defecto una hora).
     */
    fun newEvent(date: LocalDate, minutes: Int?, durationMinutes: Int?, zone: ZoneId): NewEvent {
        if (minutes == null) {
            val start = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            val end = date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            return NewEvent(start, end, allDay = true, timeZone = "UTC")
        }
        val length = (durationMinutes ?: 60).coerceIn(5, 24 * 60)
        val start = date.atStartOfDay().plusMinutes(minutes.toLong()).atZone(zone)
        return NewEvent(
            start.toInstant().toEpochMilli(),
            start.plusMinutes(length.toLong()).toInstant().toEpochMilli(),
            allDay = false,
            timeZone = zone.id
        )
    }

    /**
     * El calendario donde se guardan los eventos nuevos: el elegido en Ajustes,
     * si no el principal de Google, si no cualquiera donde se pueda escribir.
     */
    fun target(calendars: List<CalInfo>, chosen: Long, hidden: Set<Long>): CalInfo? {
        val writable = calendars.filter { it.writable }
        writable.firstOrNull { it.id == chosen }?.let { return it }
        val visible = writable.filter { it.id !in hidden }
        return visible.firstOrNull { it.primary && it.google }
            ?: visible.firstOrNull { it.google }
            ?: visible.firstOrNull { it.primary }
            ?: visible.firstOrNull()
            ?: writable.firstOrNull()
    }
}
