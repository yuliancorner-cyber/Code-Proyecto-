package com.jarvis.app.android

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.CalendarContract
import android.service.notification.StatusBarNotification
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.jarvis.app.Routes
import com.jarvis.app.ai.Assistant
import com.jarvis.app.ai.CloudAi
import com.jarvis.app.ai.FakeAiServer
import com.jarvis.app.data.AppGraph
import com.jarvis.app.inbox.InboxReply
import com.jarvis.app.inbox.InboxStore
import com.jarvis.app.logic.QuickReplies
import com.jarvis.app.ui.JarvisRoot
import com.jarvis.app.ui.theme.Black
import com.jarvis.app.ui.theme.JarvisTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Responder con ayuda, en pantalla: las respuestas rapidas y el menu de la IA
 * en un chat, "Catch up" y la lista de respuestas en Ajustes.
 * Con -Pscreenshots guarda las imagenes en jarvis/build/screenshots.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h2300dp-xhdpi")
class ReplyScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val app get() = context as Application
    private val now = System.currentTimeMillis()
    private val server = FakeAiServer()
    private val realFactory = Assistant.cloudFactory
    private val active = mutableListOf<StatusBarNotification>()

    @Before
    fun setUp() = runBlocking {
        com.jarvis.app.JarvisApp.startup?.join()
        FakeCalendar.reset()
        Robolectric.setupContentProvider(FakeCalendar::class.java, CalendarContract.AUTHORITY)
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        AppGraph.settings.update { it.copy(setupDone = true, userName = "Julian", inboxEnabled = true, calendarEnabled = true) }
        Assistant.cloudFactory = { url, key -> CloudAi(if (url.startsWith("http://127.0.0.1")) url else "http://127.0.0.1:1/v1", key) }
        InboxReply.activeSource = { active.toList() }
        Unit
    }

    @After
    fun tearDown() {
        InboxReply.activeSource = null
        server.close()
        Assistant.cloudFactory = realFactory
        Assistant.clearCache()
        Routes.consume()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    /** Con dialogos o menus (van en otra ventana). */
    private fun screen(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/$name.png")
    }

    private fun show() = compose.setContent {
        JarvisTheme { Surface(modifier = Modifier.fillMaxSize(), color = Black) { JarvisRoot() } }
    }

    private fun openTab(label: String) {
        val tab = hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodes(tab).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(tab).performClick()
    }

    private fun waitForText(text: String, substring: Boolean = false) {
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun replyIntent(): PendingIntent = PendingIntent.getBroadcast(
        context, 1, Intent("test.REPLY").setPackage(context.packageName), PendingIntent.FLAG_MUTABLE
    )

    /** Llega un chat (con su boton "Responder"); [inShade] = sigue en la cortina. */
    private fun receive(pkg: String, title: String, vararg messages: Pair<String, String>, minutesAgo: Long = 20, inShade: Boolean = true) =
        runBlocking {
            val style = NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
            messages.forEachIndexed { i, (who, text) ->
                style.addMessage(text, now - minutesAgo * 60_000L + i * 60_000L, Person.Builder().setName(who).build())
            }
            if (messages.any { it.first != title }) style.setConversationTitle(title).setGroupConversation(true)
            val reply = NotificationCompat.Action.Builder(0, "Reply", replyIntent())
                .addRemoteInput(RemoteInput.Builder("reply_text").setLabel("Reply").build())
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
                .build()
            val n: Notification = NotificationCompat.Builder(context, "test")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setStyle(style)
                .addAction(reply)
                .build()
            val sbn = StatusBarNotification(pkg, pkg, title.hashCode(), title, 10_123, 0, 0, n, Process.myUserHandle(), now)
            InboxStore.save(context, InboxStore.read(pkg, sbn.key, now, n))
            if (inShade) active += sbn
        }

    private fun sentReplies(): List<String> = shadowOf(app).broadcastIntents.filter { it.action == "test.REPLY" }.map {
        android.app.RemoteInput.getResultsFromIntent(it)!!.getCharSequence("reply_text").toString()
    }

    private fun meeting() {
        FakeCalendar.instance(1, "Team meeting", now - 30 * 60_000L, now + 45 * 60_000L)
    }

    private fun fakeAi(answer: String) {
        server.handler = { request ->
            when (request.path) {
                "/v1/models" -> 200 to """{"data":[{"id":"llama3.2"}]}"""
                "/v1/chat/completions" -> 200 to FakeAiServer.chatReply(answer)
                else -> 404 to "{}"
            }
        }
        AppGraph.settings.update { it.copy(aiEngine = "CLOUD", aiProvider = "CUSTOM", aiBaseUrl = server.baseUrl, aiModel = "") }
    }

    private fun replyField() = compose.onNode(hasSetTextAction())

    @Test
    fun `a chat has quick replies, a busy reply and the AI menu`() {
        meeting()
        fakeAi("¡Claro! Salgo a las 5 y paso por tu casa.")
        receive("com.whatsapp", "Ana", "Ana" to "¿Me ayudas con la mudanza el sábado?", "Ana" to "Sería en la mañana 🙏")
        show()
        openTab("Brain")
        compose.onNodeWithText("Inbox", substring = true).performClick()
        waitForText("Ana")
        compose.onAllNodesWithText("Ana")[0].performClick()
        waitForText("Sería en la mañana 🙏")
        waitForText("Busy until", substring = true)
        shot("47-chat-quick-replies")

        // "Busy until …" pone la frase con la hora en que termina la reunion; otra se agrega.
        compose.onNodeWithText("Busy until", substring = true).performClick()
        compose.onNodeWithText("Ya voy en camino.").performScrollTo().performClick()
        val text = replyField().fetchSemanticsNode().config[SemanticsProperties.EditableText].text
        assertTrue(text, text.startsWith("Estoy ocupado hasta las ") && text.endsWith("Te escribo apenas termine. Ya voy en camino."))

        // ✨: lo que le pides a la IA. Con tu texto aparece "Improve my text".
        compose.onNodeWithContentDescription("Draft a reply with AI").performClick()
        waitForText("Say yes")
        compose.onNodeWithText("Improve my text").assertIsDisplayed()
        screen("48-chat-ai-menu")
        compose.onNodeWithText("Say yes").performClick()
        // Antes de mandar el chat a la nube, pregunta.
        waitForText("Draft with your AI?")
        compose.onNodeWithText("Draft").performClick()
        waitForText("¡Claro! Salgo a las 5 y paso por tu casa.")
        assertTrue(sentReplies().isEmpty())

        // Solo se envia al tocar Send.
        compose.onNodeWithContentDescription("Send reply").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { sentReplies().isNotEmpty() }
        assertEquals(listOf("¡Claro! Salgo a las 5 y paso por tu casa."), sentReplies())
    }

    @Test
    fun `catch up has a reply ready for each chat`() {
        receive("com.whatsapp", "Ana", "Ana" to "¿Vienes a cenar hoy?", "Ana" to "Hago lasaña 🍝", minutesAgo = 50)
        receive("com.whatsapp", "Familia", "Mamá" to "¿Quién recoge a la abuela?", "Camilo" to "Yo no puedo", minutesAgo = 40)
        receive("org.telegram.messenger", "Laura", "Laura" to "¿Me pasas los apuntes de cálculo?", minutesAgo = 30, inShade = false)
        show()
        openTab("Brain")
        compose.onNodeWithText("Inbox", substring = true).performClick()
        waitForText("Catch up · 3 chats are waiting")
        compose.onNodeWithText("Catch up · 3 chats are waiting").performClick()
        waitForText("Hago lasaña 🍝")
        // Ana: la respuesta de siempre lista. Familia (grupo): vacia. Laura: su notificacion ya no esta.
        compose.onNodeWithText(QuickReplies.DEFAULT_AFTER).assertIsDisplayed()
        compose.onNodeWithText("Open Telegram").assertIsDisplayed()
        shot("49-catch-up")

        compose.onNodeWithContentDescription("Send to Ana").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { sentReplies().isNotEmpty() }
        assertEquals(listOf(QuickReplies.DEFAULT_AFTER), sentReplies())
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithText("Hago lasaña 🍝").fetchSemanticsNodes().isEmpty() }

        // Al grupo le escribes tu.
        compose.onNode(hasSetTextAction()).performTextInput("Yo la recojo a las 6")
        compose.onNodeWithContentDescription("Send to Familia").performClick()
        compose.waitUntil(timeoutMillis = 10_000) { sentReplies().size == 2 }
        assertEquals("Yo la recojo a las 6", sentReplies().last())

        // Laura: "Mark as read" la quita sin responder.
        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithText("Mark as read").fetchSemanticsNodes().size == 1 }
        compose.onNodeWithText("Mark as read").performClick()
        waitForText("All caught up")
    }

    @Test
    fun `tapping the catch up notice opens it`() {
        receive("com.whatsapp", "Ana", "Ana" to "¿Vienes a cenar hoy?", minutesAgo = 10)
        Routes.handle(
            Intent().putExtra(Routes.EXTRA_OPEN, Routes.OPEN_CATCH_UP).putExtra(Routes.EXTRA_SINCE, now - 15 * 60_000L)
        )
        show()
        waitForText("Catch up")
        waitForText("¿Vienes a cenar hoy?")
        compose.onNodeWithText("Waiting for your reply · since", substring = true).assertIsDisplayed()
    }

    @Test
    fun `settings show quick replies and catch up`() {
        show()
        openTab("Settings")
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText("Delete saved messages"))
        waitForText("Catch me up after calendar events")
        compose.onNodeWithText("Quick replies").assertIsDisplayed()
        compose.onNodeWithText("${QuickReplies.DEFAULTS.size}").assertIsDisplayed()
        shot("50-settings-replies")
    }
}
