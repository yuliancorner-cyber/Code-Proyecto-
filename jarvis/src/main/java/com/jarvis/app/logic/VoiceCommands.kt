package com.jarvis.app.logic

import com.jarvis.app.data.Habit
import java.time.LocalDate
import java.time.LocalDateTime

/** Lo que entendio JARVIS de una frase. */
sealed interface Command {
    /** Crear una tarea. [remind] = avisar a la hora (o a las 9:00 si solo hay dia). */
    data class AddTask(val title: String, val date: LocalDate?, val minutes: Int?, val remind: Boolean) : Command

    /** Guardar una nota en la bandeja de entrada. */
    data class AddNote(val text: String) : Command

    /** Marcar un habito ([amount] veces; null = completarlo). */
    data class CheckHabit(val habit: String, val amount: Int?) : Command

    /** "¿Que tengo hoy?": leer el resumen del dia. */
    data object TodaySummary : Command

    /** "¿Como voy con mis habitos?" */
    data object HabitsStatus : Command

    /** No es una orden conocida: la IA (si esta activada) o una nota. */
    data class Unknown(val text: String) : Command
}

/**
 * Entiende ordenes habladas o escritas, en espanol o en ingles:
 *
 *   "Oye Jarvis, agrega a tareas buscar informacion sobre redes neuronales manana a las 3"
 *   "add a task to call mom tomorrow at 6 pm"
 *   "anota que el libro de Cal Newport es muy bueno"
 *   "marca lectura" / "tome un vaso de agua" / "¿que tengo hoy?"
 *
 * Logica pura (sin Android), probada con tests.
 */
object VoiceCommands {

    private val OPT = setOf(RegexOption.IGNORE_CASE)

    /** Palabras para llamar a JARVIS y cortesias que se quitan al principio. */
    private val WAKE = Regex(
        "^\\s*(?:(?:oye|hey|hola|ok|okay|ey|hi)\\s*,?\\s+)?jarvis\\s*[,.:!]*\\s*|^\\s*(?:por\\s+favor|please)\\s*,?\\s*",
        OPT
    )
    private val TRAILING_PLEASE = Regex("[\\s,]+(?:por\\s+favor|please)[\\s.!]*$", OPT)

