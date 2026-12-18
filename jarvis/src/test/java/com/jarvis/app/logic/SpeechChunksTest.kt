package com.jarvis.app.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las frases se dicen juntas para que no haya silencios entre ellas. */
class SpeechChunksTest {

    @Test
    fun `an answer is said in one go`() {
        assertEquals(
            listOf("Listo, señor Stark. Lo agendé para hoy a las 6 de la tarde. ¿Algo más?"),
            SpeechChunks.join(listOf("Listo, señor Stark.", " Lo agendé para hoy a las 6 de la tarde. ", "", "¿Algo más?"))
        )
    }

    @Test
    fun `sentences without a final period still sound like two sentences`() {
        assertEquals(
            listOf("Good morning, Julian. It's 5:15 AM. Today: 3 tasks!"),
            SpeechChunks.join(listOf("Good morning, Julian", "It's 5:15 AM", "Today: 3 tasks!"))
        )
        assertEquals(listOf("He said “hi.” Then left."), SpeechChunks.join(listOf("He said “hi.”", "Then left")))
    }

    @Test
    fun `long briefings are cut in big blocks, never inside a sentence`() {
        val sentences = (1..40).map { "This is sentence number $it of the morning briefing." }
        val chunks = SpeechChunks.join(sentences, maxChars = 300)
        assertTrue(chunks.size in 2..10)
        assertTrue(chunks.all { it.length <= 300 })
        assertTrue(chunks.all { it.endsWith(".") })
        assertEquals(sentences.joinToString(" "), chunks.joinToString(" "))
    }

    @Test
    fun `a giant sentence is split at spaces`() {
        val giant = (1..200).joinToString(" ") { "word$it" }
        val chunks = SpeechChunks.join(listOf(giant), maxChars = 250)
        assertTrue(chunks.all { it.length <= 250 })
        assertEquals("$giant.", chunks.joinToString(" "))
        assertTrue(SpeechChunks.timeoutMs(chunks.first()) > 15_000)
    }

    @Test
    fun `nothing to say gives nothing`() {
        assertEquals(emptyList<String>(), SpeechChunks.join(listOf("", "  ")))
    }
}
