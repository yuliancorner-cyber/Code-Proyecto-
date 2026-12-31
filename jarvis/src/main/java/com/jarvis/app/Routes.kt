package com.jarvis.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.jarvis.app.logic.CatchUpLogic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Pantallas que se abren desde fuera de la app (al tocar una notificacion).
 * MainActivity deja aqui el pedido y JarvisRoot abre la pantalla.
 */
object Routes {

    const val EXTRA_OPEN = "com.jarvis.app.open"
    const val EXTRA_SINCE = "com.jarvis.app.since"
    const val OPEN_CATCH_UP = "catchup"

    sealed interface Route {
        /** "Catch up": los chats que esperan respuesta desde [since]. */
        data class CatchUp(val since: Long) : Route
    }

    private val state = MutableStateFlow<Route?>(null)
    val pending: StateFlow<Route?> = state

    /** Lee el pedido de un Intent (al abrir la app o si ya estaba abierta). */
    fun handle(intent: Intent?) {
        if (intent?.getStringExtra(EXTRA_OPEN) == OPEN_CATCH_UP) {
            val since = intent.getLongExtra(EXTRA_SINCE, System.currentTimeMillis() - CatchUpLogic.RECENT_MS)
            state.value = Route.CatchUp(since)
            // Que no se repita al girar la pantalla o volver a la app.
            intent.removeExtra(EXTRA_OPEN)
        }
    }

    fun consume() {
        state.value = null
    }

    /** Al tocar el aviso de "Catch up". */
    fun catchUpIntent(context: Context, since: Long): PendingIntent =
        PendingIntent.getActivity(
            context, 9,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN, OPEN_CATCH_UP)
                .putExtra(EXTRA_SINCE, since)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
