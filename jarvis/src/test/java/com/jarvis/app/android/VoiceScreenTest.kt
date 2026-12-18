package com.jarvis.app.android

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.jarvis.app.capture.OrbFrame
import com.jarvis.app.capture.VoiceLevels
import com.jarvis.app.capture.VoicePhase
import com.jarvis.app.capture.VoiceResult
import com.jarvis.app.capture.VoiceStage
import com.jarvis.app.ui.theme.JarvisTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * La pantalla de voz a pantalla completa, con el orbe congelado en un cuadro.
 * Tamano de un celular normal (como el Redmi Note 14). Con -Pscreenshots
 * guarda las imagenes en jarvis/build/screenshots.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-xxhdpi")
class VoiceScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private var orbTaps = 0
    private var undos = 0

    private fun stage(phase: VoicePhase, heard: String = "", result: VoiceResult? = null, error: String? = null, frame: OrbFrame) {
        compose.setContent {
            JarvisTheme {
                VoiceStage(
                    phase = phase,
                    thinking = "Thinking…",
                    heard = heard,
                    result = result,
                    error = error,
                    undone = false,
                    levels = VoiceLevels(),
                    onOrb = { orbTaps++ },
                    onUndo = { undos++ },
                    onTalk = {},
                    onType = {},
                    onClose = {},
                    frozen = frame
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `listening, the orb moves with your voice`() {
        stage(VoicePhase.LISTENING, heard = "agéndame subir el proceso de SAP hoy a las 6", frame = OrbFrame(time = 2.4f, level = 0.8f))
        compose.onNodeWithText("LISTENING…").assertExists()
        compose.onRoot().captureRoboImage("build/screenshots/30-voice-listening.png")
        compose.onNodeWithContentDescription("Stop listening").performClick()
        assertEquals(1, orbTaps)
    }

    @Test
    fun `thinking, the rings spin`() {
        stage(VoicePhase.WORKING, heard = "¿qué tengo pendiente esta semana?", frame = OrbFrame(time = 1.1f, level = 0.22f))
        compose.onNodeWithText("THINKING…").assertExists()
        compose.onRoot().captureRoboImage("build/screenshots/31-voice-thinking.png")
    }

    @Test
    fun `speaking, the answer and what was done`() {
        val result = VoiceResult(
            spoken = listOf("Listo, señor Stark.", "Lo agendé para hoy a las 6 de la tarde."),
            detail = "✓ Task added: Subir el proceso de SAP · Today, 6:00 PM",
            undo = {},
            spanish = true,
            aiSource = "Groq · llama-3.3-70b-versatile"
        )
        stage(
            VoicePhase.SPEAKING,
            heard = "necesito que me agendes subir el proceso de SAP hoy a las 6 de la tarde",
            result = result,
            frame = OrbFrame(time = 3.7f, level = 0.65f)
        )
        compose.onNodeWithText("SPEAKING…").assertExists()
        compose.onNodeWithText("✓ Task added", substring = true).assertExists()
        compose.onRoot().captureRoboImage("build/screenshots/32-voice-speaking.png")
        compose.onNodeWithContentDescription("Stop talking").performClick()
        compose.onNodeWithText("Undo").performClick()
        assertEquals(1, orbTaps)
        assertEquals(1, undos)
    }

    @Test
    fun `problems are shown in amber`() {
        stage(VoicePhase.ERROR, error = "I didn't catch that. Please try again.", frame = OrbFrame(time = 0.5f, level = 0.05f))
        compose.onNodeWithText("Talk again").assertExists()
        compose.onRoot().captureRoboImage("build/screenshots/33-voice-error.png")
    }
}