    private val TASK_PATTERNS = listOf(
        // espanol. Estrictas a proposito ("quiero programar en Kotlin" NO es una
        // tarea): llevan "me" o la palabra tarea/cita. Lo demas lo entiende la IA.
        // "necesito que me agendes una tarea…", "puedes ponerme…"
        Regex("^(?:necesito|quiero|puedes|podr[ií]as)\\s+(?:que\\s+)?me\\s+(?:agend|agreg|a[nñ]ad|pong|pon|cre|apunt|anot|program)\\w*\\s+(?:una\\s+|la\\s+|esta\\s+)?(?:nueva\\s+)?(?:tarea|cita|pendiente)?\\s*(?:de|para|que|:|,)?\\s*(.+)$", OPT),
        // "puedes agendarme…", "necesito crear una tarea…"
        Regex("^(?:necesito|quiero|puedes|podr[ií]as)\\s+(?:que\\s+)?(?:agend|program|anot|apunt)\\w*me\\s+(?:una\\s+|la\\s+)?(?:nueva\\s+)?(?:tarea|cita|pendiente)?\\s*(?:de|para|que|:|,)?\\s*(.+)$", OPT),
        Regex("^(?:necesito|quiero|puedes|podr[ií]as)\\s+(?:que\\s+)?(?:agend|agreg|a[nñ]ad|pong|pon|cre|apunt|anot|program)\\w*\\s+(?:una|la|esta)\\s+(?:nueva\\s+)?(?:tarea|cita|pendiente)\\s*(?:de|para|que|:|,)?\\s*(.+)$", OPT),
        // "agéndame…", "agenda una cita…"
        Regex("^(?:ag[eé]ndame|progr[aá]mame)\\s+(?:una\\s+|la\\s+)?(?:nueva\\s+)?(?:tarea|cita|pendiente)?\\s*(?:de|para|que|:|,)?\\s*(.+)$", OPT),
        Regex("^(?:agenda|programa)\\s+(?:una|la)\\s+(?:nueva\\s+)?(?:tarea|cita|pendiente)\\s*(?:de|para|que|:|,)?\\s*(.+)$", OPT),
        Regex("^(?:agrega(?:r)?|a[nñ]ade|a[nñ]adir|pon(?:er)?|crea(?:r)?|mete|apunta|anota)\\s+(?:a|en)\\s+(?:mis\\s+|las\\s+|la\\s+lista\\s+de\\s+)?tareas?\\s*[:,]?\\s+(.+)$", OPT),
        Regex("^(?:agrega(?:r)?|a[nñ]ade|a[nñ]adir|pon(?:er)?|crea(?:r)?|apunta|anota)\\s+(?:una\\s+|la\\s+)?(?:nueva\\s+)?tarea\\s*(?:de|para|:|,)?\\s+(.+)$", OPT),
        Regex("^(?:nueva\\s+tarea|tarea)\\s*[:,]?\\s+(.+)$", OPT),
        Regex("^tengo\\s+que\\s+(.+)$", OPT),
        // ingles
        Regex("^(?:add|create|make)\\s+(?:a\\s+|an\\s+)?(?:new\\s+)?task\\s*(?:to|:|,)?\\s+(.+)$", OPT),
        Regex("^schedule\\s+(?:a\\s+)?(?:task\\s+)?(?:to\\s+)?(.+)$", OPT),
        Regex("^add\\s+(?:to\\s+)?(?:my\\s+)?(?:tasks?|to-?do(?:\\s+list)?)\\s*[:,]?\\s+(.+)$", OPT),
        Regex("^(?:new\\s+task|task|to-?do)\\s*[:,]?\\s+(.+)$", OPT),
        Regex("^i\\s+(?:have|need)\\s+to\\s+(.+)$", OPT)
    )
    private val REMIND_PATTERNS = listOf(
        Regex("^(?:necesito|quiero|puedes|podr[ií]as)\\s+(?:que\\s+)?recordarme\\s+(?:que\\s+(?:tengo\\s+que\\s+)?|de\\s+)?(.+)$", OPT),
        Regex("^(?:necesito|quiero)\\s+que\\s+me\\s+recuerdes\\s+(?:que\\s+(?:tengo\\s+que\\s+)?|de\\s+)?(.+)$", OPT),
        Regex("^recu[eé]rdame\\s+(?:que\\s+(?:tengo\\s+que\\s+)?|de\\s+)?(.+)$", OPT),
        Regex("^remind\\s+me\\s+(?:to\\s+|that\\s+|about\\s+)?(.+)$", OPT)
    )
    private val NOTE_PATTERNS = listOf(
        Regex("^(?:anota|apunta|guarda|escribe|toma|crea|agrega|a[nñ]ade)\\s+(?:una\\s+)?nota\\s*[:,]?\\s*(?:que\\s+)?(.+)$", OPT),
        Regex("^(?:nota|idea)\\s*[:,]?\\s+(?:que\\s+)?(.+)$", OPT),
        Regex("^(?:anota|apunta|guarda)\\s+(?:esto\\s*[:,]?\\s*|que\\s+)?(.+)$", OPT),
        Regex("^(?:take|make|add|create|write)\\s+(?:a\\s+)?note\\s*(?:that|:|,)?\\s*(.+)$", OPT),
        Regex("^(?:note|idea|remember)\\s*(?:that|:|,)?\\s+(.+)$", OPT)
    )
    private val WATER = Regex(
        "^(?:(?:ya\\s+)?(?:me\\s+)?(?:tom[eé]|beb[ií])|agrega|a[nñ]ade|suma|i\\s+(?:drank|had)|add)\\s+(un|una|uno|1|dos|2|tres|3|a|one|two|three)\\s+vasos?\\s+de\\s+agua\\b.*$" +
            "|^(?:i\\s+(?:drank|had)|add)\\s+(a|one|two|three|\\d)\\s+glass(?:es)?\\s+of\\s+water\\b.*$",
        OPT
    )
    private val CHECK_PATTERNS = listOf(
        Regex("^(?:marca(?:r)?|chulea|completa(?:r)?|termin[eé]|hice|ya\\s+hice)\\s+(?:el\\s+h[aá]bito\\s+(?:de\\s+)?|mi\\s+h[aá]bito\\s+(?:de\\s+)?|el\\s+|la\\s+|mi\\s+)?(.+?)(?:\\s+como\\s+(?:hech[oa]|completad[oa]|list[oa]))?$", OPT),
        Regex("^(?:mark|check(?:\\s+off)?|complete|tick)\\s+(?:the\\s+habit\\s+|my\\s+)?(.+?)(?:\\s+as\\s+(?:done|complete(?:d)?))?(?:\\s+done)?$", OPT),
        Regex("^i\\s+did\\s+(?:my\\s+)?(.+)$", OPT)
    )
    private val SUMMARY = Regex(
        "^(?:¿\\s*)?(?:qu[eé]\\s+tengo\\s+(?:para\\s+)?hoy|c[oó]mo\\s+(?:est[aá]|va|viene)\\s+(?:mi|el)\\s+d[ií]a|resumen(?:\\s+del\\s+d[ií]a)?|dame\\s+el\\s+resumen|briefing|" +
            "what'?s\\s+(?:on\\s+)?my\\s+day|what\\s+do\\s+i\\s+have\\s+today|my\\s+day|daily\\s+briefing)\\s*\\??$",
        OPT
    )
    private val HABITS_STATUS = Regex(
        "^(?:¿\\s*)?(?:c[oó]mo\\s+voy\\s+(?:con\\s+)?(?:mis\\s+|los\\s+)?h[aá]bitos|qu[eé]\\s+h[aá]bitos\\s+me\\s+faltan|" +
            "how\\s+am\\s+i\\s+doing\\s+(?:with\\s+)?(?:my\\s+)?habits|habits?\\s+status|which\\s+habits\\s+are\\s+left)\\s*\\??$",
        OPT
    )

