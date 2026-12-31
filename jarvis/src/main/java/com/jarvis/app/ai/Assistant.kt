package com.jarvis.app.ai

import android.content.Context
import com.jarvis.app.calendar.PhoneCalendar
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.SecretStore
import com.jarvis.app.data.Settings
import com.jarvis.app.logic.AiContext
import com.jarvis.app.logic.CalendarLogic
import com.jarvis.app.logic.InboxLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDateTime

/**
 * Una respuesta de la IA y quien la dio ("Groq · openai/gpt-oss-20b"), con lo
 * que pidio crear o marcar ([actions], todavia sin hacer).
 */
data class AiReply(val text: String, val source: String, val actions: List<AiAction> = emptyList())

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
     * [spoken] = la respuesta se dira en voz alta (ordenes de voz): mas corta.
     * Si la IA decidio crear o marcar algo, viene en [AiReply.actions] (sin
     * ejecutar: lo hace quien llama, con opcion de deshacer).
     * @throws AiException con un mensaje listo para mostrar.
     */
    suspend fun ask(
        question: String,
        history: List<ChatMessage> = emptyList(),
        now: LocalDateTime = LocalDateTime.now(),
        spoken: Boolean = false
    ): AiReply = withContext(Dispatchers.IO) {
        val context = AppGraph.appContext
        val settings = AppGraph.settings.value
        missingSetup(context, settings, AppGraph.secrets)?.let { throw AiException(it) }
        val data = AppGraph.repo.snapshot()
        val name = settings.userName
        val extra = connectors(context, settings, question, now)

        val engine = AiEngine.of(settings.aiEngine)
        val dataText = AiContext.build(
            data, settings.aboutMe, settings.aiScope, now,
            if (engine == AiEngine.LOCAL) AiContext.LOCAL_BUDGET else AiContext.CLOUD_BUDGET,
            calendar = extra.calendar, messages = extra.messages, messagesFirst = extra.aboutMessages
        )
        val system = AiContext.systemPrompt(dataText, now, name, spoken, canAddEvents = extra.canAddEvents)
        val (raw, source) = complete(context, settings, system, question, history)
        val parsed = AiActions.parse(raw)
        AiReply(parsed.text, source, parsed.actions)
    }

    /**
     * Texto con instrucciones propias, SIN tus datos ni acciones: p. ej.
     * redactar una respuesta a un chat (ver ReplyDrafts). Devuelve el texto y
     * quien respondio.
     * @throws AiException con un mensaje listo para mostrar.
     */
    suspend fun write(system: String, prompt: String): AiReply = withContext(Dispatchers.IO) {
        val context = AppGraph.appContext
        val settings = AppGraph.settings.value
        missingSetup(context, settings, AppGraph.secrets)?.let { throw AiException(it) }
        val (text, source) = complete(context, settings, system, prompt, emptyList())
        AiReply(text, source)
    }

    /** Pregunta al motor elegido (el del celular o la nube). */
    private suspend fun complete(
        context: Context,
        settings: Settings,
        system: String,
        question: String,
        history: List<ChatMessage>
    ): Pair<String, String> = when (AiEngine.of(settings.aiEngine)) {
        AiEngine.LOCAL -> {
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
            text to sourceLabel(settings)
        }

        AiEngine.CLOUD -> {
            val messages = buildList {
                add(ChatMessage("system", system))
                addAll(history.takeLast(8))
                add(ChatMessage("user", question))
            }
            askCloud(settings, messages)
        }

        AiEngine.OFF -> throw AiException("The AI is off. Turn it on in Settings › AI.")
    }

    /** Lo que aportan los conectores a la pregunta (calendario y mensajes). */
    internal class Connectors(
        val calendar: String?,
        val messages: String?,
        val aboutMessages: Boolean,
        val canAddEvents: Boolean
    )

    /**
     * El calendario entra si esta conectado (y permitido para la IA); los
     * mensajes de otras apps solo si activaste "Let the AI read these messages".
     */
    private suspend fun connectors(context: Context, settings: Settings, question: String, now: LocalDateTime): Connectors {
        val today = now.toLocalDate()
        val calendarOn = PhoneCalendar.isOn(context, settings)
        val calendar = if (calendarOn && settings.aiShareCalendar) {
            CalendarLogic.aiSection(PhoneCalendar.events(context, settings, today, 7), today)
        } else null
        val about = InboxLogic.isAboutMessages(question)
        val messages = if (settings.inboxEnabled && settings.aiShareInbox) {
            try {
                InboxLogic.aiSection(AppGraph.inbox.recent(400), now, max = if (about) 40 else 12)
            } catch (e: Exception) {
                null
            }
        } else null
        return Connectors(calendar, messages, about, calendarOn && PhoneCalendar.canWrite(context))
    }

    /** Intentos como maximo (entre modelos y servicios) y tiempo total. */
    private const val MAX_ATTEMPTS = 4
    private const val MAX_TOTAL_MS = 45_000L

    /**
     * Pregunta al servicio elegido. Si falla (saturado, limite gratis, modelo
     * retirado...), prueba otros modelos del mismo servicio y luego tus otras
     * claves (si "aiFallback" esta activado). Devuelve (respuesta, quien respondio).
     */
    private fun askCloud(settings: Settings, messages: List<ChatMessage>): Pair<String, String> {
        val primary = CloudProvider.of(settings.aiProvider)
        val services = ModelChooser.serviceOrder(primary, settings.aiFallback) { AppGraph.secrets.hasKey(it.name) }
        val started = System.currentTimeMillis()
        val tried = mutableSetOf<String>()
        var attempts = 0
        var firstError: AiException? = null
        var primaryModel = settings.aiModel

        for (provider in services) {
            val baseUrl = if (provider == primary) cloudBaseUrl(settings) else provider.baseUrl
            val client = cloudFactory(baseUrl, AppGraph.secrets.apiKey(provider.name))
            var idsCache: List<String>? = null
            fun ids(): List<String> = idsCache ?: (
                try {
                    cachedModels(provider, baseUrl, client)
                } catch (e: AiException) {
                    if (firstError == null) firstError = e
                    emptyList()
                }
                ).also { idsCache = it }

            var first = if (provider == primary) settings.aiModel else ""
            if (first.isBlank()) {
                first = ModelChooser.recommended(ids(), provider) ?: continue
                if (provider == primary) {
                    AppGraph.settings.update { it.copy(aiModel = first) }
                    primaryModel = first
                }
            }
            val queue = ArrayDeque(listOf(first))
            var addedAlternatives = false
            while (queue.isNotEmpty()) {
                if (attempts >= MAX_ATTEMPTS || System.currentTimeMillis() - started > MAX_TOTAL_MS) {
                    throw firstError ?: AiException("The AI didn't answer. Try again.")
                }
                val model = queue.removeFirst()
                if (!tried.add("${provider.name}|$model")) continue
                attempts++
                try {
                    val text = client.chat(model, messages, reasoningEffort = ModelChooser.reasoningEffort(model, provider))
                    val name = if (provider == CloudProvider.CUSTOM) "Cloud" else provider.label
                    val backup = provider != primary || model != primaryModel
                    return text to (if (backup) "$name · $model (backup)" else "$name · $model")
                } catch (e: AiException) {
                    if (firstError == null) firstError = e
                    if (!settings.aiFallback) throw e
                    when (ModelChooser.nextAfter(e)) {
                        ModelChooser.Next.STOP -> throw firstError!!
                        ModelChooser.Next.OTHER_SERVICE -> queue.clear()
                        ModelChooser.Next.OTHER_MODEL -> if (!addedAlternatives) {
                            addedAlternatives = true
                            val exclude = tried.filter { it.startsWith("${provider.name}|") }
                                .map { it.substringAfter('|') }.toSet()
                            queue.addAll(ModelChooser.alternatives(ids(), provider, exclude))
                        }
                    }
                }
            }
        }
        throw firstError ?: AiException("The AI didn't answer. Try again.")
    }

    /** Las listas de modelos cambian poco: se guardan unas horas. */
    private val modelCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<String>>>()
    private const val MODEL_CACHE_MS = 6 * 60 * 60_000L

    private fun cachedModels(provider: CloudProvider, baseUrl: String, client: CloudAi): List<String> {
        val key = "${provider.name}|$baseUrl"
        modelCache[key]?.let { (at, ids) -> if (System.currentTimeMillis() - at < MODEL_CACHE_MS) return ids }
        val ids = client.models()
        modelCache[key] = System.currentTimeMillis() to ids
        return ids
    }

    /** Para pruebas. */
    internal fun clearCache() = modelCache.clear()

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
