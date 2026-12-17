package com.jarvis.app.ai

/**
 * Limpia lo que responde la IA. Logica pura, probada con tests.
 */
object AiText {

    private val THINK = Regex("<think>.*?(</think>|$)", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val CHANNEL = Regex("<\\|[^|>]*\\|>")

    /** Quita el "razonamiento" (<think>…</think>) y marcas internas del modelo. */
    fun clean(raw: String): String =
        raw.replace(THINK, "")
            .replace(CHANNEL, "")
            .replace("<end_of_turn>", "")
            .replace("<eos>", "")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()

    /**
     * Version para mostrar en pantalla: sin almohadillas de titulo, con vinetas
     * "•" y sin enlaces en formato markdown. Las **negritas** se conservan (la
     * pantalla las dibuja en negrita).
     */
    fun forDisplay(text: String): String =
        clean(text)
            .replace(Regex("(?m)^\\s*#{1,6}\\s*"), "")
            .replace(Regex("(?m)^(\\s*)[-*]\\s+"), "$1• ")
            .replace(Regex("\\[([^\\]]+)]\\(([^)]*)\\)"), "$1 ($2)")

    /**
     * Version para leer en voz alta: sin asteriscos, almohadillas ni enlaces,
     * y cortada en frases (el motor de voz las lee una tras otra).
     */
    fun forSpeech(text: String, maxChars: Int = 900): List<String> {
        val plain = clean(text)
            .replace(Regex("```.*?```", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
            .replace(Regex("https?://\\S+"), "")
            .replace(Regex("(?m)^\\s*#{1,6}\\s*"), "")
            .replace(Regex("(?m)^\\s*[-*•]\\s+"), "")
            .replace(Regex("(?m)^\\s*(\\d+)[.)]\\s+"), "$1, ")
            .replace(Regex("[*_`#|>]"), "")
        val clipped = if (plain.length <= maxChars) plain else {
            val cut = plain.take(maxChars)
            val end = cut.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'))
            if (end > maxChars / 2) cut.take(end + 1) else "$cut…"
        }
        return clipped.split(Regex("(?<=[.!?])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.any(Char::isLetterOrDigit) }
    }
}