    /** "necesito Necesito que…" -> "necesito que…" (el dictado a veces repite). */
    private val STUTTER = Regex("\\b(\\p{L}+)(?:\\s+\\1\\b)+", OPT)

    fun parse(raw: String, now: LocalDateTime): Command {
        var text = STUTTER.replace(raw.trim(), "$1")
        // "Oye Jarvis," / "por favor" al principio, varias veces si hace falta.
        repeat(3) { text = WAKE.replaceFirst(text, "").trim() }
        text = TRAILING_PLEASE.replace(text, "").trim().trimEnd('.', '!')
        if (text.isEmpty()) return Command.Unknown(raw.trim())

        if (SUMMARY.matches(text)) return Command.TodaySummary
        if (HABITS_STATUS.matches(text)) return Command.HabitsStatus

        WATER.matchEntire(text)?.let { m ->
            val token = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() } ?: "1"
            val n = mapOf(
                "un" to 1, "una" to 1, "uno" to 1, "a" to 1, "one" to 1,
                "dos" to 2, "two" to 2, "tres" to 3, "three" to 3
            )[token.lowercase()] ?: token.toIntOrNull() ?: 1
            return Command.CheckHabit("water", n)
        }

        for (pattern in REMIND_PATTERNS) {
            pattern.matchEntire(text)?.let { return task(it.groupValues[1], now, remind = true) }
        }
        for (pattern in TASK_PATTERNS) {
            pattern.matchEntire(text)?.let { return task(it.groupValues[1], now, remind = false) }
        }
        for (pattern in NOTE_PATTERNS) {
            pattern.matchEntire(text)?.let { m ->
                val body = capitalize(m.groupValues[1].trim().trimEnd('.'))
                if (body.isNotEmpty()) return Command.AddNote(body)
            }
        }
        for (pattern in CHECK_PATTERNS) {
            pattern.matchEntire(text)?.let { m ->
                val name = m.groupValues[1].trim()
                if (name.isNotEmpty()) return Command.CheckHabit(name, null)
            }
        }
        return Command.Unknown(text)
    }

    private fun task(body: String, now: LocalDateTime, remind: Boolean): Command {
        val parsed = DateParser.parse(body, now)
        val title = cleanTitle(parsed.text)
        if (title.isEmpty()) return Command.Unknown(body)
        // Con hora dicha, el recordatorio sale a esa hora.
        return Command.AddTask(title, parsed.date, parsed.minutes, remind = remind || parsed.minutes != null)
    }

    /** "el buscar informacion" -> "Buscar informacion"; "necesito subir…" -> "Subir…". */
    fun cleanTitle(text: String): String {
        var t = text.trim().trim(',', ';', ':', '.', ' ')
        val leading = Regex(
            "^(?:el|la|los|las|un|una|que|de|del|to|a|necesito|debo|tengo\\s+que|hay\\s+que|i\\s+need\\s+to|i\\s+have\\s+to)\\s+",
            RegexOption.IGNORE_CASE
        )
        repeat(3) { t = leading.replaceFirst(t, "").trim() }
        return capitalize(t)
    }

    private fun capitalize(t: String): String = t.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

    // ---------------------------------------------------------------- Habitos

    /**
     * Palabras en espanol (o sinonimos) que llevan a los nombres de habitos en
     * ingles. "agua" encuentra "Water"; "leer" encuentra "Reading"...
     */
    private val SYNONYMS = mapOf(
        "agua" to "water", "vaso" to "water", "vasos" to "water", "hidratar" to "water",
        "lectura" to "reading", "leer" to "reading", "lei" to "reading", "libro" to "reading", "read" to "reading",
        "diario" to "diary", "journal" to "diary", "escribir" to "diary",
        "dormir" to "sleep", "dormi" to "sleep", "temprano" to "early", "acostarme" to "sleep",
        "piel" to "skincare", "skin" to "skincare", "cara" to "skincare",
        "porno" to "porn", "pornografia" to "porn",
        "redes" to "social", "sociales" to "social", "instagram" to "social", "tiktok" to "social",
        "limpiar" to "clean", "limpie" to "clean", "cuarto" to "room", "habitacion" to "room", "cuarto." to "room",
        "dieta" to "diet", "comida" to "diet", "comer" to "diet", "comi" to "diet",
        "gratitud" to "gratitude", "agradecer" to "gratitude", "agradecido" to "gratitude", "agradecimiento" to "gratitude",
        "ejercicio" to "exercise", "flexiones" to "push", "pushups" to "push", "meditar" to "meditate", "meditacion" to "meditation"
    )

    private fun words(text: String): List<String> =
        DateParser.stripAccents(text.lowercase())
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in STOP }

    private val STOP = setOf(
        "el", "la", "los", "las", "de", "del", "mi", "mis", "un", "una", "my", "the", "of", "to", "habito", "habit",
        "ya", "hoy", "today", "done", "hecho", "como", "as"
    )

    /**
     * La tarea pendiente a la que se refiere [query] ("llamar al banco"), o null.
     * Hace falta que coincida al menos la mitad de las palabras. Entre empates,
     * la que vence antes (atrasadas y de hoy primero).
     */
    fun matchTask(query: String, tasks: List<com.jarvis.app.data.Task>, today: java.time.LocalDate): com.jarvis.app.data.Task? {
        val q = words(query).toSet()
        if (q.isEmpty()) return null
        val needed = (q.size + 1) / 2
        return tasks.filter { !it.done }
            .map { task ->
                val name = words(task.title).toSet()
                task to q.count { word -> name.any { it == word || (word.length >= 4 && it.startsWith(word.take(4))) } }
            }
            .filter { it.second >= needed }
            .sortedWith(compareByDescending<Pair<com.jarvis.app.data.Task, Int>> { it.second }
                .thenBy { it.first.dueDate ?: (today.toEpochDay() + 10_000) })
            .firstOrNull()?.first
    }

    /** El habito al que se refiere [query], o null si ninguno se parece. */
    fun matchHabit(query: String, habits: List<Habit>): Habit? {
        val q = words(query).flatMap { listOf(it) + listOfNotNull(SYNONYMS[it]) }.toSet()
        if (q.isEmpty()) return null
        var best: Habit? = null
        var bestScore = 0
        for (habit in habits.filter { !it.archived }) {
            val name = words(habit.name + " " + habit.behavior).toSet()
            val score = q.count { word -> name.any { it == word || (word.length >= 4 && it.startsWith(word.take(4))) } }
            if (score > bestScore) {
                best = habit
                bestScore = score
            }
        }
        return best
    }
}
