package com.jarvis.app.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/**
 * Encuentra fechas y horas dichas o escritas en espanol o ingles dentro de una
 * frase, y las quita del texto:
 *
 *   "buscar informacion manana a las 3"  -> "buscar informacion", manana, 15:00
 *   "call mom tomorrow at 6:30 pm"       -> "call mom", manana, 18:30
 *
 * Logica pura (sin Android), probada con tests.
 */
object DateParser {

    data class Result(
        /** El texto sin las palabras de fecha y hora. */
        val text: String,
        val date: LocalDate?,
        /** Minutos desde medianoche, o null si no se dijo hora. */
        val minutes: Int?
    )

    private val NUMBERS = mapOf(
        "una" to 1, "uno" to 1, "one" to 1, "dos" to 2, "two" to 2, "tres" to 3, "three" to 3,
        "cuatro" to 4, "four" to 4, "cinco" to 5, "five" to 5, "seis" to 6, "six" to 6,
        "siete" to 7, "seven" to 7, "ocho" to 8, "eight" to 8, "nueve" to 9, "nine" to 9,
        "diez" to 10, "ten" to 10, "once" to 11, "eleven" to 11, "doce" to 12, "twelve" to 12,
        "un" to 1, "a" to 1
    )

    private const val NUM = "(\\d{1,2}|una|uno|dos|tres|cuatro|cinco|seis|siete|ocho|nueve|diez|once|doce|" +
        "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve)"

    private val WEEKDAYS = mapOf(
        "lunes" to DayOfWeek.MONDAY, "martes" to DayOfWeek.TUESDAY,
        "miercoles" to DayOfWeek.WEDNESDAY, "jueves" to DayOfWeek.THURSDAY,
        "viernes" to DayOfWeek.FRIDAY, "sabado" to DayOfWeek.SATURDAY, "domingo" to DayOfWeek.SUNDAY,
        "monday" to DayOfWeek.MONDAY, "tuesday" to DayOfWeek.TUESDAY, "wednesday" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "friday" to DayOfWeek.FRIDAY, "saturday" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY
    )

    private val MONTHS = mapOf(
        "enero" to 1, "febrero" to 2, "marzo" to 3, "abril" to 4, "mayo" to 5, "junio" to 6,
        "julio" to 7, "agosto" to 8, "septiembre" to 9, "setiembre" to 9, "octubre" to 10,
        "noviembre" to 11, "diciembre" to 12,
        "january" to 1, "february" to 2, "march" to 3, "april" to 4, "may" to 5, "june" to 6,
        "july" to 7, "august" to 8, "september" to 9, "october" to 10, "november" to 11, "december" to 12
    )

    private val OPT = setOf(RegexOption.IGNORE_CASE)

    // ---- Horas (se buscan antes que los dias: "9 de la manana" no es "manana").
    private val TIME_ES = Regex(
        "\\b(?:a\\s+las?|a\\s+eso\\s+de\\s+las?|sobre\\s+las?)\\s+$NUM(?:[:.](\\d{2}))?" +
            "(?:\\s+(y\\s+media|y\\s+cuarto|en\\s+punto))?" +
            "(?:\\s*(?:de\\s+la\\s+(ma[nñ]ana|tarde|noche|madrugada)|(a\\.?\\s?m\\.?|p\\.?\\s?m\\.?)(?=\\s|$|[,;.!?])))?",
        OPT
    )
    private val TIME_EN = Regex(
        "\\b(?:at|around|by)\\s+$NUM(?:[:.](\\d{2}))?" +
            "(?:\\s*(a\\.?\\s?m\\.?|p\\.?\\s?m\\.?)(?=\\s|$|[,;.!?])|\\s+(in\\s+the\\s+morning|in\\s+the\\s+afternoon|in\\s+the\\s+evening|at\\s+night|tonight))?",
        OPT
    )
    /** "3 pm", "3:30 p. m.", "15:00" sin "a las"/"at". */
    private val TIME_BARE = Regex(
        "\\b(\\d{1,2})(?:[:.](\\d{2}))?\\s*(a\\.?\\s?m\\.?|p\\.?\\s?m\\.?)(?=\\s|$|[,;.!?])|\\b(\\d{1,2}):(\\d{2})\\b",
        OPT
    )
    private val NOON = Regex("\\b(?:al|a)\\s+medio\\s?d[ií]a\\b|\\bat\\s+noon\\b|\\bat\\s+midday\\b", OPT)

