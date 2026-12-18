package com.jarvis.app.ai

/** Donde piensa JARVIS (Settings › AI). */
enum class AiEngine(val label: String) {
    OFF("Off"),
    LOCAL("On this phone"),
    CLOUD("Cloud (free key)");

    companion object {
        fun of(name: String): AiEngine = entries.firstOrNull { it.name == name } ?: OFF
    }
}

/**
 * Servicios en la nube con capa gratuita. Todos hablan el mismo "idioma"
 * (la API de chat de OpenAI), asi que un solo cliente sirve para todos.
 */
enum class CloudProvider(
    val label: String,
    val baseUrl: String,
    /** Donde se crea la clave gratis. */
    val keyUrl: String,
    /** Lo que hay que saber antes de usarlo (se muestra en Ajustes). */
    val note: String
) {
    GROQ(
        "Groq",
        "https://api.groq.com/openai/v1",
        "https://console.groq.com/keys",
        "Very fast. Free plan with daily limits. Read its privacy policy before sending private data."
    ),
    GEMINI(
        "Google Gemini",
        "https://generativelanguage.googleapis.com/v1beta/openai",
        "https://aistudio.google.com/apikey",
        "Free plan: Google may use what you send to improve its products, and people may read it. Don't use it for private data."
    ),
    OPENROUTER(
        "OpenRouter",
        "https://openrouter.ai/api/v1",
        "https://openrouter.ai/keys",
        "Many free models (names ending in \":free\"), about 50 questions a day. Each model's company has its own privacy rules."
    ),
    CUSTOM(
        "Other (OpenAI-compatible)",
        "",
        "",
        "Any service with an OpenAI-compatible chat API, e.g. a computer at home running Ollama or LM Studio."
    );

    companion object {
        fun of(name: String): CloudProvider = entries.firstOrNull { it.name == name } ?: GROQ
    }
}

/** Un modelo de IA que se descarga y corre dentro del celular. */
data class LocalModel(
    val id: String,
    val label: String,
    val fileName: String,
    val url: String,
    val sizeBytes: Long,
    /** Una linea para elegir: velocidad, calidad y memoria. */
    val description: String
) {
    val sizeLabel: String
        get() = if (sizeBytes >= 1_000_000_000L) "%.1f GB".format(java.util.Locale.US, sizeBytes / 1e9)
        else "${sizeBytes / 1_000_000} MB"
}

/**
 * Modelos gratis (licencia Apache 2.0, sin registro) en formato .litertlm,
 * publicados por Google en Hugging Face (litert-community).
 */
object LocalModels {
    private const val HF = "https://huggingface.co/litert-community"

    val GEMMA4 = LocalModel(
        id = "gemma-4-e2b",
        label = "Gemma 4 E2B",
        fileName = "gemma-4-E2B-it.litertlm",
        url = "$HF/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        sizeBytes = 2_481_831_936L,
        description = "Recommended. The best answers in Spanish and English. Needs about 3 GB of free memory."
    )

    val QWEN25 = LocalModel(
        id = "qwen2.5-1.5b",
        label = "Qwen2.5 1.5B",
        fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        url = "$HF/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        sizeBytes = 1_597_922_856L,
        description = "Lighter. Good for simple questions, but sometimes makes things up."
    )

    val QWEN3_SMALL = LocalModel(
        id = "qwen3-0.6b",
        label = "Qwen3 0.6B",
        fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        url = "$HF/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
        sizeBytes = 343_490_560L,
        description = "Tiny and fast, but its answers are often wrong. Only for trying it out."
    )

    val ALL = listOf(GEMMA4, QWEN25, QWEN3_SMALL)

    fun byId(id: String): LocalModel? = ALL.firstOrNull { it.id == id }

    /** Modelo propio importado desde un archivo: "file:nombre.litertlm". */
    const val FILE_PREFIX = "file:"

    /** Nombre del archivo del modelo elegido ("" si no hay ninguno). */
    fun fileNameOf(choice: String): String = when {
        choice.startsWith(FILE_PREFIX) -> choice.removePrefix(FILE_PREFIX)
        else -> byId(choice)?.fileName.orEmpty()
    }

    fun labelOf(choice: String): String = when {
        choice.startsWith(FILE_PREFIX) -> choice.removePrefix(FILE_PREFIX).removeSuffix(".litertlm")
        else -> byId(choice)?.label ?: "No model"
    }

    /** Nombre seguro para guardar un archivo importado. */
    fun safeFileName(name: String): String {
        val base = name.substringAfterLast('/').substringAfterLast(':')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_', '.')
            .ifEmpty { "model" }
        return if (base.endsWith(".litertlm", ignoreCase = true)) base else "$base.litertlm"
    }
}

/**
 * Elige un modelo de la lista que devuelve el servicio (GET /models), para no
 * escribir a mano nombres que cambian cada pocos meses. Logica pura, probada.
 */
object ModelChooser {

    /** Modelos que no sirven para conversar (audio, imagenes, filtros...). */
    private val NOT_CHAT = listOf(
        "whisper", "tts", "embed", "guard", "moderation", "image", "imagen", "veo", "audio", "live",
        "aqa", "vision-preview", "playai", "orpheus", "transcribe", "speech", "rerank", "native-audio",
        "computer-use", "robotics", "learnlm"
    )

    /** Quita "models/" (Gemini lo antepone) y espacios. */
    fun normalize(id: String): String = id.trim().removePrefix("models/")

