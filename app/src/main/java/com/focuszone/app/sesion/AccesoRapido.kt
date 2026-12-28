package com.focuszone.app.sesion

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Puente entre el boton "Sesión de estudio" del panel de ajustes rapidos
 * (TileSesion) y la pantalla de inicio: el boton deja aqui el pedido y abre
 * FocusZone; la pantalla de inicio lo ve y arranca la sesion sola.
 *
 * Tambien recuerda la ultima meta elegida, para que la sesion pedida desde
 * el panel use la misma que la ultima vez.
 */
object AccesoRapido {

    /** Un pedido mas viejo que esto ya no cuenta (p. ej. si habia otra sesion en marcha). */
    private const val VALIDEZ_PEDIDO_MS = 15_000L

    private const val ARCHIVO = "sesion"
    private const val CLAVE_META = "ultima_meta_min"

    /** Momento (reloj desde el arranque) del ultimo pedido; 0 si no hay. */
    private val _pedidoSesion = MutableStateFlow(0L)
    val pedidoSesion: StateFlow<Long> = _pedidoSesion.asStateFlow()

    fun pedirSesion() {
        _pedidoSesion.value = SystemClock.elapsedRealtime()
    }

    /** true (y lo borra) si hay un pedido reciente sin atender. */
    fun tomarPedido(): Boolean {
        val momento = _pedidoSesion.value
        _pedidoSesion.value = 0L
        return momento != 0L && SystemClock.elapsedRealtime() - momento < VALIDEZ_PEDIDO_MS
    }

    fun ultimaMeta(context: Context, porDefecto: Int): Int =
        preferencias(context).getInt(CLAVE_META, porDefecto)

    fun guardarMeta(context: Context, metaMin: Int) {
        preferencias(context).edit().putInt(CLAVE_META, metaMin).apply()
    }

    private fun preferencias(context: Context) =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