    // ---- Dias
    private val DAY_AFTER = Regex("\\bpasado\\s+ma[nñ]ana\\b|\\b(?:the\\s+)?day\\s+after\\s+tomorrow\\b", OPT)
    // "por la manana" / "de la manana" es la manana del dia, no manana.
    private val TOMORROW = Regex("(?<!la\\s)\\bma[nñ]ana\\b|\\btomorrow\\b", OPT)
    private val TODAY = Regex("\\bhoy\\b|\\btoday\\b|\\besta\\s+noche\\b|\\btonight\\b|\\besta\\s+tarde\\b|\\bthis\\s+(?:afternoon|evening)\\b", OPT)
    private val WEEKDAY = Regex(
        "\\b(?:el\\s+|este\\s+|el\\s+pr[oó]ximo\\s+|pr[oó]ximo\\s+|on\\s+|next\\s+|this\\s+)?" +
            "(lunes|martes|mi[eé]rcoles|jueves|viernes|s[aá]bado|domingo|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b",
        OPT
    )
    private val IN_DAYS = Regex("\\b(?:en|in)\\s+(un|a|$NUM)\\s+(d[ií]as?|days?|semanas?|weeks?)\\b", OPT)
    private val DAY_MONTH = Regex(
        "\\b(?:el\\s+)?(\\d{1,2})\\s+de\\s+(enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|setiembre|octubre|noviembre|diciembre)\\b" +
            "|\\b(?:on\\s+)?(january|february|march|april|may|june|july|august|september|october|november|december)\\s+(\\d{1,2})(?:st|nd|rd|th)?\\b",
        OPT
    )

