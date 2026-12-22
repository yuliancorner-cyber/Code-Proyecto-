package com.jarvis.app.ai

import com.jarvis.app.calendar.PhoneCalendar
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Habit
import com.jarvis.app.data.Task
import com.jarvis.app.logic.Formats
import com.jarvis.app.logic.HabitStats
import com.jarvis.app.logic.VoiceCommands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Lo que se hizo con las acciones de la IA.
 * [lines]: para la pantalla ("✓ Task added: … · Today, 6:00 PM").
 * [confirmations]: frases en ingles por si la IA no dijo nada.
 * [undo]: deshace todo, o null si no se hizo nada.
 */
data class ActionResult(
    val lines: List<String>,
    val confirmations: List<String>,
    val undo: (suspend () -> Unit)?
)

/** Ejecuta en la app lo que pidio la IA (agregar y marcar; nunca borrar ni enviar mensajes). */
object ActionRunner {

    suspend fun run(actions: List<AiAction>, now: LocalDateTime = LocalDateTime.now()): ActionResult =
        withContext(Dispatchers.IO) {
            val repo = AppGraph.repo
            val today = now.toLocalDate()
            val nowMinutes = now.hour * 60 + now.minute
            val lines = mutableListOf<String>()
            val said = mutableListOf<String>()
            val undos = mutableListOf<suspend () -> Unit>()

            for (action in actions) {
                when (action) {
                    is AiAction.AddTask -> {
                        // Solo hora: hoy si aun no ha pasado, si no manana.
                        val date = action.date
                            ?: action.minutes?.let { if (it > nowMinutes) today else today.plusDays(1) }
                        val id = repo.saveTask(
                            Task(
                                title = action.title,
                                dueDate = date?.toEpochDay(),
                                dueMinutes = action.minutes,
                                reminderBefore = if (action.remind) 0 else null
                            ),
                            emptyList()
                        )
                        undos += { repo.deleteTask(id) }
                        lines += "✓ Task added: ${action.title}${whenLabel(date, action.minutes, today)}"
                        said += "I added the task ${action.title}${spokenWhen(date, action.minutes, today)}."
                    }

                    is AiAction.AddNote -> {
                        val id = repo.quickNote(action.text)
                        undos += { repo.deleteNote(id) }
                        lines += "✓ Note saved: ${action.text.take(80)}${if (action.text.length > 80) "…" else ""}"
                        said += "I saved the note."
                    }

                    is AiAction.CheckHabit -> {
                        val habit = VoiceCommands.matchHabit(action.habit, repo.habits.all())
                        if (habit == null) {
                            lines += "✗ No habit called “${action.habit}”"
                            said += "I couldn't find a habit called ${action.habit}."
                        } else {
                            val done = checkHabit(habit, action.amount, today)
                            undos += done.undo
                            lines += "✓ Habit: ${done.detail}"
                            said += done.spoken
                        }
                    }

                    is AiAction.AddEvent -> {
                        // Solo hora: hoy si aun no ha pasado, si no manana. Sin nada: hoy.
                        val date = action.date
                            ?: action.minutes?.let { if (it > nowMinutes) today else today.plusDays(1) }
                            ?: today
                        val context = AppGraph.appContext
                        val settings = AppGraph.settings.value
                        val result = if (settings.calendarEnabled) {
                            PhoneCalendar.add(context, settings, action.title, date, action.minutes, action.duration, action.location)
                        } else PhoneCalendar.AddResult.NoPermission
                        if (result is PhoneCalendar.AddResult.Added) {
                            undos += { PhoneCalendar.delete(context, result.eventId) }
                            lines += "✓ Event added: ${action.title}${whenLabel(date, action.minutes, today)}"
                            said += "I put ${action.title} on your calendar${spokenWhen(date, action.minutes, today)}."
                        } else {
                            // Sin calendario conectado no se pierde: queda como tarea.
                            val id = repo.saveTask(
                                Task(
                                    title = action.title,
                                    dueDate = date.toEpochDay(),
                                    dueMinutes = action.minutes,
                                    location = action.location,
                                    reminderBefore = if (action.minutes != null) 0 else null
                                ),
                                emptyList()
                            )
                            undos += { repo.deleteTask(id) }
                            lines += "✓ Task added (calendar not connected): ${action.title}${whenLabel(date, action.minutes, today)}"
                            said += "Your calendar isn't connected, so I added ${action.title} as a task${spokenWhen(date, action.minutes, today)}."
                        }
                    }

                    is AiAction.CompleteTask -> {
                        val task = VoiceCommands.matchTask(action.title, repo.tasks.all(), today)
                        if (task == null) {
                            lines += "✗ No open task like “${action.title}”"
                            said += "I couldn't find that task."
                        } else {
                            repo.setTaskDone(task.id, true)
                            undos += { repo.setTaskDone(task.id, false) }
                            lines += "✓ Done: ${task.title}"
                            said += "I marked ${task.title} as done."
                        }
                    }
                }
            }
            ActionResult(
                lines = lines,
                confirmations = said,
                undo = if (undos.isEmpty()) null else ({ undos.asReversed().forEach { it() } })
            )
        }

    /** Resultado de marcar un habito: que decir, que mostrar y como deshacerlo. */
    class HabitCheck(val spoken: String, val detail: String, val undo: suspend () -> Unit)

    /** Marca [habit] hoy ([amount] veces; null = completarlo). */
    suspend fun checkHabit(habit: Habit, amount: Int?, today: LocalDate): HabitCheck {
        val repo = AppGraph.repo
        val day = today.toEpochDay()
        val before = repo.habits.check(habit.id, day)?.count ?: 0
        val target = maxOf(1, habit.target)
        val after = if (amount == null) target else (before + amount).coerceAtMost(target)
        repo.setHabitCount(habit.id, day, after)
        val spoken = if (target > 1) {
            val unit = habit.unit.ifBlank { "times" }
            if (HabitStats.isDone(after, target)) "${habit.name}: $after of $target $unit. Goal reached, well done."
            else "${habit.name}: $after of $target $unit."
        } else {
            "Done. ${habit.name} is checked for today."
        }
        return HabitCheck(
            spoken = spoken,
            detail = listOf(habit.emoji, habit.name).filter { it.isNotBlank() }.joinToString(" "),
            undo = { repo.setHabitCount(habit.id, day, before) }
        )
    }

    /** " · Today, 6:00 PM" */
    private fun whenLabel(date: LocalDate?, minutes: Int?, today: LocalDate): String {
        val parts = listOfNotNull(date?.let { Formats.relativeDate(it, today) }, minutes?.let { Formats.time(it) })
        return if (parts.isEmpty()) "" else " · " + parts.joinToString(", ")
    }

    /** " for today at 6:00 PM" */
    private fun spokenWhen(date: LocalDate?, minutes: Int?, today: LocalDate): String {
        val parts = mutableListOf<String>()
        if (date != null) {
            val label = Formats.relativeDate(date, today)
            parts += "for " + if (label in setOf("Today", "Tomorrow")) label.lowercase() else label
        }
        if (minutes != null) parts += "at " + Formats.time(minutes)
        return if (parts.isEmpty()) "" else " " + parts.joinToString(" ")
    }
}
