package com.jarvis.app.voice

import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * "Hey Jarvis" con los modelos reales y audio real (sintetizado con Piper),
 * comparado con la implementacion de referencia de openWakeWord en Python.
 */
class WakeWordDetectorTest {

    companion object {
        private lateinit var detectorFactory: () -> WakeWordDetector

        @BeforeClass
        @JvmStatic
        fun load() {
            val dir = File("src/main/assets/wakeword")
            val mel = File(dir, "melspectrogram.onnx").readBytes()
            val emb = File(dir, "embedding_model.onnx").readBytes()
            val ww = File(dir, "hey_jarvis_v0.1.onnx").readBytes()
            detectorFactory = { WakeWordDetector(mel, emb, ww) }
        }

        @AfterClass
        @JvmStatic
        fun done() = Unit

        /** Lee un WAV de 16 bits mono (busca el bloque "data"). */
        fun readWav(name: String): ShortArray {
            val bytes = File("src/test/resources/wakeword/$name.wav").readBytes()
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4)
                val size = buf.getInt(pos + 4)
                if (id == "data") {
                    val samples = ShortArray(size / 2)
                    buf.position(pos + 8)
                    buf.asShortBuffer().get(samples)
                    return samples
                }
                pos += 8 + size
            }
            error("no data chunk in $name")
        }

        /** Puntuacion maxima del clip, procesado en trozos de 80 ms como en el celular. */
        fun maxScore(detector: WakeWordDetector, audio: ShortArray): Float {
            var best = 0f
            var i = 0
            while (i + WakeWordDetector.CHUNK <= audio.size) {
                best = maxOf(best, detector.process(audio.copyOfRange(i, i + WakeWordDetector.CHUNK)))
                i += WakeWordDetector.CHUNK
            }
            return best
        }
    }

    private fun score(name: String): Float = detectorFactory().use { maxScore(it, readWav(name)) }

    @Test
    fun `hey jarvis is detected in several voices`() {
        // Referencia (Python): lessac 0.997, ryan 0.999, alan 0.996, acento espanol 0.907.
        val reference = mapOf(
            "hey_jarvis_lessac" to 0.997f,
            "hey_jarvis_ryan" to 0.999f,
            "hey_jarvis_alan" to 0.996f,
            "hey_jarvis_es" to 0.907f
        )
        for ((clip, expected) in reference) {
            val s = score(clip)
            assertTrue("$clip should be detected (score $s)", s > 0.5f)
            assertEquals("$clip should match the reference implementation", expected, s, 0.05f)
        }
    }

    @Test
    fun `other speech, noise and silence are ignored`() {
        for (clip in listOf("oye_jarvis_es", "neg_morning", "neg_tareas", "neg_noise", "neg_silence")) {
            val s = score(clip)
            assertTrue("$clip should NOT be detected (score $s)", s < 0.3f)
        }
    }

    @Test
    fun `one detector keeps working across clips`() {
        detectorFactory().use { d ->
            assertTrue(maxScore(d, readWav("neg_morning")) < 0.3f)
            assertTrue(maxScore(d, readWav("hey_jarvis_ryan")) > 0.5f)
            d.reset()
            assertTrue(maxScore(d, readWav("neg_silence")) < 0.3f)
            assertTrue(maxScore(d, readWav("hey_jarvis_lessac")) > 0.5f)
        }
    }

    @Test
    fun `the first chunks are a warm-up and score zero`() {
        detectorFactory().use { d ->
            val audio = readWav("hey_jarvis_ryan")
            repeat(5) { i ->
                assertEquals(0f, d.process(audio.copyOfRange(i * 1280, (i + 1) * 1280)), 0f)
            }
        }
    }
}
