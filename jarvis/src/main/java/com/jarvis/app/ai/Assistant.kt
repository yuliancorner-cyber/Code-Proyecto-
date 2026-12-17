package com.jarvis.app.ai

import android.content.Context
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.SecretStore
import com.jarvis.app.data.Settings
import com.jarvis.app.logic.AiContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime

/** Una respuesta de la IA y quien la dio ("Groq · openai/gpt-oss-20b"). */
data class AiReply(val text: String, val source: String)

/**
 * La IA de JARVIS: decide si pregunta al modelo del celular o al servicio en
 * la nube, le da tus datos (solo los que permites en Ajustes) y devuelve la
 * respuesta.
 */
object Assistant {

    /** El modelo del celular se libera tras este tiempo sin preguntas (memoria). */
    private const val IDLE_RELEASE_MS = 3 * 60_000L

    private val lock = Mutex()
    private var local: LocalAi? = null
    private var releaseJob: Job? = null

    /** Para pruebas: reemplaza la nube por un servidor local. */
    @Volatile
    internal var cloudFactory: (baseUrl: String, key: String) -> CloudAi = { url, key -> CloudAi(url, key) }

    /** null si la IA esta lista; si no, lo que falta configurar (para mostrarlo). */
    fun missingSetup(context: Context, settings: Settings, secrets: SecretStore): String? =
        when (AiEngine.of(settings.aiEngine)) {
            AiEngine.OFF -> "The AI is off. Turn it on in Settings › AI."
            AiEngine.LOCAL -> when {
                settings.aiLocalModel.isBlank() -> "Choose an AI model in Settings › AI."
                !ModelFiles.isReady(context, settings.aiLocalModel) ->
                    "The AI model isn't on this phone yet. Download it in Settings › AI."
                else -> null
            }
            AiEngine.CLOUD -> {
                val provider = CloudProvider.of(settings.aiProvider)
                when {
                    provider == CloudProvider.CUSTOM && settings.aiBaseUrl.isBlank() ->
                        "Add the service address in Settings › AI."
                    provider != CloudProvider.CUSTOM && !secrets.hasKey(provider.name) ->
                        "Add your free ${provider.label} key in Settings › AI."
                    else -> null
                }
            }
        }

    /** "On this phone · Gemma 4 E2B", "Groq · openai/gpt-oss-20b"... */
    fun sourceLabel(settings: Settings): String = when (AiEngine.of(settings.aiEngine)) {
        AiEngine.OFF -> "AI off"
        AiEngine.LOCAL -> "On this phone · ${LocalModels.labelOf(settings.aiLocalModel)}"
        AiEngine.CLOUD -> {
            val provider = CloudProvider.of(settings.aiProvider)
            val name = if (provider == CloudProvider.CUSTOM) "Cloud" else provider.label
            if (settings.aiModel.isBlank()) name else "$name · ${settings.aiModel}"
        }
    }

    fun isOn(settings: Settings): Boolean = AiEngine.of(settings.aiEngine) != AiEngine.OFF

    fun cloudBaseUrl(settings: Settings): String {
        val provider = CloudProvider.of(settings.aiProvider)
        return if (provider == CloudProvider.CUSTOM) settings.aiBaseUrl.trim() else provider.baseUrl
    }

    /**
     * Pregunta a la IA. [history] = la charla hasta ahora (para seguir el hilo).
     * @throws AiException con un mensaje listo para mostrar.
     */
    suspend fun ask(
        question: String,
        history: List<ChatMessage> = emptyList(),
        now: LocalDateTime = LocalDateTime.now()
    ): AiReply = withContext(Dispatchers.IO) {
        val context = AppGraph.appContext
        val settings = AppGraph.settings.value
        missingSetup(context, settings, AppGraph.secrets)?.let { throw AiException(it) }
        val data = AppGraph.repo.snapshot()
        val name = settings.userName

        when (AiEngine.of(settings.aiEngine)) {
            AiEngine.LOCAL -> {
                val dataText = AiContext.build(data, settings.aboutMe, settings.aiScope, now, AiContext.LOCAL_BUDGET)
                val system = AiContext.systemPrompt(dataText, now, name)
                val file = ModelFiles.file(context, settings.aiLocalModel)
                    ?: throw AiException("Choose an AI model in Settings › AI.")
                val text = lock.withLock {
                    releaseJob?.cancel()
                    try {
                        engineFor(file, ModelFiles.dir(context)).ask(system, question, history.takeLast(4))
                    } finally {
                        scheduleRelease()
                    }
                }
                AiReply(text, sourceLabel(settings))
            }

            AiEngine.CLOUD -> {
                val provider = CloudProvider.of(settings.aiProvider)
                val dataText = AiContext.build(data, settings.aboutMe, settings.aiScope, now, AiContext.CLOUD_BUDGET)
                val system = AiContext.systemPrompt(dataText, now, name)
                val client = cloudFactory(cloudBaseUrl(settings), AppGraph.secrets.apiKey(provider.name))
                var model = settings.aiModel
                if (model.isBlank()) {
                    model = ModelChooser.recommended(client.models(), provider)
                        ?: throw AiException("This service didn't list any chat model. Pick one by hand in Settings › AI.")
                    AppGraph.settings.update { it.copy(aiModel = model) }
                }
                val messages = buildList {
                    add(ChatMessage("system", system))
                    addAll(history.takeLast(8))
                    add(ChatMessage("user", question))
                }
                val text = client.chat(model, messages, reasoningEffort = ModelChooser.reasoningEffort(model, provider))
                AiReply(text, sourceLabel(AppGraph.settings.value))
            }

            AiEngine.OFF -> throw AiException("The AI is off. Turn it on in Settings › AI.")
        }
    }

    private fun engineFor(file: File, cacheDir: File): LocalAi {
        val current = local
        if (current != null && current.modelPath == file.absolutePath) return current
        current?.close()
        return LocalAi(file, cacheDir, maxTokens = 4096).also { local = it }
    }

    private fun scheduleRelease() {
        releaseJob?.cancel()
        releaseJob = AppGraph.scope.launch {
            delay(IDLE_RELEASE_MS)
            // Si llega otra pregunta mientras espera el turno, esta tarea se cancela.
            lock.withLock {
                local?.close()
                local = null
            }
        }
    }

    /** Libera la memoria del modelo del celular (al cambiar de modelo o apagar la IA). */
    fun release() {
        AppGraph.scope.launch {
            lock.withLock {
                local?.close()
                local = null
            }
        }
    }
}
