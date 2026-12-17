package com.jarvis.app.ai

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * El cliente de la nube contra un servidor falso en este PC (sin internet ni
 * claves reales): lo que envia, lo que entiende y como explica los errores.
 */
class CloudAiTest {

    private val server = FakeAiServer()

    @After
    fun stop() = server.close()

    private fun expectError(block: () -> Any?): String {
        val result = try {
            block()
        } catch (e: AiException) {
            return e.message!!
        }
        fail("Expected an AiException, got: $result")
        return ""
    }

    @Test
    fun `chat sends the conversation and returns the clean answer`() {
        server.handler = { 200 to FakeAiServer.chatReply("<think>hmm</think>Call the bank at 3.") }
        val answer = CloudAi(server.baseUrl, "sk-test").chat(
            "openai/gpt-oss-20b",
            listOf(ChatMessage("system", "Rules"), ChatMessage("user", "¿Qué hago?")),
            maxTokens = 50
        )
        assertEquals("Call the bank at 3.", answer)
        val request = server.requests.single()
        assertEquals("POST", request.method)
        assertEquals("/v1/chat/completions", request.path)
        assertEquals("Bearer sk-test", request.headers["authorization"])
        val json = JSONObject(request.body)
        assertEquals("openai/gpt-oss-20b", json.getString("model"))
        assertEquals(50, json.getInt("max_tokens"))
        assertEquals("¿Qué hago?", json.getJSONArray("messages").getJSONObject(1).getString("content"))
    }

    @Test
    fun `models are read from the list`() {
        server.handler = { 200 to """{"object":"list","data":[{"id":"models/gemini-2.5-flash"},{"id":"llama3.2"}]}""" }
        assertEquals(listOf("models/gemini-2.5-flash", "llama3.2"), CloudAi(server.baseUrl + "/", "").models())
        val request = server.requests.single()
        assertEquals("GET", request.method)
        assertEquals("/v1/models", request.path)
        assertNull(request.headers["authorization"]) // sin clave, sin cabecera
    }

    @Test
    fun `errors are explained in plain words`() {
        fun errorFor(code: Int, body: String): String {
            server.handler = { code to body }
            return expectError { CloudAi(server.baseUrl, "bad").chat("m", listOf(ChatMessage("user", "hi"))) }
        }
        assertEquals(
            "The API key was rejected. Check it in Settings › AI.",
            errorFor(401, """{"error":{"message":"Invalid API Key sk-..."}}""")
        )
        assertTrue(errorFor(429, """{"error":{"message":"Rate limit reached"}}""").startsWith("You reached the free limit"))
        assertTrue(errorFor(404, """{"error":"model not found"}""").endsWith("(model not found)"))
        assertTrue(errorFor(503, "oops").startsWith("The service is having problems"))
    }

    @Test
    fun `empty answers, bad addresses and no connection`() {
        server.handler = { 200 to FakeAiServer.chatReply("", finish = "length") }
        assertTrue(expectError { CloudAi(server.baseUrl, "k").chat("m", listOf(ChatMessage("user", "hi"))) }.startsWith("The answer was too long"))
        assertTrue(expectError { CloudAi("", "k").models() }.startsWith("The service address is missing"))
        assertTrue(expectError { CloudAi(server.baseUrl, "k").chat("", listOf()) }.startsWith("Choose a model"))
        // Sin servidor: un puerto ocupado por un socket que no escucha. (Cerrar el
        // servidor y reusar su puerto fallaba a veces: el sistema puede darle ese
        // mismo puerto a otra conexion.)
        java.net.Socket().use { holder ->
            holder.bind(java.net.InetSocketAddress("127.0.0.1", 0))
            val url = "http://127.0.0.1:${holder.localPort}/v1"
            val message = expectError { CloudAi(url, "k", connectTimeoutMs = 5_000).models() }
            // Windows tarda en rechazar y a veces lo reporta como tiempo agotado.
            assertTrue(
                message,
                message.startsWith("Couldn't reach the service") || message.startsWith("The service took too long")
            )
        }
    }
}
