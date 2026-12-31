package com.jarvis.app.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.jarvis.app.MainActivity
import com.jarvis.app.R

/** Canales de notificacion y utilidades comunes. */
object Notifications {
    const val CHANNEL_ALARM = "alarm"
    const val CHANNEL_REMINDERS = "reminders"
    const val CHANNEL_CHECKINS = "checkins"
    const val CHANNEL_WAKE = "wake"
    const val CHANNEL_VOICE = "voice"
    const val CHANNEL_CATCH_UP = "catchup"

    /** Id fijo de la notificacion de la alarma (solo hay una a la vez). */
    const val ID_ALARM = 1
    const val ID_MISSED_ALARM = 2
    const val ID_CHECKIN = 3
    const val ID_WAKE = 4
    const val ID_WAKE_RESTART = 5
    const val ID_VOICE_REPLY = 6
    const val ID_VOICE_WINDOW = 7
    const val ID_WAKE_BLOCKED = 8
    const val ID_CATCH_UP = 9

    /** Color de acento de las notificaciones (cian). */
    const val ACCENT = 0xFF00E5FF.toInt()

    /**
     * Un "canal" agrupa notificaciones del mismo tipo; el usuario puede
     * silenciar cada canal por separado en Ajustes. Crearlos dos veces no
     * hace nada, asi que se llama en cada arranque.
     */
    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)

        val alarm = NotificationChannel(
            CHANNEL_ALARM,
            context.getString(R.string.channel_alarm),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_alarm_desc)
            // El sonido y la vibracion los pone el servicio de la alarma.
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }

        val reminders = NotificationChannel(
            CHANNEL_REMINDERS,
            context.getString(R.string.channel_reminders),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_reminders_desc)
            enableVibration(true)
        }

        val checkIns = NotificationChannel(
            CHANNEL_CHECKINS,
            context.getString(R.string.channel_checkins),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_checkins_desc)
            enableVibration(true)
        }

        manager.createNotificationChannel(alarm)
        manager.createNotificationChannel(reminders)
        manager.createNotificationChannel(checkIns)

        // "Hey Jarvis": la notificacion fija mientras escucha. Silenciosa.
        val wake = NotificationChannel(
            CHANNEL_WAKE,
            context.getString(R.string.channel_wake),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_wake_desc)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(wake)

        // "Hey Jarvis" con el celular bloqueado: abre la ventana de voz encima
        // del bloqueo (como la alarma). Sin sonido: ya suena el bip.
        val voice = NotificationChannel(
            CHANNEL_VOICE,
            context.getString(R.string.channel_voice),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_voice_desc)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(voice)

        // "Catch up": al terminar un evento, quien te escribio mientras tanto.
        val catchUp = NotificationChannel(
            CHANNEL_CATCH_UP,
            context.getString(R.string.channel_catchup),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_catchup_desc)
        }
        manager.createNotificationChannel(catchUp)
    }

    fun enabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Al tocar una notificacion se abre la app. */
    fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
