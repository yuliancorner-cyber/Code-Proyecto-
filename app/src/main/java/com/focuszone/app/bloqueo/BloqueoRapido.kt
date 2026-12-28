package com.focuszone.app.bloqueo

import android.content.Context
import com.focuszone.app.logica.ReglasBloqueoRapido
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * El "bloqueo rapido" en marcha: hasta que hora (millis) esta bloqueado todo
 * lo marcado. Lo arranca el boton del panel de ajustes rapidos
 * (TileBloqueoRapido). No hay forma de cancelarlo: solo de alargarlo.
 * Ver ReglasBloqueoRapido.
 *
 * Mismo patron que Desbloqueo: SharedPreferences + StateFlow, porque el
 * servicio de bloqueo lo consulta en cada cambio de pantalla.
 */
object BloqueoRapido {

    private const val ARCHIVO = "bloqueo"
    private const val CLAVE_HASTA = "bloqueo_rapido_hasta"

    private var flujo: MutableStateFlow<Long>? = null

    fun observar(context: Context): StateFlow<Long> = obtenerFlujo(context)

    fun hasta(context: Context): Long = obtenerFlujo(context).value

    fun activo(context: Context, ahoraMillis: Long = System.currentTimeMillis()): Boolean =
        ReglasBloqueoRapido.activo(hasta(context), ahoraMillis)

    /** Empieza (o alarga) el bloqueo [minutos] mas. */
    fun alargar(context: Context, minutos: Int, ahoraMillis: Long = System.currentTimeMillis()) {
        val nuevo = ReglasBloqueoRapido.alargar(hasta(context), ahoraMillis, minutos)
        obtenerFlujo(context).value = nuevo
        preferencias(context).edit().putLong(CLAVE_HASTA, nuevo).apply()
        // El guardian vigila que el bloqueo siga vivo mientras dure.
        ServicioGuardian.actualizar(context)
        // Si abriste el panel encima de una app bloqueada (p. ej. Instagram), te
        // saca en cuanto se cierre, sin esperar a que cambies de pantalla.
        ServicioBloqueo.revisarAlCerrarPanel()
    }

    @Synchronized
    private fun obtenerFlujo(context: Context): MutableStateFlow<Long> =
        flujo ?: MutableStateFlow(preferencias(context).getLong(CLAVE_HASTA, 0L)).also { flujo = it }

    private fun preferencias(context: Context) =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
