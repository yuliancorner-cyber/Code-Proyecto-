package com.jarvis.app.inbox

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import android.util.Log
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.InboxItem
import com.jarvis.app.logic.InboxLogic

/**
 * Responder y abrir chats desde Brain › Inbox.
 *
 * Se responde con el mismo boton "Responder" de la notificacion (como un
 * reloj inteligente): solo funciona mientras la notificacion sigue en la
 * cortina. Siempre lo pide el usuario con el boton Send: la IA nunca envia
 * nada sola.
 */
object InboxReply {

    private const val TAG = "JarvisInbox"

    /** Para las pruebas: las notificaciones activas (en el celular, las del servicio). */
    internal var activeSource: (() -> List<StatusBarNotification>)? = null

    private fun active(): List<StatusBarNotification> {
        activeSource?.let { return it() }
        val service = InboxListener.instance ?: return emptyList()
        return try {
            service.activeNotifications?.toList().orEmpty()
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** La notificacion activa de ese chat, si sigue en la cortina. */
    fun findActive(context: Context, pkg: String, conversation: String, key: String = ""): StatusBarNotification? {
        val list = active().filter { it.packageName == pkg }
        if (key.isNotEmpty()) list.firstOrNull { it.key == key }?.let { return it }
        return list.firstOrNull { sbn ->
            try {
                val raw = InboxStore.read(sbn.packageName, sbn.key, sbn.postTime, sbn.notification)
                !raw.groupSummary && InboxLogic.conversationOf(raw, InboxStore.label(context, pkg)) == conversation
            } catch (e: Exception) {
                false
            }
        }
    }

    /** El boton "Responder" de una notificacion (con campo de texto), o null. */
    fun replyAction(n: Notification): Notification.Action? {
        val withInput = n.actions?.filter { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }.orEmpty()
        if (withInput.isEmpty()) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            withInput.firstOrNull { it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY }?.let { return it }
        }
        return withInput.first()
    }

    /** Si ese chat se puede responder desde JARVIS ahora mismo. */
    fun canReply(context: Context, pkg: String, conversation: String, key: String = ""): Boolean =
        findActive(context, pkg, conversation, key)?.let { replyAction(it.notification) } != null

    /** El Intent con el texto escrito, como lo espera la app de mensajes. */
    fun fill(action: Notification.Action, text: String): Intent {
        val inputs = action.remoteInputs ?: emptyArray()
        val results = Bundle()
        for (input in inputs) results.putCharSequence(input.resultKey, text)
        val intent = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        RemoteInput.addResultsToIntent(inputs, intent, results)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
        }
        return intent
    }

    /** Envia [text] como respuesta. false si ya no se puede (la notificacion se fue). */
    suspend fun send(context: Context, pkg: String, conversation: String, key: String, app: String, text: String): Boolean {
        val message = text.trim()
        if (message.isEmpty()) return false
        val sbn = findActive(context, pkg, conversation, key) ?: return false
        val action = replyAction(sbn.notification) ?: return false
        return try {
            action.actionIntent.send(context, 0, fill(action, message))
            val now = System.currentTimeMillis()
            AppGraph.inbox.insertAll(
                listOf(
                    InboxItem(
                        pkg = pkg,
                        app = app,
                        conversation = conversation,
                        sender = InboxItem.SELF,
                        text = message,
                        postedAt = now,
                        notificationKey = sbn.key,
                        dedupe = InboxLogic.hash("$pkg|$conversation|self|$now|$message"),
                        read = true
                    )
                )
            )
            AppGraph.inbox.markConversationRead(pkg, conversation)
            true
        } catch (e: PendingIntent.CanceledException) {
            Log.w(TAG, "The reply button is gone", e)
            false
        }
    }

    /** Abre el chat en su app (el de la notificacion si sigue, si no la app). */
    fun open(context: Context, pkg: String, conversation: String, key: String = ""): Boolean {
        val sbn = findActive(context, pkg, conversation, key)
        val content = sbn?.notification?.contentIntent
        if (content != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val options = android.app.ActivityOptions.makeBasic()
                        .setPendingIntentBackgroundActivityStartMode(android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                    content.send(context, 0, null, null, null, null, options.toBundle())
                } else {
                    content.send()
                }
                return true
            } catch (e: Exception) {
                Log.w(TAG, "Could not open the chat", e)
            }
        }
        val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return try {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            false
        }
    }
}
