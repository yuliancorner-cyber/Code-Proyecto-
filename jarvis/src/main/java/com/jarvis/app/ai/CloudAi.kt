package com.jarvis.app.ai

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/** Un mensaje de la conversacion con la IA. role = "system", "user" o "assistant". */
data class ChatMessage(val role: String, val content: String)

/** Algo salio mal al hablar con la IA. [message] se muestra tal cual al usuario. */
class AiException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Cliente para servicios de IA en la nube con la API de chat de OpenAI
 * (Groq, Gemini, OpenRouter, Ollama...). Sin librerias extra: HTTP y JSON.
 *
 * La clave nunca se escribe en el codigo ni en los registros: se pasa aqui
 * desde los ajustes privados del celular.
 */
class CloudAi(
    baseUrl: String,
    private val apiKey: String,
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 60_000
) {
    private val base = baseUrl.trim().trimEnd('/')

    /** Envia la conversacion y devuelve la respuesta de la IA. */
    fun chat(model: String, messages: List<ChatMessage>, maxTokens: Int = 700, temperature: Double = 0.5): String {
        if (model.isBlank()) throw AiException("Choose a model first (Settings › AI › Load models).")
        val body = JSONObject()
            .put("model", model)
            .put("messages", JSONArray().apply {
                messages.forEach { put(JSONObject().put("role", it.role).put("content", it.content)) }
            })
            .put("max_tokens", maxTokens)
            .put("temperature", temperature)
            .put("stream", false)
        val json = request("POST", "/chat/completions", body.toString())
        val choice = json.optJSONArray("choices")?.optJSONObject(0)
            ?: throw AiException("The AI sent an empty answer. Try again.")
        val content = choice.optJSONObject("message")?.optString("content").orEmpty()
        val text = AiText.clean(content)
        if (text.isBlank()) {
            val reason = choice.optString("finish_reason")
            throw AiException(
                if (reason == "length") "The answer was too long and got cut. Try a shorter question."
                else "The AI sent an empty answer. Try again or choose another model."
            )
        }
        return text
    }

    /** Los modelos que ofrece el servicio (ids tal como los devuelve). */
    fun models(): List<String> {
        val json = request("GET", "/models", null)
        val data = json.optJSONArray("data") ?: json.optJSONArray("models") ?: return emptyList()
        return (0 until data.length()).mapNotNull { i ->
            val item = data.opt(i)
            when (item) {
                is JSONObject -> item.optString("id").ifEmpty { item.optString("name") }.takeIf { it.isNotBlank() }
                is String -> item
                else -> null
            }
        }
    }

    private fun request(method: String, path: String, body: String?): JSONObject {
        if (base.isEmpty() || !(base.startsWith("https://") || base.startsWith("http://"))) {
            throw AiException("The service address is missing or invalid (it must start with https://).")
        }
        val connection = try {
            URL(base + path).openConnection() as HttpURLConnection
        } catch (e: Exception) {
            throw AiException("The service address is invalid.", e)
        }
        try {
            connection.requestMethod = method
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.setRequestProperty("Accept", "application/json")
            if (apiKey.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            // OpenRouter pide identificar la app (opcional, sin datos personales).
            connection.setRequestProperty("X-Title", "JARVIS")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw AiException(errorMessage(code, text))
            return try {
                JSONObject(text)
            } catch (e: Exception) {
                throw AiException("The service sent something that isn't a valid answer.", e)
            }
        } catch (e: AiException) {
            throw e
        } catch (e: UnknownHostException) {
            throw AiException("No internet connection (or the service address is wrong).", e)
        } catch (e: SocketTimeoutException) {
            throw AiException("The service took too long to answer. Try again.", e)
        } catch (e: IOException) {
            throw AiException("Couldn't reach the service: ${e.message ?: "network error"}.", e)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** Traduce los errores HTTP a algo que se entienda. */
        fun errorMessage(code: Int, body: String): String {
            val detail = try {
                val json = JSONObject(body)
                val error: Any? = json.opt("error")
                if (error is JSONObject) error.optString("message")
                else if (error is String) error
                else json.optString("message")
            } catch (e: Exception) {
                ""
            }.trim().take(200)
            val base = when (code) {
                400 -> "The service rejected the request."
                401, 403 -> "The API key was rejected. Check it in Settings › AI."
                404 -> "That model doesn't exist on this service. Load the models again and pick one."
                413 -> "Too much data for this service. Share less with the AI (Settings › AI)."
                429 -> "You reached the free limit for now. Wait a bit (or until tomorrow) and try again."
                in 500..599 -> "The service is having problems right now. Try again later."
                else -> "The service answered with error $code."
            }
            return if (detail.isEmpty() || code == 401 || code == 403) base else "$base ($detail)"
        }
    }
}
