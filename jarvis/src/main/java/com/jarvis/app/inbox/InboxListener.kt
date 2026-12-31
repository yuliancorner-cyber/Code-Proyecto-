package com.jarvis.app.inbox

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.jarvis.app.data.AppGraph
import com.jarvis.app.logic.InboxApps
import com.jarvis.app.logic.InboxLogic
import com.jarvis.app.logic.RawMessage
import com.jarvis.app.logic.RawNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Conector de notificaciones: Android le pasa a JARVIS cada notificacion que
 * llega (con el permiso "Acceso a notificaciones"), y las de las apps que
 * elegiste (WhatsApp, Gmail, Telegram...) se guardan en Brain › Inbox.
 *
 * Es lo mismo que usan los relojes inteligentes: JARVIS solo ve lo que sale
 * como notificacion (no el historial de tus chats) y todo queda en el celular.
 */
class InboxListener : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        connected.value = true
        AppGraph.scope.launch { InboxStore.prune(this@InboxListener) }
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        connected.value = false
        // Xiaomi a veces la desconecta: se pide volver a conectarla.
        if (AppGraph.settings.value.inboxEnabled) {
            try {
                requestRebind(ComponentName(this, InboxListener::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Could not ask to rebind", e)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!AppGraph.settings.value.inboxEnabled) return
        val raw = try {
            InboxStore.read(sbn.packageName, sbn.key, sbn.postTime, sbn.notification)
        } catch (e: Exception) {
            Log.w(TAG, "Could not read a notification", e)
            return
        }
        AppGraph.scope.launch { InboxStore.save(this@InboxListener, raw) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        if (!AppGraph.settings.value.inboxEnabled) return
        // La abriste o la descartaste (o la app la quito al leer el chat): ya la viste.
        if (reason in SEEN_REASONS) {
            val key = sbn.key
            AppGraph.scope.launch { AppGraph.inbox.markReadByKey(key) }
        }
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        connected.value = false
        super.onDestroy()
    }

    companion object {
        private const val TAG = "JarvisInbox"

        private val SEEN_REASONS = setOf(
            REASON_CLICK, REASON_CANCEL, REASON_CANCEL_ALL, REASON_APP_CANCEL, REASON_APP_CANCEL_ALL
        )

        /** El servicio, mientras Android lo tiene conectado (para responder). */
        @Volatile
        internal var instance: InboxListener? = null

        private val connected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = connected

        /** Si JARVIS tiene el permiso "Acceso a notificaciones". */
        fun hasAccess(context: Context): Boolean =
            context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        /** La pantalla de Android donde se da el permiso. */
        fun accessIntent(context: Context): Intent {
            val component = ComponentName(context, InboxListener::class.java)
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(AndroidSettings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component.flattenToString())
            } else {
                Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        /** Pide a Android que conecte el servicio (al activarlo o al abrir la app). */
        fun rebind(context: Context) {
            if (!AppGraph.settings.value.inboxEnabled || !hasAccess(context) || instance != null) return
            try {
                requestRebind(ComponentName(context, InboxListener::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Could not rebind", e)
            }
        }

        /** Al apagar la bandeja: Android deja de pasarle notificaciones a JARVIS. */
        fun unbind() {
            try {
                instance?.requestUnbind()
            } catch (e: Exception) {
                Log.w(TAG, "Could not unbind", e)
            }
        }
    }
}

/** Leer, guardar y limpiar los mensajes de la bandeja. */
object InboxStore {

    private const val TAG = "JarvisInbox"
    private const val SEEN_PREFS = "inbox_seen"

    private val seenVersion = MutableStateFlow(0)
    /** Cambia cuando aparece una app nueva con notificaciones (para Ajustes). */
    val seenChanges: StateFlow<Int> = seenVersion

    private var savedSincePrune = 0

    /** Saca de la notificacion de Android lo que importa. */
    fun read(pkg: String, key: String, postTime: Long, n: Notification): RawNotification {
        val extras = n.extras
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val me = style?.user?.name?.toString()?.trim().orEmpty()
        val messages = style?.messages.orEmpty().map { m ->
            val sender = m.person?.name?.toString()?.trim()
            // Lo que escribiste tu sale sin remitente (o con tu nombre).
            val mine = sender.isNullOrEmpty() || (me.isNotEmpty() && sender == me)
            RawMessage(if (mine) null else sender, m.text?.toString().orEmpty(), m.timestamp)
        }
        fun text(name: String) = extras?.getCharSequence(name)?.toString().orEmpty()
        val lines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }.orEmpty()
        return RawNotification(
            pkg = pkg,
            key = key,
            postTime = postTime,
            title = text(Notification.EXTRA_TITLE),
            text = text(Notification.EXTRA_TEXT),
            bigText = text(Notification.EXTRA_BIG_TEXT),
            lines = lines,
            conversationTitle = style?.conversationTitle?.toString() ?: text(Notification.EXTRA_CONVERSATION_TITLE),
            messages = messages,
            ongoing = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0,
            groupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            category = n.category
        )
    }

    /**
     * Guarda los mensajes de [raw] si la bandeja esta activada y su app
     * tambien. Devuelve cuantos mensajes nuevos se guardaron.
     */
    suspend fun save(context: Context, raw: RawNotification): Int {
        val settings = AppGraph.settings.value
        if (!settings.inboxEnabled || InboxApps.isBlocked(raw.pkg, context.packageName)) return 0
        val app = label(context, raw.pkg)
        // Toda app con notificaciones sale en Ajustes, para poder activarla.
        val items = InboxLogic.toItems(raw, app)
        if (items.isEmpty()) return 0
        remember(context, raw.pkg, app)
        if (!InboxApps.isOn(settings, raw.pkg)) return 0
        return try {
            val added = AppGraph.inbox.insertAll(items).count { it > 0 }
            savedSincePrune += added
            if (savedSincePrune >= 100) prune(context)
            // Si estas en un evento del calendario, avisar al terminar quien escribio.
            if (added > 0) CatchUp.onMessage(context, raw.pkg)
            added
        } catch (e: Exception) {
            Log.w(TAG, "Could not save messages", e)
            0
        }
    }

    /** Borra lo viejo (los dias de Ajustes) y deja como mucho [InboxLogic.MAX_STORED]. */
    suspend fun prune(context: Context, now: Long = System.currentTimeMillis()) {
        savedSincePrune = 0
        try {
            val days = AppGraph.settings.value.inboxKeepDays.coerceIn(1, 365)
            AppGraph.inbox.deleteOlderThan(now - days * 24L * 60 * 60 * 1000)
            AppGraph.inbox.trimTo(InboxLogic.MAX_STORED)
        } catch (e: Exception) {
            Log.w(TAG, "Could not clean the inbox", e)
        }
    }

    /** El nombre de la app ("WhatsApp"). */
    fun label(context: Context, pkg: String): String {
        InboxApps.known(pkg)?.let { return it.name }
        return try {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString().ifBlank { InboxApps.fallbackName(pkg) }
        } catch (e: Exception) {
            InboxApps.fallbackName(pkg)
        }
    }

    /** Apps que han mandado notificaciones (paquete -> nombre). */
    fun seenApps(context: Context): Map<String, String> =
        context.getSharedPreferences(SEEN_PREFS, Context.MODE_PRIVATE).all
            .mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()

    private fun remember(context: Context, pkg: String, app: String) {
        val prefs = context.getSharedPreferences(SEEN_PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(pkg, null) == app) return
        prefs.edit().putString(pkg, app).apply()
        seenVersion.value++
    }

    /** Si la app esta instalada (para la lista de Ajustes). */
    fun isInstalled(context: Context, pkg: String): Boolean = try {
        context.packageManager.getApplicationInfo(pkg, 0)
        true
    } catch (e: Exception) {
        false
    }
}
