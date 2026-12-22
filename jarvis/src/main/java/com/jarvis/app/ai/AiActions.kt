package com.jarvis.app.ai

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Lo que la IA puede hacer en la app cuando se lo pides con tus palabras
 * ("necesito que me agendes subir el proceso de SAP hoy a las 6"):
 * solo agregar o marcar cosas, nunca borrar.
 */
sealed interface AiAction {
    data class AddTask(val title: String, val date: LocalDate?, val minutes: Int?, val remind: Boolean) : AiAction
    data class AddNote(val text: String) : AiAction
    data class CheckHabit(val habit: String, val amount: Int?) : AiAction
    data class CompleteTask(val title: String) : AiAction
    /** Un evento en el calendario del celular ([minutes] null = todo el dia). */
    data class AddEvent(
        val title: String,
        val date: LocalDate?,
        val minutes: Int?,
        val duration: Int?,
        val location: String
    ) : AiAction
}

/**
 * La IA responde con su texto y, si le pediste crear o marcar algo, una
 * ultima linea asi:
 *
 *   ACTIONS: [{"type":"add_task","title":"Subir el proceso de SAP","date":"2026-12-18","time":"18:00"}]
 *
 * Aqui se separa esa linea del texto que se muestra y se lee en voz alta.
 * Si la IA la escribe mal, se ignora (mejor no hacer nada que hacer algo raro).
 * Logica pura, probada con tests.
 */
object AiActions {

    /** Como maximo, para que un error de la IA no llene la app de tareas. */
    const val MAX_ACTIONS = 5

    data class Parsed(val text: String, val actions: List<AiAction>)

    /** "ACTIONS:" al principio de una linea (tambien **ACTIONS:** o "Action:"). */
    private val MARKER = Regex("(?im)^[\\s>*`]*actions?\\**\\s*:")

    /** Un bloque ```json ... ``` con acciones, por si la IA no puso "ACTIONS:". */
    private val FENCE = Regex("```(?:json)?\\s*([\\[{][\\s\\S]*?[\\]}])\\s*```")

    private val TIME = Regex("^(\\d{1,2}):(\\d{2})")

    fun parse(reply: String): Parsed {
        val marker = MARKER.find(reply)
        if (marker != null) {
            val text = reply.substring(0, marker.range.first)
            val json = reply.substring(marker.range.last + 1)
            return Parsed(tidy(text), decode(json))
        }
        val fence = FENCE.findAll(reply).lastOrNull { "\"type\"" in it.groupValues[1] }
        if (fence != null) {
            val text = reply.removeRange(fence.range)
            return Parsed(tidy(text), decode(fence.groupValues[1]))
        }
        return Parsed(reply.trim(), emptyList())
    }

    private fun tidy(text: String): String = text.trim().removeSuffix("```").trimEnd()

    private fun decode(raw: String): List<AiAction> {
        val s = raw.replace("```json", "").replace("```", "").trim()
        val start = s.indexOfFirst { it == '[' || it == '{' }
        if (start < 0) return emptyList()
        val body = s.substring(start)
        val array = try {
            if (body.startsWith("[")) {
                JSONArray(body.substring(0, body.lastIndexOf(']') + 1))
            } else {
                val obj = JSONObject(body.substring(0, body.lastIndexOf('}') + 1))
                obj.optJSONArray("actions") ?: JSONArray().put(obj)
            }
        } catch (e: Exception) {
            return emptyList()
        }
        return (0 until array.length())
            .mapNotNull { i -> array.optJSONObject(i)?.let(::action) }
            .take(MAX_ACTIONS)
    }

    private fun date(text: String): LocalDate? = try {
        if (text.isEmpty()) null else LocalDate.parse(text.take(10))
    } catch (e: Exception) {
        null
    }

    private fun minutes(text: String): Int? = TIME.find(text)?.let { m ->
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        if (h in 0..23 && min in 0..59) h * 60 + min else null
    }

    private fun action(o: JSONObject): AiAction? {
        fun str(vararg keys: String): String =
            keys.firstNotNullOfOrNull { k -> o.optString(k).trim().takeIf { it.isNotEmpty() && it != "null" } }.orEmpty()

        return when (o.optString("type").trim().lowercase().replace('-', '_').replace(' ', '_')) {
            "add_task", "task", "create_task", "new_task" -> {
                val title = str("title", "task", "text").take(200)
                if (title.isEmpty()) return null
                val date = date(str("date", "due", "day"))
                val minutes = minutes(str("time", "hour", "start"))
                val remind = if (o.has("remind")) o.optBoolean("remind", minutes != null) else minutes != null
                AiAction.AddTask(title, date, minutes, remind)
            }

            "add_note", "note", "create_note", "new_note" ->
                str("text", "note", "title").take(2000).takeIf { it.isNotEmpty() }?.let { AiAction.AddNote(it) }

            "check_habit", "habit", "mark_habit", "complete_habit" -> {
                val habit = str("habit", "name", "title")
                if (habit.isEmpty()) return null
                val amount = if (o.has("amount")) o.optInt("amount", 0).takeIf { it > 0 }?.coerceAtMost(50) else null
                AiAction.CheckHabit(habit, amount)
            }

            "complete_task", "done_task", "finish_task", "mark_task_done" ->
                str("title", "task", "text").takeIf { it.isNotEmpty() }?.let { AiAction.CompleteTask(it) }

            "add_event", "event", "create_event", "new_event", "calendar_event", "add_calendar_event", "schedule_event" -> {
                val title = str("title", "event", "name", "text").take(200)
                if (title.isEmpty()) return null
                val duration = when {
                    o.has("minutes") -> o.optInt("minutes", 0)
                    o.has("duration") -> o.optInt("duration", 0)
                    else -> 0
                }.takeIf { it in 5..(24 * 60) }
                AiAction.AddEvent(
                    title = title,
                    date = date(str("date", "day")),
                    minutes = minutes(str("time", "hour", "start")),
                    duration = duration,
                    location = str("location", "place", "where").take(200)
                )
            }

            else -> null
        }
    }
}
