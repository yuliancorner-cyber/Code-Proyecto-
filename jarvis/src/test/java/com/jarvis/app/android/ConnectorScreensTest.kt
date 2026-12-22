package com.jarvis.app.android

import android.Manifest
import android.app.Application
import android.content.Context
import android.provider.CalendarContract
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.InboxItem
import com.jarvis.app.data.Note
import com.jarvis.app.ui.JarvisRoot
import com.jarvis.app.ui.theme.Black
import com.jarvis.app.ui.theme.JarvisTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

/**
 * Las pantallas de los conectores: el calendario en Today, los mensajes de
 * otras apps en Brain › Inbox, un chat y sus opciones en Ajustes.
 * Con -Pscreenshots guarda las imagenes en jarvis/build/screenshots.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h2300dp-xhdpi")
class ConnectorScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now()
    private val now = System.currentTimeMillis()
    private fun millis(h: Int, m: Int = 0) = today.atTime(h, m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Before
    fun setUp() = runBlocking {
        com.jarvis.app.JarvisApp.startup?.join()
        FakeCalendar.reset()
        Robolectric.setupContentProvider(FakeCalendar::class.java, CalendarContract.AUTHORITY)
        AppGraph.settings.update { it.copy(setupDone = true, userName = "Julian") }
        Unit
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private fun show() {
        compose.setContent {
            JarvisTheme { Surface(modifier = Modifier.fillMaxSize(), color = Black) { JarvisRoot() } }
        }
    }

    private fun openTab(label: String) {
        val tab = hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        // La barra aparece cuando la base de datos termina de cargar.
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(tab).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(tab).performClick()
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun message(pkg: String, app: String, chat: String, text: String, minutesAgo: Long, sender: String = chat, read: Boolean = false) =
        InboxItem(
            pkg = pkg, app = app, conversation = chat, sender = sender, text = text,
            postedAt = now - minutesAgo * 60_000L, dedupe = "$pkg$chat$text$minutesAgo", read = read
        )

    private fun fillInbox() = runBlocking {
        AppGraph.settings.update { it.copy(inboxEnabled = true) }
        AppGraph.inbox.insertAll(
            listOf(
                message("com.whatsapp", "WhatsApp", "Ana", "¿Me mandas el informe mañana temprano?", 42),
                message("com.whatsapp", "WhatsApp", "Ana", "Es para la reunión de las 10 🙏", 41),
                message("com.whatsapp", "WhatsApp", "Familia", "¿Almorzamos el domingo?", 95, sender = "Mamá"),
                message("com.whatsapp", "WhatsApp", "Familia", "Yo llevo el postre", 90, sender = "Camilo"),
                message("com.google.android.gm", "Gmail", "Bancolombia", "Tu extracto de diciembre ya está disponible.", 180, read = true),
                message("org.telegram.messenger", "Telegram", "Grupo de cálculo", "Mañana hay quiz del capítulo 3", 300, sender = "Laura")
            )
        )
        AppGraph.repo.saveNote(Note(body = "Idea: record a 1-minute voice memo after every lecture."))
    }

    @Test
    fun `brain inbox collects notes and messages labeled by app`() {
        fillInbox()
        show()
        openTab("Brain")
        compose.onNodeWithText("Inbox 6").performClick() // 1 nota + 5 mensajes sin leer
        waitForText("Familia")
        compose.onNodeWithText("Bancolombia").assertIsDisplayed()
        compose.onNodeWithText("Grupo de cálculo").assertIsDisplayed()
        compose.onNodeWithText("Idea: record a 1-minute voice memo after every lecture.").assertIsDisplayed()
        compose.onNodeWithText("WhatsApp 4").assertIsDisplayed()
        shot("40-brain-inbox")

        // Solo Gmail.
        compose.onAllNodesWithText("Gmail")[0].performScrollTo().performClick() // el filtro, arriba de la lista
        waitForText("Tu extracto de diciembre ya está disponible.")
        assertTrue(compose.onAllNodesWithText("Familia").fetchSemanticsNodes().isEmpty())
        compose.onNodeWithText("Everything").performScrollTo().performClick()
        waitForText("Ana")

        // Abrir un chat: se marca como leido, y un mensaje se vuelve tarea.
        compose.onNodeWithText("Ana").performClick()
        waitForText("Es para la reunión de las 10 🙏")
        compose.onNodeWithText("Open WhatsApp").assertIsDisplayed()
        shot("41-inbox-chat")
        compose.onNodeWithText("¿Me mandas el informe mañana temprano?").performClick()
        compose.onNodeWithText("Turn into a task").performClick()
        compose.waitUntil(timeoutMillis = 10_000) {
            runBlocking { AppGraph.repo.tasks.all().any { it.title == "¿Me mandas el informe mañana temprano?" } }
        }
        compose.waitUntil(timeoutMillis = 10_000) {
            runBlocking { AppGraph.inbox.conversation("com.whatsapp", "Ana").all { it.read } }
        }
    }

    @Test
    fun `today shows the calendar and unread messages`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        FakeCalendar.calendar(1, "Personal", primary = true)
        FakeCalendar.instance(1, "Standup", millis(9), millis(9, 15), location = "Zoom")
        FakeCalendar.instance(1, "Dentist", millis(15), millis(16), location = "Calle 100")
        FakeCalendar.instance(1, "Gym", millis(18, 30), millis(19, 30))
        AppGraph.settings.update { it.copy(calendarEnabled = true) }
        fillInbox()
        show()
        waitForText("Dentist")
        compose.onNodeWithText("Standup").assertIsDisplayed()
        compose.onNodeWithText("5 unread messages").assertIsDisplayed()
        compose.onNodeWithText("WhatsApp 4 · Telegram 1").assertIsDisplayed()
        shot("42-today-calendar")

        // Tocar los mensajes abre Brain › Inbox.
        compose.onNodeWithText("5 unread messages").performClick()
        waitForText("Familia")
    }

    @Test
    fun `settings show both connectors`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        FakeCalendar.calendar(1, "Personal", primary = true)
        FakeCalendar.calendar(2, "Holidays in Colombia", writable = false)
        AppGraph.settings.update { it.copy(calendarEnabled = true, inboxEnabled = true) }
        context.getSharedPreferences("inbox_seen", Context.MODE_PRIVATE).edit()
            .putString("com.whatsapp", "WhatsApp")
            .putString("com.google.android.gm", "Gmail")
            .putString("com.bancolombia.app", "Bancolombia")
            .apply()
        show()
        openTab("Settings")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Delete saved messages"))
        waitForText("Holidays in Colombia")
        compose.onNodeWithText("Notification access", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Allow notification access").assertIsDisplayed()
        compose.onNodeWithText("Bancolombia").assertIsDisplayed()
        shot("43-settings-connectors")
    }
}
