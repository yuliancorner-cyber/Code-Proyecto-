package com.jarvis.app.ai

import com.jarvis.app.data.AppGraph
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Una pregunta de la charla con JARVIS y su respuesta (o el error). */
data class AskTurn(
    val id: Long,
    val question: String,
    val answer: String? = null,
    val error: String? = null,
    val source: String = ""
) {
    val pending: Boolean get() = answer == null && error == null
}

/**
 * La charla de la pantalla "Ask JARVIS". Vive en memoria (no se guarda): si
 * sales de la pantalla y vuelves, sigue ahi; al cerrar la app se borra.
 * Las preguntas se responden aunque salgas de la pantalla.
 */
object AskSession {

    private val state = MutableStateFlow<List<AskTurn>>(emptyList())
    val turns: StateFlow<List<AskTurn>> = state

    private var job: Job? = null
    private var nextId = 1L

    val busy: Boolean get() = state.value.any { it.pending }

    fun ask(question: String) {
        val text = question.trim()
        if (text.isEmpty() || busy) return
        val history = state.value.filter { it.answer != null }.flatMap {
            listOf(ChatMessage("user", it.question), ChatMessage("assistant", it.answer!!))
        }
        val turn = AskTurn(id = nextId++, question = text)
        state.value = state.value + turn
        job = AppGraph.scope.launch {
            val updated = try {
                val reply = Assistant.ask(text, history)
                turn.copy(answer = reply.text, source = reply.source)
            } catch (e: AiException) {
                turn.copy(error = e.message ?: "The AI failed.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                turn.copy(error = "Stopped.")
            } catch (e: Exception) {
                turn.copy(error = "The AI failed: ${e.message ?: e.javaClass.simpleName}")
            }
            state.value = state.value.map { if (it.id == turn.id) updated else it }
        }
    }

    /** Vuelve a preguntar la ultima pregunta que fallo. */
    fun retry(turn: AskTurn) {
        state.value = state.value.filterNot { it.id == turn.id }
        ask(turn.question)
    }

    fun clear() {
        job?.cancel()
        state.value = emptyList()
    }
}