    /** Solo los modelos de chat, ordenados como en la lista de Ajustes. */
    fun chatModels(ids: List<String>, provider: CloudProvider): List<String> {
        val clean = ids.map(::normalize).filter { it.isNotEmpty() }.distinct()
        val chat = clean.filter { id -> NOT_CHAT.none { id.lowercase().contains(it) } }
        val usable = if (provider == CloudProvider.OPENROUTER) chat.filter { it.endsWith(":free") || it == FREE_ROUTER } else chat
        return usable.sortedWith(compareByDescending<String> { score(it, provider) }.thenBy { it })
    }

    /** En OpenRouter: elige al azar entre los modelos gratis que esten libres. */
    const val FREE_ROUTER = "openrouter/free"

    /**
     * Otros modelos del mismo servicio para probar si uno falla (saturado,
     * limite gratis de ese modelo...). En OpenRouter, al final, el "router"
     * gratis, que busca solo uno que este libre.
     */
    fun alternatives(ids: List<String>, provider: CloudProvider, exclude: Set<String>, count: Int = 2): List<String> {
        val list = chatModels(ids, provider).filter { it !in exclude }
        val picked = list.filter { it != FREE_ROUTER }.take(count).toMutableList()
        if (provider == CloudProvider.OPENROUTER && FREE_ROUTER in list) picked += FREE_ROUTER
        return picked
    }

    /** El modelo recomendado para JARVIS, o null si la lista esta vacia. */
    fun recommended(ids: List<String>, provider: CloudProvider): String? =
        chatModels(ids, provider).firstOrNull()

    /** Mas alto = mejor para JARVIS (bueno, rapido y con buen espanol). */
    fun score(id: String, provider: CloudProvider): Int {
        val m = id.lowercase()
        var s = 0
        when (provider) {
            CloudProvider.GROQ -> {
                if ("gpt-oss-120b" in m) s += 60
                if ("gpt-oss-20b" in m) s += 50
                if ("llama-3.3-70b" in m) s += 45
                if ("llama-4" in m) s += 40
                if ("qwen" in m) s += 35
                if ("kimi" in m) s += 30
                if ("compound" in m) s -= 30
            }
            CloudProvider.GEMINI -> {
                if ("flash" in m) s += 50
                if ("pro" in m) s += 20
                if ("lite" in m) s -= 15
                if ("gemma" in m) s -= 10
                if ("thinking" in m) s -= 10
                if ("latest" in m) s += 5
                s += version(m)
            }
            CloudProvider.OPENROUTER -> {
                if (m == FREE_ROUTER) s -= 20
                if ("llama" in m) s += 30
                if ("gemma" in m) s += 25
                if ("qwen" in m) s += 25
                if ("deepseek" in m) s += 20
                if ("mistral" in m) s += 15
                if ("gpt-oss" in m) s += 30
            }
            CloudProvider.CUSTOM -> Unit
        }
        if ("preview" in m || "exp" in m) s -= 8
        if ("instant" in m || "mini" in m || "nano" in m) s -= 3
        return s
    }

    /** Que probar despues de un fallo. */
    enum class Next { OTHER_MODEL, OTHER_SERVICE, STOP }

    fun nextAfter(e: AiException): Next = when (e) {
        // Clave mala, demasiados datos o peticion rechazada: otro modelo del
        // mismo servicio no lo arregla.
        is AiHttpException -> if (e.code in setOf(400, 401, 403, 413)) Next.OTHER_SERVICE else Next.OTHER_MODEL
        else -> when (e.failure) {
            AiFailure.NO_INTERNET -> Next.STOP
            AiFailure.NETWORK, AiFailure.SETUP -> Next.OTHER_SERVICE
            AiFailure.ANSWER, AiFailure.HTTP -> Next.OTHER_MODEL
        }
    }

    /**
     * En que orden probar los servicios: el elegido y, si [fallback] esta
     * activado, los demas que tengan clave guardada. Gemini va al final porque
     * en su plan gratis Google puede leer lo que se envia.
     */
    fun serviceOrder(primary: CloudProvider, fallback: Boolean, hasKey: (CloudProvider) -> Boolean): List<CloudProvider> {
        if (!fallback) return listOf(primary)
        val others = listOf(CloudProvider.GROQ, CloudProvider.OPENROUTER, CloudProvider.GEMINI)
            .filter { it != primary && hasKey(it) }
        return listOf(primary) + others
    }

    /**
     * Cuanto pedir que "piense" el modelo antes de responder (parametro
     * reasoning_effort), o null para no enviarlo. Poco = respuestas mas rapidas
     * y sin quedarse sin espacio. Si el modelo no lo acepta, CloudAi repite sin el.
     */
    fun reasoningEffort(model: String, provider: CloudProvider): String? {
        val m = model.lowercase()
        return when (provider) {
            CloudProvider.GROQ -> when {
                "gpt-oss" in m -> "low"
                "qwen3" in m -> "none"
                else -> null
            }
            CloudProvider.GEMINI -> if ("gemini" in m) "low" else null
            CloudProvider.OPENROUTER, CloudProvider.CUSTOM -> if ("gpt-oss" in m) "low" else null
        }
    }

    /** "gemini-2.5-flash" -> 25 (version * 10) para preferir el mas nuevo. */
    private fun version(id: String): Int {
        val match = Regex("(\\d+)(?:\\.(\\d+))?").find(id) ?: return 0
        val major = match.groupValues[1].toIntOrNull() ?: 0
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        return (major * 10 + minor).coerceAtMost(90)
    }
}
