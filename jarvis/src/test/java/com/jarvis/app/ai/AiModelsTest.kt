package com.jarvis.app.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Eleccion de modelos, catalogo del celular y limpieza de respuestas. */
class AiModelsTest {

    @Test
    fun `Groq list keeps chat models and prefers gpt-oss`() {
        val ids = listOf(
            "whisper-large-v3", "llama-3.1-8b-instant", "openai/gpt-oss-20b", "meta-llama/llama-guard-4-12b",
            "openai/gpt-oss-120b", "playai-tts", "llama-3.3-70b-versatile", "groq/compound"
        )
        val chat = ModelChooser.chatModels(ids, CloudProvider.GROQ)
        assertEquals("openai/gpt-oss-120b", chat.first())
        assertFalse(chat.any { "whisper" in it || "tts" in it || "guard" in it })
        assertEquals("groq/compound", chat.last())
    }

    @Test
    fun `Gemini list drops the models prefix and prefers the newest flash`() {
        val ids = listOf(
            "models/gemini-2.0-flash", "models/gemini-2.5-flash", "models/gemini-2.5-pro",
            "models/gemini-2.5-flash-lite", "models/text-embedding-004", "models/gemini-2.5-flash-preview-tts",
            "models/imagen-4.0-generate-001", "models/gemma-3-27b-it"
        )
        val chat = ModelChooser.chatModels(ids, CloudProvider.GEMINI)
        assertEquals("gemini-2.5-flash", chat.first())
        assertTrue(chat.none { it.startsWith("models/") })
        assertFalse(chat.any { "embedding" in it || "tts" in it || "imagen" in it })
    }

    @Test
    fun `OpenRouter only offers free models`() {
        val ids = listOf("openai/gpt-5", "meta-llama/llama-3.3-70b-instruct:free", "mistralai/mistral-7b-instruct:free")
        assertEquals(
            listOf("meta-llama/llama-3.3-70b-instruct:free", "mistralai/mistral-7b-instruct:free"),
            ModelChooser.chatModels(ids, CloudProvider.OPENROUTER)
        )
        assertNull(ModelChooser.recommended(listOf("openai/gpt-5"), CloudProvider.OPENROUTER))
        assertEquals("llama3.2", ModelChooser.recommended(listOf("llama3.2"), CloudProvider.CUSTOM))
    }

    @Test
    fun `local model catalog`() {
        assertEquals("gemma-4-e2b", LocalModels.ALL.first().id)
        assertTrue(LocalModels.ALL.all { it.url.startsWith("https://huggingface.co/litert-community/") && it.url.endsWith(it.fileName) })
        assertEquals("2.5 GB", LocalModels.GEMMA4.sizeLabel)
        assertEquals("343 MB", LocalModels.QWEN3_SMALL.sizeLabel)
        assertEquals("gemma-4-E2B-it.litertlm", LocalModels.fileNameOf("gemma-4-e2b"))
        assertEquals("my.litertlm", LocalModels.fileNameOf("file:my.litertlm"))
        assertEquals("", LocalModels.fileNameOf(""))
        assertEquals("my", LocalModels.labelOf("file:my.litertlm"))
        assertEquals("Gemma 4 E2B", LocalModels.labelOf("gemma-4-e2b"))
        assertEquals("No model", LocalModels.labelOf(""))
        assertEquals("My_model_v2.litertlm", LocalModels.safeFileName("My model v2.litertlm"))
        assertEquals("evil.litertlm", LocalModels.safeFileName("../../evil"))
        assertEquals("model.litertlm", LocalModels.safeFileName("..."))
    }

