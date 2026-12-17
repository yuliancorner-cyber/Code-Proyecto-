package com.jarvis.app.ai

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import java.io.File

/**
 * IA dentro del celular, sin internet ni cuentas: un modelo .litertlm que corre
 * con LiteRT-LM (Google).
 *
 * Cargar el modelo tarda unos segundos y ocupa memoria, asi que se carga una
 * vez y se reutiliza; [close] lo libera. No es seguro usarlo desde varios hilos
 * a la vez: [ask] esta sincronizado.
 */
class LocalAi(
    private val modelFile: File,
    private val cacheDir: File?,
    private val maxTokens: Int = 2048
) : AutoCloseable {

    private var engine: Engine? = null

    val modelPath: String get() = modelFile.absolutePath

    /** Carga el modelo (si no estaba cargado). Tarda: llamar en segundo plano. */
    @Synchronized
    fun load() {
        if (engine != null) return
        if (!modelFile.isFile) throw AiException("The AI model isn't downloaded yet (Settings › AI).")
        try {
            Engine.setNativeMinLogSeverity(LogSeverity.ERROR)
            val config = EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = Backend.CPU(),
                maxNumTokens = maxTokens,
                cacheDir = cacheDir?.absolutePath
            )
            engine = Engine(config).also { it.initialize() }
        } catch (e: Throwable) {
            engine = null
            throw AiException(
                "Couldn't load the AI model. The file may be damaged or the phone may need more free memory.",
                e
            )
        }
    }

    /**
     * Responde [question] con las instrucciones [system]. [history] son los
     * mensajes anteriores de la charla (se incluyen como texto).
     */
    @Synchronized
    fun ask(system: String, question: String, history: List<ChatMessage> = emptyList(), maxOutput: Int = 400): String {
        load()
        val engine = engine ?: throw AiException("The AI model isn't loaded.")
        val prompt = buildString {
            if (history.isNotEmpty()) {
                append("Earlier in this chat:\n")
                for (m in history) {
                    append(if (m.role == "user") "User: " else "JARVIS: ")
                    append(m.content.take(600)).append('\n')
                }
                append("\nNow answer this:\n")
            }
            append(question)
        }
        try {
            val config = ConversationConfig(
                systemInstruction = Contents.of(system),
                samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.6),
                maxOutputToken = maxOutput,
                // Sin "pensar en voz alta": respuestas mas rapidas.
                thinkingConfig = ThinkingConfig(false)
            )
            engine.createConversation(config).use { conversation ->
                val reply = conversation.sendMessage(prompt)
                val text = reply.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                val clean = AiText.clean(text)
                if (clean.isBlank()) throw AiException("The AI model sent an empty answer. Try asking in another way.")
                return clean
            }
        } catch (e: AiException) {
            throw e
        } catch (e: Throwable) {
            throw AiException(
                if (e.message?.contains("token", ignoreCase = true) == true)
                    "Too much text for the phone's AI. Share less data with it (Settings › AI) or ask something shorter."
                else "The phone's AI failed: ${e.message ?: e.javaClass.simpleName}",
                e
            )
        }
    }

    val isLoaded: Boolean @Synchronized get() = engine != null

    @Synchronized
    override fun close() {
        try {
            engine?.close()
        } catch (e: Throwable) {
            // Ya estaba cerrado.
        }
        engine = null
    }
}
