package com.jarvis.app.capture

import com.jarvis.app.ai.ActionRunner
import com.jarvis.app.ai.AiException
import com.jarvis.app.ai.AiReply
import com.jarvis.app.ai.AiText
import com.jarvis.app.ai.ChatMessage
import com.jarvis.app.alarm.BriefingLoader
import com.jarvis.app.data.AppData
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Task
import com.jarvis.app.logic.Command
import com.jarvis.app.logic.DaySummary
import com.jarvis.app.logic.Formats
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
    val aiSource: String? = null,
    /** Lo que respondio la IA (para seguir la conversacion), o null. */
    val aiAnswer: String? = null
)

/**
 * Ejecuta las ordenes de voz (o escritas) sobre los datos de la app.
 * Las respuestas son en ingles, como el resto de JARVIS.
 */
object VoiceActions {

    /**
     * Para lo que no es una orden conocida. La capa de IA lo asigna (responde
     * la pregunta o pide crear/marcar cosas); si devuelve null (IA apagada), la
     * frase se guarda como nota. Si la IA falla lanza AiException con un
     * mensaje para el usuario. El segundo parametro es la charla hasta ahora.
     */
    @Volatile
    var askAi: (suspend (String, List<ChatMessage>) -> AiReply?)? = null

    /**
     * ¿Respondera JARVIS en espanol? Las ordenes se confirman en ingles; lo
     * demas lo responde la IA en el idioma en que hablaste. Sirve para dejar
     * lista la voz mientras JARVIS piensa.
     */
    fun likelySpanishReply(text: String, now: LocalDateTime = LocalDateTime.now()): Boolean =
        VoiceCommands.parse(text, now) is Command.Unknown &&
            Language.isSpanish(text, ifUnsure = AppGraph.settings.value.voiceLanguage != "en-US")

    /** [history] = lo hablado antes en la misma ventana (para preguntas de seguimiento). */
    suspend fun run(
        text: String,
        now: LocalDateTime = LocalDateTime.now(),
        history: List<ChatMessage> = emptyList()
    ): VoiceResult = execute(VoiceCommands.parse(text, now), now, history)

    suspend fun execute(
        command: Command,
        now: LocalDateTime = LocalDateTime.now(),
        history: List<ChatMessage> = emptyList()
    ): VoiceResult =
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
                    val habit = VoiceCommands.matchHabit(command.habit, repo.habits.all())
                    if (habit == null) {
                        unknown(command.habit, now, history)
                    } else {
                        val done = ActionRunner.checkHabit(habit, command.amount, today)
                        VoiceResult(spoken = listOf(done.spoken), detail = done.detail, undo = done.undo)
                    }
                }

                Command.TodaySummary -> {
                    val briefing = BriefingLoader.load(now)
                    VoiceResult(spoken = briefing.all)
                }

                Command.HabitsStatus -> {
                    VoiceResult(spoken = listOf(DaySummary.habitsSentence(snapshot(), today)))
                }

                is Command.Unknown -> unknown(command.text, now, history)
            }
        }

    /**
     * Pregunta a la IA (que puede responder o crear/marcar cosas); si no hay
     * IA (o falla), guarda la frase como nota.
     */
    private suspend fun unknown(text: String, now: LocalDateTime, history: List<ChatMessage>): VoiceResult {
        val ai = askAi
        var problem: String? = null
        if (ai != null) {
            try {
                val reply = ai(text, history)
                if (reply != null && (reply.text.isNotBlank() || reply.actions.isNotEmpty())) {
                    val done = if (reply.actions.isEmpty()) null else ActionRunner.run(reply.actions, now)
                    val answer = reply.text.ifBlank { done?.confirmations?.joinToString(" ").orEmpty() }
                    val sentences = AiText.forSpeech(answer)
                    return VoiceResult(
                        spoken = sentences.ifEmpty { listOf(answer.trim()) },
                        detail = done?.lines?.joinToString("\n")?.ifBlank { null },
                        undo = done?.undo,
                        spanish = Language.isSpanish(
                            answer,
                            ifUnsure = Language.isSpanish(text, ifUnsure = AppGraph.settings.value.voiceLanguage != "en-US")
                        ),
                        aiSource = reply.source,
                        aiAnswer = answer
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
