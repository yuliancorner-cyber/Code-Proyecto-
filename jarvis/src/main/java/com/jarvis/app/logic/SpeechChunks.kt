package com.jarvis.app.logic

/**
 * Junta las frases en pocos bloques grandes para el texto a voz.
 *
 * Cada vez que se le pasa un texto aparte, el motor de voz de Android cierra
 * el audio, deja un silencio y vuelve a empezar: eso es la pausa que se oia
 * entre frase y frase. Dicho todo junto, el motor solo hace las pausas
 * naturales de los puntos y las comas.
 *
 * Logica pura, probada con tests.
 */
object SpeechChunks {

    /**
     * Unos 70 segundos de voz por bloque: de sobra para una respuesta y para
     * el resumen de la manana (el limite del motor es 4000 letras).
     */
    const val MAX_CHARS = 1_000

    private val END = setOf('.', '!', '?', '…', ':', ';', '。')

    fun join(sentences: List<String>, maxChars: Int = MAX_CHARS): List<String> {
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (raw in sentences) {
            val sentence = finish(raw.trim())
            if (sentence.isEmpty()) continue
            for (piece in split(sentence, maxChars)) {
                if (current.isNotEmpty() && current.length + 1 + piece.length > maxChars) {
                    chunks += current.toString()
                    current.clear()
                }
                if (current.isNotEmpty()) current.append(' ')
                current.append(piece)
            }
        }
        if (current.isNotEmpty()) chunks += current.toString()
        return chunks
    }

    /** Un tope de espera para un bloque: lo que tarda en decirse, con margen. */
    fun timeoutMs(chunk: String): Long = 15_000L + chunk.length * 120L

    /** Sin punto final, dos frases seguidas se leerian como una sola. */
    private fun finish(sentence: String): String {
        if (sentence.isEmpty()) return sentence
        val last = sentence.trimEnd('"', '”', '’', '\'', ')', '»').lastOrNull() ?: return sentence
        return if (last in END) sentence else "$sentence."
    }

    /** Una frase larguisima se corta por los espacios. */
    private fun split(sentence: String, maxChars: Int): List<String> {
        if (sentence.length <= maxChars) return listOf(sentence)
        val parts = mutableListOf<String>()
        var rest = sentence
        while (rest.length > maxChars) {
            val cut = rest.lastIndexOf(' ', maxChars).takeIf { it > maxChars / 2 } ?: maxChars
            parts += rest.substring(0, cut).trim()
            rest = rest.substring(cut).trim()
        }
        if (rest.isNotEmpty()) parts += rest
        return parts
    }
}
