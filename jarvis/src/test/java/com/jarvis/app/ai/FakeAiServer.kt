package com.jarvis.app.ai

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/**
 * Un servidor HTTP minimo en este PC que hace de "IA en la nube" en las
 * pruebas (sin internet ni claves reales). Guarda lo que recibe y responde
 * lo que se le indique.
 */
class FakeAiServer : AutoCloseable {

    data class Request(val method: String, val path: String, val headers: Map<String, String>, val body: String)

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port: Int get() = socket.localPort
    val baseUrl: String get() = "http://127.0.0.1:$port/v1"

    val requests: MutableList<Request> = java.util.Collections.synchronizedList(mutableListOf())

    /** Respuesta segun la peticion: (codigo HTTP, cuerpo). */
    @Volatile
    var handler: (Request) -> Pair<Int, String> = { 200 to "{}" }

    init {
        thread(isDaemon = true, name = "fake-ai") {
            while (!socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (e: Exception) {
                    break
                }
                thread(isDaemon = true) { serve(client) }
            }
        }
    }

    private fun serve(client: Socket) = client.use { s ->
        val input = BufferedInputStream(s.getInputStream())
        fun line(): String {
            val out = ByteArrayOutputStream()
            while (true) {
                val b = input.read()
                if (b < 0 || b == '\n'.code) break
                if (b != '\r'.code) out.write(b)
            }
            return out.toString(Charsets.UTF_8.name())
        }
        val first = line().split(" ")
        if (first.size < 2) return@use
        val headers = mutableMapOf<String, String>()
        while (true) {
            val h = line()
            if (h.isEmpty()) break
            val i = h.indexOf(':')
            if (i > 0) headers[h.substring(0, i).trim().lowercase()] = h.substring(i + 1).trim()
        }
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        val body = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = input.read(body, read, length - read)
            if (n < 0) break
            read += n
        }
        val request = Request(first[0], first[1], headers, body.decodeToString())
        requests += request
        val (code, text) = handler(request)
        val bytes = text.toByteArray()
        val out = s.getOutputStream()
        out.write(
            ("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n\r\n").toByteArray()
        )
        out.write(bytes)
        out.flush()
    }

    override fun close() = socket.close()

    companion object {
        /** Cuerpo de una respuesta de chat como las de OpenAI/Groq/Gemini. */
        fun chatReply(content: String, finish: String = "stop"): String =
            org.json.JSONObject().put(
                "choices",
                org.json.JSONArray().put(
                    org.json.JSONObject()
                        .put("message", org.json.JSONObject().put("role", "assistant").put("content", content))
                        .put("finish_reason", finish)
                )
            ).toString()
    }
}
