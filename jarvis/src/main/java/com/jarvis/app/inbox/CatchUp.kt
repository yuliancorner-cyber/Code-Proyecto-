package com.jarvis.app.inbox

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.jarvis.app.R
import com.jarvis.app.Routes
import com.jarvis.app.data.AppGraph
import com.jarvis.app.logic.CatchUpLogic
import com.jarvis.app.logic.InboxApps
import com.jarvis.app.logic.InboxLogic
import com.jarvis.app.reminders.Notifications
import com.jarvis.app.reminders.ReminderScheduler
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * "Modo ocupado": si te escriben mientras tu calendario dice que estas en un
 * evento, al terminar JARVIS te avisa quien te escribio, y en "Catch up" tienes
 * una respuesta lista para cada chat. Nada se envia sin que toques Send.
 */
object CatchUp {

    private const val TAG = "JarvisCatchUp"
    private const val PREFS = "catchup"
    /** Si el aviso se perdio (celular apagado), se da igual si no paso mucho. */
    private const val MISSED_MS = 6 * 60 * 60_000L

    /** El rato ocupado del que se avisara al terminar. */
    data class Window(val start: Long, val end: Long, val label: String) {
        val fireAt: Long get() = end + CatchUpLogic.DELAY_MS
    }

    fun pending(context: Context): Window? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val end = prefs.getLong("end", 0L)
        if (end <= 0L) return null
        return Window(prefs.getLong("start", end), end, prefs.getString("label", "").orEmpty().ifEmpty { "your event" })
    }

    private fun save(context: Context, window: Window?) {
        val edit = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (window == null) edit.clear() else {
            edit.putLong("start", window.start).putLong("end", window.end).putString("label", window.label)
        }
        edit.apply()
    }

    private fun local(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone)

    private fun millis(t: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Long =
        t.atZone(zone).toInstant().toEpochMilli()

    /**
     * Llego un mensaje de chat de [pkg]: si estas en un evento del calendario,
     * deja programado el aviso para cuando termine.
     */
    suspend fun onMessage(context: Context, pkg: String, now: Long = System.currentTimeMillis()) {
        val settings = AppGraph.settings.value
        if (!settings.catchUpEnabled || !settings.inboxEnabled || !InboxApps.isChat(pkg)) return
        val current = pending(context)
        // Ya esta programado para este mismo rato ocupado.
        if (current != null && now >= current.start && now < current.end) return
        val block = ReplyAssist.busyNow(context, settings, local(now)) ?: return
        val start = millis(block.start)
        // Si quedaba un aviso sin dar (el evento anterior acaba de terminar), se juntan.
        val from = if (current != null && current.fireAt > now) minOf(current.start, start) else start
        save(context, Window(from, millis(block.end), block.label))
        ReminderScheduler.sync(context)
    }

    /** Para ReminderScheduler: cuando avisar, o null si no hay nada pendiente. */
    fun alarmAt(context: Context, now: Long = System.currentTimeMillis()): Long? {
        val window = pending(context) ?: return null
        return when {
            window.fireAt > now -> window.fireAt
            now - window.fireAt < MISSED_MS -> now + 30_000L
            else -> {
                save(context, null)
                null
            }
        }
    }

    /**
     * Termino el rato ocupado: si alguien te escribio y sigue esperando,
     * muestra el aviso. Devuelve si se mostro.
     */
    suspend fun fire(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val window = pending(context) ?: return false
        val settings = AppGraph.settings.value
        // El evento se alargo (o empezo otro seguido): se avisa al terminar ese.
        val stillBusy = ReplyAssist.busyNow(context, settings, local(now))
        if (stillBusy != null && settings.catchUpEnabled) {
            val end = millis(stillBusy.end)
            if (end > window.end) {
                save(context, window.copy(end = end))
                return false
            }
        }
        save(context, null)
        if (!settings.catchUpEnabled || !settings.inboxEnabled) return false
        val waiting = try {
            CatchUpLogic.waiting(AppGraph.inbox.recent(), window.start)
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the inbox", e)
            emptyList()
        }
        if (waiting.isEmpty() || !Notifications.enabled(context)) return false
        notify(context, window, waiting)
        return true
    }

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, window: Window, waiting: List<com.jarvis.app.logic.InboxConversation>) {
        val (title, text) = CatchUpLogic.notification(waiting, window.label)
        val open = Routes.catchUpIntent(context, window.start)
        val lines = NotificationCompat.InboxStyle().setBigContentTitle(title)
        for (c in waiting.take(5)) {
            val last = c.items.first()
            lines.addLine("${c.app} · ${c.title}: ${InboxLogic.line(last).take(80)}")
        }
        if (waiting.size > 5) lines.setSummaryText("+${waiting.size - 5} more")
        val public = NotificationCompat.Builder(context, Notifications.CHANNEL_CATCH_UP)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Catch up")
            .setContentText("Messages are waiting for your reply")
            .build()
        val n = NotificationCompat.Builder(context, Notifications.CHANNEL_CATCH_UP)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(Notifications.ACCENT)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(lines)
            .setSubText("Catch up")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Catch up", open)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(Notifications.ID_CATCH_UP, n)
        } catch (e: SecurityException) {
            Log.w(TAG, "No permission to notify", e)
        }
    }
}
