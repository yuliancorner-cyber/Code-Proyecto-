package com.jarvis.app.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las cuentas que mueven el orbe de la pantalla de voz. */
class OrbMathTest {

    @Test
    fun `the microphone volume becomes 0 to 1`() {
        assertEquals(0f, OrbMath.micLevel(-2f), 0.001f)
        assertEquals(0f, OrbMath.micLevel(-10f), 0.001f) // silencio total
        assertEquals(0.5f, OrbMath.micLevel(4f), 0.001f)
        assertEquals(1f, OrbMath.micLevel(15f), 0.001f) // grito: no se sale
    }

    @Test
    fun `each word gives a pulse that fades`() {
        assertEquals(1f, OrbMath.wordPulse(0f), 0.001f)
        assertTrue(OrbMath.wordPulse(100f) > OrbMath.wordPulse(300f))
        assertTrue(OrbMath.wordPulse(1_500f) < 0.01f)
        assertEquals(0f, OrbMath.wordPulse(Float.MAX_VALUE), 0.001f)
    }

    @Test
    fun `the orb follows what JARVIS is doing`() {
        val loud = OrbMath.target(OrbMode.LISTENING, mic = 1f, msSinceWord = Float.MAX_VALUE, time = 0f)
        val quiet = OrbMath.target(OrbMode.LISTENING, mic = 0f, msSinceWord = Float.MAX_VALUE, time = 0f)
        assertTrue(loud > 0.9f && quiet < 0.2f)
        val word = OrbMath.target(OrbMode.SPEAKING, mic = 0f, msSinceWord = 0f, time = 0f)
        val pause = OrbMath.target(OrbMode.SPEAKING, mic = 0f, msSinceWord = 2_000f, time = 0f)
        assertTrue(word > pause + 0.4f)
        assertTrue(OrbMath.target(OrbMode.ERROR, 1f, 0f, 0f) < 0.1f)
        for (mode in OrbMode.entries) for (t in listOf(0f, 0.3f, 7f)) {
            val v = OrbMath.target(mode, 1f, 0f, t)
            assertTrue("$mode $v", v in 0f..1f)
        }
        assertTrue(OrbMath.spin(OrbMode.THINKING) > OrbMath.spin(OrbMode.LISTENING))
    }

    @Test
    fun `it rises fast and falls slowly, without jumping`() {
        val up = OrbMath.smooth(0f, 1f, 1 / 60f)
        val down = 1f - OrbMath.smooth(1f, 0f, 1 / 60f)
        assertTrue(up > down)
        assertTrue(up < 1f)
        // Un cuadro muy lento (el celular se trabo) no lo hace saltar de golpe.
        assertTrue(OrbMath.smooth(0f, 1f, 5f) < 1f)
        assertEquals(0.5f, OrbMath.smooth(0.5f, 0.5f, 1 / 60f), 0.0001f)
    }

    @Test
    fun `the waves stay inside the orb and stop when there is no sound`() {
        for (seed in 0..2) for (i in 0..50) {
            val v = OrbMath.wave(i * 0.13f, i * 0.07f, 1f, seed)
            assertTrue(v in -1f..1f)
            assertEquals(0f, OrbMath.wave(i * 0.13f, i * 0.07f, 0f, seed), 0.0001f)
        }
    }

    @Test
    fun `the side waves are tallest next to the orb and flat at the screen edges`() {
        assertEquals(1f, OrbMath.sideFade(0.5f, 0.3f), 0.001f)
        assertEquals(1f, OrbMath.sideFade(0.2f, 0.3f), 0.001f)
        assertEquals(0f, OrbMath.sideFade(0f, 0.3f), 0.001f)
        assertEquals(0f, OrbMath.sideFade(1f, 0.3f), 0.001f)
        assertTrue(OrbMath.sideFade(0.15f, 0.3f) > OrbMath.sideFade(0.05f, 0.3f))
    }
}
