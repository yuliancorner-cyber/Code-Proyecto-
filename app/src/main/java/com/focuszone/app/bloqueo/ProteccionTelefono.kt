package com.focuszone.app.bloqueo

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Proteccion del telefono: con ella activa, Ajustes queda cerrado salvo Wi-Fi,
 * Bluetooth, datos/SIM, sonido, pantalla y bateria (ver ReglasAjustes), y no
 * se puede desinstalar FocusZone.
 *
 * La "salida" es tu clave: desde ⚙ (que pide el PIN) puedes pausarla un rato
 * o quitarla. Tambien se pausa sola un momento cuando FocusZone misma te
 * lleva a Ajustes (p. ej. para activar la accesibilidad).
 */
object ProteccionTelefono {

    private const val ARCHIVO = "bloqueo"
    private const val CLAVE_ACTIVA = "proteccion_activa"
    private const val CLAVE_PAUSA = "proteccion_pausada_hasta"

    /** Pausa manual desde ⚙. */
    const val MINUTOS_PAUSA = 15

    /** Pausa automatica cuando FocusZone abre una pantalla de Ajustes. */
    private const val MINUTOS_PASE = 3

    private var activa: MutableStateFlow<Boolean>? = null
    private var pausadaHasta: MutableStateFlow<Long>? = null

    fun observarActiva(context: Context): StateFlow<Boolean> = flujos(context).first

    /** Hora (millis) a la que termina la pausa; 0 o pasada si no hay pausa. */
    fun observarPausa(context: Context): StateFlow<Long> = flujos(context).second

    fun activa(context: Context): Boolean = flujos(context).first.value

    /**
     * true si ahora mismo hay que vigilar Ajustes: activa y sin pausa, o
     * durante el modo dormir (entonces no hay pausa ni interruptor que valga).
     * Durante un bloqueo rapido, una pausa que estuviera en marcha no cuenta.
     */
    fun vigente(context: Context, ahoraMillis: Long = System.currentTimeMillis()): Boolean {
        val (act, pausa) = flujos(context)
        return (act.value && (ahoraMillis >= pausa.value || BloqueoRapido.activo(context, ahoraMillis))) ||
            ModoDormir.configuracionBloqueada(context)
    }

    fun activar(context: Context, valor: Boolean) {
        val (act, pausa) = flujos(context)
        act.value = valor
        pausa.value = 0L
        preferencias(context).edit().putBoolean(CLAVE_ACTIVA, valor).putLong(CLAVE_PAUSA, 0L).apply()
        // Al activarla, el DNS que este puesto queda como filtro si aun no habia ninguno.
        if (valor && FiltroDns.fijado(context) == null) {
            FiltroDns.servidorActual(context)?.let { FiltroDns.fijar(context, it) }
        }
        ServicioGuardian.actualizar(context)
    }

    fun pausar(context: Context, minutos: Int = MINUTOS_PAUSA) {
        guardarPausa(context, System.currentTimeMillis() + minutos * 60_000L)
    }

    fun reanudar(context: Context) {
        guardarPausa(context, 0L)
        // Si durante la pausa se cambio el filtro de sitios, vuelve a su sitio ya.
        FiltroDns.restaurarSiHaceFalta(context)
    }

    /** FocusZone va a abrir Ajustes ella misma: deja pasar unos minutos. */
    fun permitirAjustesUnRato(context: Context) {
        if (!activa(context)) return
        val hasta = System.currentTimeMillis() + MINUTOS_PASE * 60_000L
        // Si ya habia una pausa mas larga, se respeta.
        if (hasta > flujos(context).second.value) guardarPausa(context, hasta)
    }

    private fun guardarPausa(context: Context, hasta: Long) {
        flujos(context).second.value = hasta
        preferencias(context).edit().putLong(CLAVE_PAUSA, hasta).apply()
    }

    @Synchronized
    private fun flujos(context: Context): Pair<MutableStateFlow<Boolean>, MutableStateFlow<Long>> {
        val prefs = preferencias(context)
        val a = activa ?: MutableStateFlow(prefs.getBoolean(CLAVE_ACTIVA, false)).also { activa = it }
        val p = pausadaHasta ?: MutableStateFlow(prefs.getLong(CLAVE_PAUSA, 0L)).also { pausadaHasta = it }
        return a to p
    }

    private fun preferencias(context: Context) =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
