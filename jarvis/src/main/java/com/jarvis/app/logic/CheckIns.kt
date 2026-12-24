package com.jarvis.app.logic

import com.jarvis.app.data.Habit
import com.jarvis.app.data.RoutineStep
import java.time.LocalDate

/**
 * "Check-ins": cada habito y cada paso de la rutina tiene SU hora. A esa hora
 * llega una notificacion que pregunta solo por el ("Did you read 10 pages
 * today?") y respondes ahi mismo: Yes, Not today o Later (en una hora).
 *
 * Aqui esta la parte pura (sin Android, con tests): leer y escribir las horas,
 * que esta pendiente y como se redacta cada pregunta.
 */
object CheckInLogic {

    /** Como mucho, estas horas por habito (el agua puede tener varias). */
    const val MAX_TIMES = 6

    /** "Later": se vuelve a preguntar dentro de este tiempo. */
    const val LATER_MINUTES = 60

    /** Hora que se propone para un habito nuevo: 9:00 PM. */
    const val DEFAULT_MINUTES = 21 * 60

    private const val MINUTES_PER_DAY = 24 * 60

    // ------------------------------------------------------------- Horas

    /** Horas validas, sin repetir y en orden. */
    fun normalize(times: List<Int>): List<Int> =
        times.filter { it in 0 until MINUTES_PER_DAY }.distinct().sorted().take(MAX_TIMES)

    /** "600,780" -> [600, 780]. Ignora lo que no sea una hora. */
    fun parse(text: String): List<Int> =
        normalize(text.split(',').mapNotNull { it.trim().toIntOrNull() })

    /** [780, 600] -> "600,780" (como se guarda en la base de datos). */
    fun format(times: List<Int>): String = normalize(times).joinToString(",")

    /** Las horas a las que se pregunta por este habito (vacio si no se pregunta). */
    fun times(habit: Habit): List<Int> = if (habit.askInCheckIns) parse(habit.askTimes) else emptyList()

    /** Las horas de un paso de la rutina (una o ninguna). */
    fun times(step: RoutineStep): List<Int> = listOfNotNull(step.askMinutes).let(::normalize)

    /** La ultima hora que ya llego hoy (a las [nowMinutes]), o null si aun ninguna. */
    fun lastDue(times: List<Int>, nowMinutes: Int): Int? = normalize(times).lastOrNull { it <= nowMinutes }

    /** La siguiente hora de hoy despues de [nowMinutes], o null. */
    fun nextToday(times: List<Int>, nowMinutes: Int): Int? = normalize(times).firstOrNull { it > nowMinutes }

    /**
     * Copias de seguridad de antes de la v0.8.1 (sin "askTimes"): la misma
     * regla que la migracion de la base de datos. Su recordatorio; si no, la
     * hora de su plan; si no, las 9:00 PM. Si no se preguntaba, nada.
     */
    fun legacyTimes(askInCheckIns: Boolean, reminderMinutes: Int?, cue: String, timeMinutes: Int?): String = when {
        reminderMinutes != null -> format(listOf(reminderMinutes))
        !askInCheckIns -> ""
        cue == Habit.CUE_TIME && timeMinutes != null -> format(listOf(timeMinutes))
        else -> format(listOf(DEFAULT_MINUTES))
    }

    /** "9:00 PM" · "10:00 AM · 1:00 PM" · "Not asked". */
    fun label(times: List<Int>, is24Hour: Boolean): String =
        if (times.isEmpty()) "Not asked" else normalize(times).joinToString(" · ") { Formats.time(it, is24Hour) }

    // -------------------------------------------------------- Que preguntar

    /** Un habito o un paso de la rutina por el que se puede preguntar. */
    sealed interface Item {
        /** Identifica la notificacion: "habit:4", "routine:2". */
        val key: String
        val times: List<Int>

        data class OfHabit(val habit: Habit) : Item {
            override val key get() = habitKey(habit.id)
            override val times get() = times(habit)
        }

        data class OfStep(val step: RoutineStep) : Item {
            override val key get() = stepKey(step.id)
            override val times get() = times(step)
        }
    }

    const val KIND_HABIT = "habit"
    const val KIND_ROUTINE = "routine"

    fun habitKey(id: Long) = "$KIND_HABIT:$id"
    fun stepKey(id: Long) = "$KIND_ROUTINE:$id"

    /**
     * ¿Toca preguntar por este habito el dia [day]? Si: no esta archivado,
     * tiene horas, toca ese dia, aun no esta hecho y no dijiste "Not today".
     * No mira la hora: eso lo decide quien pregunta.
     */
    fun canAsk(habit: Habit, index: CheckIndex, day: LocalDate, skipped: Set<String>): Boolean =
        !habit.archived &&
            times(habit).isNotEmpty() &&
            HabitStats.isScheduled(habit.days, day) &&
            !index.isDone(habit, day.toEpochDay()) &&
            habitKey(habit.id) !in skipped

