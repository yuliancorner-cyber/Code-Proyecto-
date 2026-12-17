package com.jarvis.app.capture

import com.jarvis.app.ai.AiException
import com.jarvis.app.ai.AiReply
import com.jarvis.app.ai.AiText
import com.jarvis.app.alarm.BriefingLoader
import com.jarvis.app.data.AppData
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Task
import com.jarvis.app.logic.Command
import com.jarvis.app.logic.DaySummary
import com.jarvis.app.logic.Formats
import com.jarvis.app.logic.HabitStats
import com.jarvis.app.logic.Language
import com.jarvis.app.logic.VoiceCommands
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime

/** Lo que JARVIS hizo con una orden: que decir, que mostrar y como deshacerlo. */
data class VoiceResult(
    /** Frases que JARVIS dice en voz alta (y se muestran). */
    val spoken: List<String>,
    /** Una linea extra para la pantalla (p. ej. el titulo de la tarea creada). */
    val detail: String? = null,
    /** Deshacer lo que se hizo, o null si no hay nada que deshacer. */
    val undo: (suspend () -> Unit)? = null,
    /** true si [spoken] esta en espanol (respuestas de la IA): cambia la voz. */
    val spanish: Boolean = false,
    /** Quien respondio, si fue la IA ("On this phone · Gemma 4 E2B"). */
    val aiSource: String? = null
)

/**
 * Ejecuta las ordenes de voz (o escritas) sobre los datos de la app.
 * Las respuestas son en ingles, como el resto de JARVIS.
 */
object VoiceActions {

    /**
     * Para lo que no es una orden conocida. La capa de IA lo asigna (y responde
     * la pregunta); si devuelve null (IA apagada), la frase se guarda como nota.
     * Si la IA falla lanza AiException con un mensaje para el usuario.
     */
    @Volatile
    var askAi: (suspend (String) -> AiReply?)? = null

    suspend fun run(text: String, now: LocalDateTime = LocalDateTime.now()): VoiceResult =
        execute(VoiceCommands.parse(text, now), now)

    suspend fun execute(command: Command, now: LocalDateTime = LocalDateTime.now()): VoiceResult =
        withContext(Dispatchers.IO) {
            val repo = AppGraph.repo
            val today = now.toLocalDate()
            when (command) {
                is Command.AddTask -> {
                    val task = Task(
                        title = command.title,
                        dueDate = command.date?.toEpochDay(),
                        dueMinutes = command.minutes,
                        reminderBefore = if (command.remind) 0 else null
                    )
                    val id = repo.saveTask(task, emptyList())
                    VoiceResult(
                        spoken = listOf("Done. I added the task${whenText(command.date, command.minutes, today)}."),
                        detail = command.title,
                        undo = { repo.deleteTask(id) }
                    )
                }

                is Command.AddNote -> {
                    val id = repo.quickNote(command.text)
                    VoiceResult(
                        spoken = listOf("Got it. I saved that in your Inbox."),
                        detail = command.text,
                        undo = { repo.deleteNote(id) }
                    )
                }

                is Command.CheckHabit -> {
                    val habits = repo.habits.all()
                    val habit = VoiceCommands.matchHabit(command.habit, habits)
                    if (habit == null) {
                        unknown("${command.habit}")
                    } else {
                        val day = today.toEpochDay()
                        val before = repo.habits.check(habit.id, day)?.count ?: 0
                        val target = maxOf(1, habit.target)
                        val after = if (command.amount == null) target else (before + command.amount).coerceAtMost(target)
                        repo.setHabitCount(habit.id, day, after)
                        val spoken = if (target > 1) {
                            val unit = habit.unit.ifBlank { "times" }
                            if (HabitStats.isDone(after, target)) "${habit.name}: $after of $target $unit. Goal reached, well done."
                            else "${habit.name}: $after of $target $unit."
                        } else {
                            "Done. ${habit.name} is checked for today."
                        }
                        VoiceResult(
                            spoken = listOf(spoken),
                            detail = listOf(habit.emoji, habit.name).filter { it.isNotBlank() }.joinToString(" "),
                            undo = { repo.setHabitCount(habit.id, day, before) }
                        )
                    }
                }

                Command.TodaySummary -> {
                    val briefing = BriefingLoader.load(now)
                    VoiceResult(spoken = briefing.all)
                }

                Command.HabitsStatus -> {
                    VoiceResult(spoken = listOf(DaySummary.habitsSentence(snapshot(), today)))
                }

                is Command.Unknown -> unknown(command.text)
            }
        }

    /** Pregunta a la IA; si no hay IA (o falla), guarda la frase como nota. */
    private suspend fun unknown(text: String): VoiceResult {
        val ai = askAi
        var problem: String? = null
        if (ai != null) {
            try {
                val reply = ai(text)
                if (reply != null && reply.text.isNotBlank()) {
                    val sentences = AiText.forSpeech(reply.text)
                    return VoiceResult(
                        spoken = sentences.ifEmpty { listOf(reply.text.trim()) },
                        spanish = Language.isSpanish(
                            reply.text,
                            ifUnsure = Language.isSpanish(text, ifUnsure = AppGraph.settings.value.voiceLanguage != "en-US")
                        ),
                        aiSource = reply.source
                    )
                }
            } catch (e: AiException) {
                problem = e.message
            } catch (e: Exception) {
                problem = "The AI failed."
            }
        }
        val id = AppGraph.repo.quickNote(text)
        val saved = "I saved it as a note in your Inbox."
        return VoiceResult(
            spoken = if (problem != null) listOf(problem, saved)
            else listOf("I'm not sure what you meant, so I saved it as a note in your Inbox."),
            detail = text,
            undo = { AppGraph.repo.deleteNote(id) }
        )
    }

    /** " for tomorrow at 3:00 PM", " for today", "" ... */
    fun whenText(date: LocalDate?, minutes: Int?, today: LocalDate): String {
        val parts = mutableListOf<String>()
        if (date != null) parts += "for " + Formats.relativeDate(date, today).let { if (it.first().isUpperCase() && it in setOf("Today", "Tomorrow", "Yesterday")) it.lowercase() else it }
        if (minutes != null) parts += "at " + Formats.time(minutes)
        return if (parts.isEmpty()) "" else " " + parts.joinToString(" ")
    }

    private suspend fun snapshot(): AppData = AppGraph.repo.snapshot()
}