    @Test
    fun `answers lose the thinking and markup`() {
        assertEquals("Hello", AiText.clean("<think>\nhmm\n</think>\n\nHello"))
        assertEquals("", AiText.clean("<think>never closed"))
        assertEquals("Hi there", AiText.clean("Hi there<end_of_turn>"))
        assertEquals(
            listOf("Plan:", "Call the bank at 3.", "2, Read.", "Good luck!", "Docs"),
            AiText.forSpeech("## **Plan:**\n- Call the bank at 3.\n2) Read.\n\nGood luck! [Docs](https://x.y) https://z.w")
        )
        assertEquals(
            "Plan\n• **Call** the bank\n  • Read (https://x.y)",
            AiText.forDisplay("## Plan\n- **Call** the bank\n  * [Read](https://x.y)")
        )
        val long = AiText.forSpeech("One sentence here. ".repeat(100), maxChars = 100)
        assertTrue(long.joinToString(" ").length <= 100)
    }

    @Test
    fun `thinking models are asked to think little`() {
        assertEquals("low", ModelChooser.reasoningEffort("openai/gpt-oss-120b", CloudProvider.GROQ))
        assertEquals("none", ModelChooser.reasoningEffort("qwen/qwen3-32b", CloudProvider.GROQ))
        assertEquals(null, ModelChooser.reasoningEffort("llama-3.3-70b-versatile", CloudProvider.GROQ))
        assertEquals("low", ModelChooser.reasoningEffort("gemini-2.5-flash", CloudProvider.GEMINI))
        assertEquals("low", ModelChooser.reasoningEffort("openai/gpt-oss-20b:free", CloudProvider.OPENROUTER))
        assertEquals(null, ModelChooser.reasoningEffort("meta-llama/llama-3.3-70b-instruct:free", CloudProvider.OPENROUTER))
    }

    @Test
    fun `what to try when the AI fails`() {
        fun http(code: Int) = ModelChooser.nextAfter(AiHttpException(code, "x"))
        assertEquals(ModelChooser.Next.OTHER_MODEL, http(429)) // saturado o sin preguntas gratis
        assertEquals(ModelChooser.Next.OTHER_MODEL, http(503))
        assertEquals(ModelChooser.Next.OTHER_MODEL, http(404)) // modelo retirado
        assertEquals(ModelChooser.Next.OTHER_SERVICE, http(401)) // clave mala
        assertEquals(ModelChooser.Next.OTHER_SERVICE, http(413))
        assertEquals(ModelChooser.Next.STOP, ModelChooser.nextAfter(AiException("x", failure = AiFailure.NO_INTERNET)))
        assertEquals(ModelChooser.Next.OTHER_SERVICE, ModelChooser.nextAfter(AiException("x", failure = AiFailure.NETWORK)))
        assertEquals(ModelChooser.Next.OTHER_MODEL, ModelChooser.nextAfter(AiException("x", failure = AiFailure.ANSWER)))

        val keys = setOf(CloudProvider.GEMINI, CloudProvider.GROQ)
        assertEquals(
            listOf(CloudProvider.OPENROUTER, CloudProvider.GROQ, CloudProvider.GEMINI),
            ModelChooser.serviceOrder(CloudProvider.OPENROUTER, true) { it in keys }
        )
        assertEquals(listOf(CloudProvider.GEMINI, CloudProvider.GROQ), ModelChooser.serviceOrder(CloudProvider.GEMINI, true) { it in keys })
        assertEquals(listOf(CloudProvider.GROQ), ModelChooser.serviceOrder(CloudProvider.GROQ, false) { true })
    }

    @Test
    fun `other models to try, and the free router on OpenRouter`() {
        val ids = listOf(
            "google/gemma-4-26b-a4b-it:free", "meta-llama/llama-3.3-70b-instruct:free", "qwen/qwen3-32b:free",
            "openrouter/free", "anthropic/claude-sonnet-5.5"
        )
        assertEquals(
            listOf("meta-llama/llama-3.3-70b-instruct:free", "google/gemma-4-26b-a4b-it:free", "openrouter/free"),
            ModelChooser.alternatives(ids, CloudProvider.OPENROUTER, exclude = setOf("qwen/qwen3-32b:free"))
        )
        assertEquals(
            listOf("llama-3.3-70b-versatile"),
            ModelChooser.alternatives(listOf("openai/gpt-oss-120b", "llama-3.3-70b-versatile", "whisper-large-v3"), CloudProvider.GROQ, setOf("openai/gpt-oss-120b"))
        )
    }
}
