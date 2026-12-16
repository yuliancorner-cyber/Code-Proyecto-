package com.jarvis.app.voice

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.nio.FloatBuffer

/** Algo que puntua trozos de audio de 80 ms (el detector real, o uno falso en pruebas). */
interface WakeScorer : AutoCloseable {
    fun process(chunk: ShortArray): Float
    fun reset()
}

/**
 * Detector de "Hey Jarvis", sin internet. Es la misma cadena de openWakeWord
 * (https://github.com/dscripka/openWakeWord) llevada a Kotlin:
 *
 *  1. audio (16 kHz, 16 bits)  -> modelo "melspectrogram" -> 32 bandas cada 10 ms
 *  2. ventanas de 76 bandas    -> modelo "embedding"       -> 96 rasgos cada 80 ms
 *  3. los ultimos 16 rasgos    -> modelo "hey_jarvis"      -> probabilidad 0..1
 *
 * Se le entrega el audio en trozos de [CHUNK] muestras (80 ms) con [process].
 * No es seguro usarlo desde varios hilos a la vez.
 *
 * @param mel, embedding, wakeword el contenido de los tres archivos .onnx.
 */
class WakeWordDetector(mel: ByteArray, embedding: ByteArray, wakeword: ByteArray) : WakeScorer {

    private val env = OrtEnvironment.getEnvironment()
    private val options = OrtSession.SessionOptions().apply {
        // Un solo hilo: gasta menos bateria y de sobra es rapido.
        setIntraOpNumThreads(1)
        setInterOpNumThreads(1)
    }
    private val melSession = env.createSession(mel, options)
    private val embeddingSession = env.createSession(embedding, options)
    private val wakeSession = env.createSession(wakeword, options)
    private val melInput = melSession.inputNames.first()
    private val embeddingInput = embeddingSession.inputNames.first()
    private val wakeInput = wakeSession.inputNames.first()

    // Ultimos 10 s de audio crudo (para el solapamiento del espectrograma).
    private val raw = ShortArray(RAW_MAX)
    private var rawSize = 0

    // Bandas del espectrograma (cada una de 32 valores), como en openWakeWord
    // se empieza con 76 filas de unos.
    private val melFrames = ArrayDeque<FloatArray>()

    // Rasgos de voz (cada uno de 96 valores).
    private val features = ArrayDeque<FloatArray>()

    private var accumulated = 0
    private var predictions = 0

    init {
        repeat(WINDOW) { melFrames.addLast(FloatArray(MEL_BINS) { 1f }) }
        // Igual que openWakeWord: los rasgos empiezan con 10 s de silencio.
        val silence = melspectrogram(ShortArray(16_000 * 10), 0, 16_000 * 10)
        val windows = mutableListOf<FloatArray>()
        var start = 0
        while (start + WINDOW <= silence.size) {
            windows += flattenWindow(silence, start)
            start += STEP
        }
        for (f in embeddings(windows)) addFeature(f)
    }

    /**
     * Procesa 80 ms de audio y devuelve la probabilidad de que se acabe de
     * decir "Hey Jarvis" (0 durante las 5 primeras llamadas, mientras se
     * llenan los buffers, como en openWakeWord).
     */
    override fun process(chunk: ShortArray): Float {
        appendRaw(chunk)
        accumulated += chunk.size
        if (accumulated >= CHUNK) {
            // Espectrograma de lo nuevo mas 3 ventanas de 10 ms de solape.
            val n = minOf(accumulated + 160 * 3, rawSize)
            val newFrames = melspectrogram(raw, rawSize - n, n)
            for (frame in newFrames) melFrames.addLast(frame)
            while (melFrames.size > MEL_MAX) melFrames.removeFirst()

            // Un rasgo nuevo por cada 80 ms recibidos.
            val windows = mutableListOf<FloatArray>()
            for (i in (accumulated / CHUNK - 1) downTo 0) {
                val end = melFrames.size - STEP * i
                val begin = end - WINDOW
                if (begin >= 0) windows += flattenWindow(melFrames, begin)
            }
            for (f in embeddings(windows)) addFeature(f)
            accumulated = 0
        }

        val score = predict()
        predictions++
        return if (predictions <= WARMUP) 0f else score
    }

