package com.jarvis.app.android

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.jarvis.app.data.AppGraph
import com.jarvis.app.logic.QuickReplies
import com.jarvis.app.ui.QuickRepliesDialog
import com.jarvis.app.ui.theme.JarvisTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Editar las respuestas rapidas. Con el tamano de pantalla por defecto: en
 * Robolectric, un dialogo con campos de texto en pantallas altas no llega a
 * quedar quieto.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class QuickRepliesDialogTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `quick replies are removed, added and saved`() {
        runBlocking { com.jarvis.app.JarvisApp.startup?.join() }
        var closed = false
        compose.setContent { JarvisTheme { QuickRepliesDialog(AppGraph.settings.value) { closed = true } } }
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/51-quick-replies-dialog.png")

        compose.onNodeWithContentDescription("Remove Ya voy en camino.").performClick()
        compose.onNode(hasText("New quick reply") and hasSetTextAction()).performScrollTo().performTextInput("Llego en 10 minutos")
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithText(QuickReplies.DEFAULT_AFTER).performScrollTo().performTextReplacement("Ya salí, cuéntame")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { closed }

        val settings = AppGraph.settings.value
        assertEquals("Ya salí, cuéntame", settings.afterBusyReply)
        assertEquals(QuickReplies.DEFAULT_BUSY, settings.busyReply)
        assertTrue(settings.quickReplies.toString(), "Ya voy en camino." !in settings.quickReplies)
        assertEquals("Llego en 10 minutos", settings.quickReplies.last())
    }
}