    /** Lo mismo para un paso de la rutina ([doneSteps]: los pasos ya marcados ese dia). */
    fun canAsk(step: RoutineStep, doneSteps: Set<Long>, skipped: Set<String>): Boolean =
        step.askMinutes != null && step.id !in doneSteps && stepKey(step.id) !in skipped

    /**
     * Todo lo pendiente cuya hora ya llego hoy ("Check in now"): primero lo
     * mas reciente, y a la misma hora la rutina antes que los habitos.
     */
    fun pending(
        habits: List<Habit>,
        steps: List<RoutineStep>,
        index: CheckIndex,
        doneSteps: Set<Long>,
        day: LocalDate,
        nowMinutes: Int,
        skipped: Set<String>
    ): List<Item> {
        val items = steps.filter { canAsk(it, doneSteps, skipped) }.map { Item.OfStep(it) } +
            habits.filter { canAsk(it, index, day, skipped) }.map { Item.OfHabit(it) }
        return items
            .mapNotNull { item -> lastDue(item.times, nowMinutes)?.let { item to it } }
            .sortedWith(
                compareByDescending<Pair<Item, Int>> { it.second }
                    .thenBy { if (it.first is Item.OfStep) 0 else 1 }
                    .thenBy { order(it.first) }
            )
            .map { it.first }
    }

    /** Lo siguiente que se preguntara hoy, con su hora (para decirlo en pantalla). */
    fun upcoming(
        habits: List<Habit>,
        steps: List<RoutineStep>,
        index: CheckIndex,
        doneSteps: Set<Long>,
        day: LocalDate,
        nowMinutes: Int,
        skipped: Set<String>
    ): Pair<Item, Int>? {
        val items = steps.filter { canAsk(it, doneSteps, skipped) }.map { Item.OfStep(it) } +
            habits.filter { canAsk(it, index, day, skipped) }.map { Item.OfHabit(it) }
        return items
            .mapNotNull { item -> nextToday(item.times, nowMinutes)?.let { item to it } }
            .minWithOrNull(compareBy<Pair<Item, Int>> { it.second }.thenBy { if (it.first is Item.OfStep) 0 else 1 })
    }

    private fun order(item: Item): Long = when (item) {
        is Item.OfHabit -> item.habit.position * 1_000_000L + item.habit.id
        is Item.OfStep -> item.step.position * 1_000_000L + item.step.id
    }

    // --------------------------------------------------------- Las frases

    /** Un habito con contador (agua: 8 vasos) se responde de otra forma. */
    fun isCounter(habit: Habit): Boolean = habit.target > 1

    /** La pregunta principal de la notificacion. */
    fun question(habit: Habit, count: Int): String {
        if (isCounter(habit)) {
            val unit = habit.unit.trim().ifEmpty { "times" }
            return "$count of ${habit.target} $unit so far today."
        }
        val behavior = Formats.lowerFirst(Formats.stripEndPunctuation(habit.behavior))
        return if (behavior.isEmpty()) "Did you keep this habit today?" else "Did you $behavior today?"
    }

    /** "Make your bed" -> "Did you make your bed?" */
    fun question(step: RoutineStep): String {
        val what = Formats.lowerFirst(Formats.stripEndPunctuation(step.title))
        return if (what.isEmpty()) "Did you do this step?" else "Did you $what?"
    }

    /**
     * Una linea extra debajo de la pregunta: el aviso "never miss twice" si
     * fallaste la ultima vez; si no, tu plan; si no, la version de dos minutos.
     */
    fun hint(habit: Habit, missedLastTime: Boolean, is24Hour: Boolean): String? {
        if (missedLastTime) return "You missed it last time. Never miss twice."
        val plan = Intention.forHabit(habit, is24Hour)
        if (plan.isNotEmpty()) return plan
        if (habit.tinyVersion.isNotBlank()) return "Two-minute version: ${habit.tinyVersion.trim()}"
        return null
    }

    /** "📖 Reading" */
    fun title(habit: Habit): String =
        listOf(habit.emoji.trim(), habit.name.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    /** Lo que se ve un momento despues de responder Yes a un habito: titulo y texto. */
    fun habitSummary(habit: Habit, done: Int, total: Int): Pair<String, String> {
        val tally = "$done of $total habits done today."
        return if (total > 0 && done >= total) {
            "All caught up" to "$tally Great work."
        } else {
            "Got it" to "${title(habit)} is done. $tally"
        }
    }

    /** Lo mismo para la rutina de la manana. */
    fun routineSummary(done: Int, total: Int): Pair<String, String> =
        if (total > 0 && done >= total) {
            "Morning routine complete" to "$done of $total steps done. Great start."
        } else {
            "Got it" to "Morning routine: $done of $total steps done."
        }
}
