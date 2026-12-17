package com.jarvis.app.ai

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Prueba la IA del celular con un modelo REAL, en el PC (LiteRT-LM de
 * escritorio). El modelo pesa cientos de MB y no esta en el repositorio: la
 * prueba solo corre si se indica su ruta, p. ej.
 *   ./gradlew :jarvis:testDebugUnitTest -PaiModel=/ruta/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm
 */
class LocalAiTest {

    private val model = System.getProperty("jarvis.aiModel").orEmpty()

    @Test
    fun answersUsingTheGivenContext() {
        assumeTrue("No model given (-PaiModel=...)", model.isNotEmpty() && File(model).isFile)
        val system = """
            You are JARVIS, a personal assistant. Be brief. Use only this data.
            ## Tasks for today
            - Call the bank, at 3:00 PM
            - Buy groceries
            ## Habits
            - Reading: not done yet; streak 4
        """.trimIndent()
        LocalAi(File(model), cacheDir = null).use { ai ->
            val start = System.currentTimeMillis()
            val answer = ai.ask(system, "What time do I have to call the bank?", maxOutput = 120)
            println("EN (${System.currentTimeMillis() - start} ms): $answer")
            assertTrue(answer, answer.contains("3"))
            assertTrue(answer, !answer.contains("<think>"))

            val start2 = System.currentTimeMillis()
            val spanish = ai.ask(system, "¿Qué tareas tengo hoy?", maxOutput = 150)
            println("ES (${System.currentTimeMillis() - start2} ms): $spanish")
            // Los modelos pequenos a veces se equivocan; aqui solo se exige una respuesta limpia.
            assertTrue(spanish, spanish.isNotBlank() && !spanish.contains("<think>"))
        }
    }
}