    /** Olvida lo escuchado (p. ej. despues de una deteccion). */
    override fun reset() {
        accumulated = 0
        predictions = 0
    }

    override fun close() {
        melSession.close()
        embeddingSession.close()
        wakeSession.close()
        options.close()
    }

    // ------------------------------------------------------------ Modelos

    /** Audio -> lista de bandas de 32 valores, con la transformacion x/10 + 2. */
    private fun melspectrogram(audio: ShortArray, from: Int, count: Int): List<FloatArray> {
        val input = FloatArray(count) { audio[from + it].toFloat() }
        OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, count.toLong())).use { tensor ->
            melSession.run(mapOf(melInput to tensor)).use { result ->
                val out = (result.get(0) as OnnxTensor).floatBuffer
                val frames = out.remaining() / MEL_BINS
                return List(frames) { FloatArray(MEL_BINS) { out.get() / 10f + 2f } }
            }
        }
    }

    /** Ventanas de 76 x 32 -> rasgos de 96 valores (todas las ventanas a la vez). */
    private fun embeddings(windows: List<FloatArray>): List<FloatArray> {
        if (windows.isEmpty()) return emptyList()
        val input = FloatArray(windows.size * WINDOW * MEL_BINS)
        windows.forEachIndexed { i, w -> System.arraycopy(w, 0, input, i * w.size, w.size) }
        val shape = longArrayOf(windows.size.toLong(), WINDOW.toLong(), MEL_BINS.toLong(), 1)
        OnnxTensor.createTensor(env, FloatBuffer.wrap(input), shape).use { tensor ->
            embeddingSession.run(mapOf(embeddingInput to tensor)).use { result ->
                val out = (result.get(0) as OnnxTensor).floatBuffer
                return List(windows.size) { FloatArray(FEATURES) { out.get() } }
            }
        }
    }

    /** Los ultimos 16 rasgos -> probabilidad de "Hey Jarvis". */
    private fun predict(): Float {
        val input = FloatArray(N_FEATURES * FEATURES)
        val start = features.size - N_FEATURES
        for (i in 0 until N_FEATURES) System.arraycopy(features[start + i], 0, input, i * FEATURES, FEATURES)
        OnnxTensor.createTensor(env, FloatBuffer.wrap(input), longArrayOf(1, N_FEATURES.toLong(), FEATURES.toLong())).use { tensor ->
            wakeSession.run(mapOf(wakeInput to tensor)).use { result ->
                return (result.get(0) as OnnxTensor).floatBuffer.get(0)
            }
        }
    }

    // ------------------------------------------------------------ Buffers

    private fun appendRaw(chunk: ShortArray) {
        if (rawSize + chunk.size > RAW_MAX) {
            val drop = rawSize + chunk.size - RAW_MAX
            System.arraycopy(raw, drop, raw, 0, rawSize - drop)
            rawSize -= drop
        }
        System.arraycopy(chunk, 0, raw, rawSize, chunk.size)
        rawSize += chunk.size
    }

    private fun addFeature(f: FloatArray) {
        features.addLast(f)
        while (features.size > FEATURES_MAX) features.removeFirst()
    }

    private fun flattenWindow(frames: List<FloatArray>, begin: Int): FloatArray {
        val out = FloatArray(WINDOW * MEL_BINS)
        for (i in 0 until WINDOW) System.arraycopy(frames[begin + i], 0, out, i * MEL_BINS, MEL_BINS)
        return out
    }

    companion object {
        /** 80 ms de audio a 16 kHz. */
        const val CHUNK = 1280
        const val SAMPLE_RATE = 16_000

        private const val MEL_BINS = 32
        private const val WINDOW = 76
        private const val STEP = 8
        private const val FEATURES = 96
        private const val N_FEATURES = 16
        private const val MEL_MAX = 10 * 97
        private const val FEATURES_MAX = 120
        private const val RAW_MAX = SAMPLE_RATE * 10
        private const val WARMUP = 5

        /** Carga los tres modelos desde assets/wakeword. */
        fun fromAssets(context: android.content.Context): WakeWordDetector {
            fun read(name: String) = context.assets.open("wakeword/$name").use { it.readBytes() }
            return WakeWordDetector(
                read("melspectrogram.onnx"),
                read("embedding_model.onnx"),
                read("hey_jarvis_v0.1.onnx")
            )
        }
    }
}
