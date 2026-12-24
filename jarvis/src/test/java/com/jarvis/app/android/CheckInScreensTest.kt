package com.jarvis.app.android

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.jarvis.app.data.AppGraph
import com.jarvis.app.ui.JarvisRoot
import com.jarvis.app.ui.RoutineEditorScreen
import com.jarvis.app.ui.theme.Black
import com.jarvis.app.ui.theme.JarvisTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Las horas de los check-ins en pantalla: el resumen en Ajustes, las horas
 * de un habito en su editor y la hora de cada paso de la rutina.
 * Con -Pscreenshots guarda las imagenes en jarvis/build/screenshots.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h2300dp-xhdpi")
class CheckInScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val repo get() = AppGraph.repo

    @Before
    fun setUp() = runBlocking {
        com.jarvis.app.JarvisApp.startup?.join()
        AppGraph.settings.update { it.copy(setupDone = true, userName = "Julian") }
        val steps = repo.routine.steps()
        repo.setRoutineAskTime(steps[0].id, 5 * 60 + 20)
        repo.setRoutineAskTime(steps[1].id, 5 * 60 + 30)
        val habits = repo.habits.all()
        repo.setHabitAskTimes(habits.first { it.name == "Reading" }.id, listOf(21 * 60 + 30))
        repo.setHabitAskTimes(habits.first { it.name == "Skincare" }.id, listOf(22 * 60))
        repo.setHabitAskTimes(habits.first { it.name == "Clean my Room" }.id, listOf(19 * 60))
        repo.setHabitAskTimes(habits.first { it.name == "Night gratitude" }.id, emptyList())
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private fun showApp() = compose.setContent {
        JarvisTheme { Surface(modifier = Modifier.fillMaxSize(), color = Black) { JarvisRoot() } }
    }

    private fun openTab(label: String) {
        val tab = hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(tab).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(tab).performClick()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun habitTimes(name: String) = runBlocking { repo.habits.all().first { it.name == name }.askTimes }

    @Test
    fun `settings list every habit and routine step with its own time`() {
        showApp()
        openTab("Settings")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Check in now"))
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Make your bed"))
        waitForText("5:20 AM")
        compose.onNodeWithText("Ask me about my habits and routine").assertIsDisplayed()
        compose.onNodeWithText("9:30 PM").assertIsDisplayed()
        compose.onNodeWithText("10:00 AM · 1:00 PM · 4:00 PM · 7:00 PM").assertIsDisplayed()
        shot("44-settings-checkins")

        // Tocar un habito abre sus horas; quitar una se guarda al momento.
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("💧 Water"))
        compose.onNodeWithText("💧 Water").performClick()
        waitForText("Add another time")
        compose.onNodeWithContentDescription("Remove 7:00 PM").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { habitTimes("Water") == "600,780,960" }
        compose.onNodeWithText("Done").performClick()
        waitForText("10:00 AM · 1:00 PM · 4:00 PM")
    }

    @Test
    fun `the habit editor sets the times JARVIS asks`() {
        showApp()
        openTab("Habits")
        waitForText("HABIT")
        compose.onAllNodesWithText("💧 Water")[0].performClick()
        waitForText("Edit habit")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Add another time"))
        compose.onNodeWithText("Ask me if I did it").assertIsDisplayed()
        shot("45-habit-editor-checkin")

        compose.onNodeWithContentDescription("Remove 4:00 PM").performClick()
        compose.onNodeWithContentDescription("Remove 1:00 PM").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { habitTimes("Water") == "600,1140" }
    }

    @Test
    fun `each routine step can have its own time`() {
        compose.setContent {
            JarvisTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Black) {
                    val steps by AppGraph.repo.routine.observeSteps().collectAsState(initial = emptyList())
                    RoutineEditorScreen(steps = steps, onClose = {})
                }
            }
        }
        waitForText("Ask at 5:20 AM")
        compose.onNodeWithText("Ask at 5:30 AM").assertIsDisplayed()
        shot("46-routine-editor-times")

        // Un paso sin hora: se elige en el reloj.
        compose.onAllNodesWithText("Set a time to ask")[0].performClick()
        compose.onNodeWithText("OK").performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            runBlocking { repo.routine.steps()[2].askMinutes } != null
        }
        // Y se puede quitar (Clear).
        compose.onNodeWithText("Ask at 5:20 AM").performClick()
        compose.onNodeWithText("Clear").performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            runBlocking { repo.routine.steps()[0].askMinutes } == null
        }
        assertEquals(5 * 60 + 30, runBlocking { repo.routine.steps()[1].askMinutes })
    }
}