    fun parse(input: String, now: LocalDateTime): Result {
        var text = input
        var minutes: Int? = null
        var date: LocalDate? = null
        val today = now.toLocalDate()

        // 1) Hora
        NOON.find(text)?.let {
            minutes = 12 * 60
            text = text.removeRange(it.range)
        }
        if (minutes == null) {
            TIME_ES.find(text)?.let { m ->
                val hour = number(m.groupValues[1])
                if (hour != null) {
                    val extra = when (m.groupValues[3].lowercase().replace(Regex("\\s+"), " ")) {
                        "y media" -> 30
                        "y cuarto" -> 15
                        else -> 0
                    }
                    val mins = (m.groupValues[2].toIntOrNull() ?: 0) + extra
                    val period = m.groupValues[4].lowercase().replace('ñ', 'n')
                    val ampm = m.groupValues[5]
                    minutes = toMinutes(hour, mins, when {
                        period == "manana" || period == "madrugada" -> Period.AM
                        period == "tarde" -> Period.PM
                        period == "noche" -> Period.NIGHT
                        ampm.isNotEmpty() -> if (ampm.lowercase().startsWith("p")) Period.PM else Period.AM
                        else -> Period.GUESS
                    })
                    text = text.removeRange(m.range)
                }
            }
        }
        if (minutes == null) {
            TIME_EN.find(text)?.let { m ->
                val hour = number(m.groupValues[1])
                if (hour != null) {
                    val mins = m.groupValues[2].toIntOrNull() ?: 0
                    val ampm = m.groupValues[3]
                    val phrase = m.groupValues[4].lowercase()
                    minutes = toMinutes(hour, mins, when {
                        ampm.isNotEmpty() -> if (ampm.lowercase().startsWith("p")) Period.PM else Period.AM
                        phrase.contains("morning") -> Period.AM
                        phrase.contains("afternoon") -> Period.PM
                        phrase.isNotEmpty() -> Period.NIGHT
                        else -> Period.GUESS
                    })
                    text = text.removeRange(m.range)
                    if (phrase.contains("tonight")) date = today
                }
            }
        }
        if (minutes == null) {
            TIME_BARE.find(text)?.let { m ->
                if (m.groupValues[1].isNotEmpty()) {
                    val hour = m.groupValues[1].toInt()
                    val ampm = m.groupValues[3]
                    minutes = toMinutes(hour, m.groupValues[2].toIntOrNull() ?: 0, if (ampm.lowercase().startsWith("p")) Period.PM else Period.AM)
                } else {
                    val hour = m.groupValues[4].toInt()
                    val mins = m.groupValues[5].toInt()
                    if (hour in 0..23 && mins in 0..59) minutes = hour * 60 + mins
                }
                if (minutes != null) text = text.removeRange(m.range)
            }
        }

        // 2) Dia
        if (date == null) {
            DAY_AFTER.find(text)?.let {
                date = today.plusDays(2)
                text = text.removeRange(it.range)
            }
        }
        if (date == null) {
            TOMORROW.find(text)?.let {
                date = today.plusDays(1)
                text = text.removeRange(it.range)
            }
        }
        if (date == null) {
            TODAY.find(text)?.let { m ->
                date = today
                // "esta noche" / "tonight" sin hora: 8:00 PM.
                val word = m.value.lowercase()
                if (minutes == null && (word.contains("noche") || word.contains("tonight") || word.contains("evening"))) {
                    minutes = 20 * 60
                }
                text = text.removeRange(m.range)
            }
        }
        if (date == null) {
            IN_DAYS.find(text)?.let { m ->
                val n = number(m.groupValues[1])
                if (n != null) {
                    val unit = m.groupValues[m.groupValues.size - 1].lowercase()
                    val days = if (unit.startsWith("sem") || unit.startsWith("week")) n * 7L else n.toLong()
                    date = today.plusDays(days)
                    text = text.removeRange(m.range)
                }
            }
        }
        if (date == null) {
            DAY_MONTH.find(text)?.let { m ->
                val (dayText, monthText) = if (m.groupValues[1].isNotEmpty()) {
                    m.groupValues[1] to m.groupValues[2]
                } else {
                    m.groupValues[4] to m.groupValues[3]
                }
                val month = MONTHS[monthText.lowercase()]
                val dayOfMonth = dayText.toIntOrNull()
                if (month != null && dayOfMonth != null) {
                    var candidate = runCatching { LocalDate.of(today.year, month, dayOfMonth) }.getOrNull()
                    if (candidate != null && candidate.isBefore(today)) candidate = candidate.plusYears(1)
                    if (candidate != null) {
                        date = candidate
                        text = text.removeRange(m.range)
                    }
                }
            }
        }
        if (date == null) {
            WEEKDAY.find(text)?.let { m ->
                val key = stripAccents(m.groupValues[1].lowercase())
                val day = WEEKDAYS[key]
                if (day != null) {
                    // "el lunes" dicho un lunes = el lunes de la semana que viene.
                    date = today.with(TemporalAdjusters.next(day))
                    text = text.removeRange(m.range)
                }
            }
        }

        // Una hora sin dia: hoy si aun no paso; si no, manana.
        if (date == null && minutes != null) {
            val nowMinutes = now.hour * 60 + now.minute
            date = if (minutes!! > nowMinutes) today else today.plusDays(1)
        }

        return Result(cleanup(text), date, minutes)
    }

    private enum class Period { AM, PM, NIGHT, GUESS }

    private fun toMinutes(hour: Int, mins: Int, period: Period): Int? {
        if (hour !in 0..23 || mins !in 0..59) return null
        val h = when {
            hour >= 13 -> hour
            period == Period.AM -> if (hour == 12) 0 else hour
            period == Period.PM -> if (hour == 12) 12 else hour + 12
            // "12 de la noche" = medianoche; "9 de la noche" = 21:00; "2 de la noche" = 2:00.
            period == Period.NIGHT -> when {
                hour == 12 -> 0
                hour >= 6 -> hour + 12
                else -> hour
            }
            // Sin am/pm: de 1 a 6 se entiende por la tarde ("a las 3" = 15:00).
            else -> if (hour in 1..6) hour + 12 else hour
        }
        return (h % 24) * 60 + mins
    }

    private fun number(token: String): Int? = token.toIntOrNull() ?: NUMBERS[token.lowercase()]

    /** Quita espacios dobles, comas sueltas y preposiciones que quedaron colgando al final. */
    private fun cleanup(text: String): String {
        var t = text.replace(Regex("\\s+"), " ").trim()
        repeat(3) {
            t = t.replace(Regex("(?i)[\\s,;]+(para|por|el|la|de|del|on|at|for|by|y|and)$"), "").trim()
            t = t.trim(',', ';', ' ')
        }
        return t
    }

    fun stripAccents(s: String): String =
        java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
