package com.focuszone.app.bloqueo

import android.content.Context
import androidx.annotation.StringRes
import com.focuszone.app.R
import com.focuszone.app.logica.ReglasCondiciones
import com.focuszone.app.logica.Subventana
import com.focuszone.app.sesion.SesionActual
import java.time.LocalDateTime

/**
 * Responde "¿que esta bloqueado AHORA?" juntando todas las piezas:
 *  - la lista general de apps y secciones (AppsBloqueadas, SeccionesBloqueadas),
 *  - las listas propias de cada regla de horario/lugar (CondicionesBloqueo),
 *  - la sesion de estudio y el bloqueo rapido, que bloquean TODO lo marcado
 *    en cualquier lista ("modo estricto").
 *
 * El modo dormir va aparte (ModoDormir), y el saldo/desbloqueo lo decide el
 * servicio de bloqueo despues de preguntar aqui.
 */
object BloqueoActual {

    /** Sesion de estudio o bloqueo rapido en marcha: todo lo marcado, sin saldo que valga. */
    fun estricto(context: Context): Boolean = SesionActual.bloqueoActivo || BloqueoRapido.activo(context)

    /**
     * Por que ⚙ esta cerrada ahora (id del texto), o null si se puede abrir.
     * Durante el bloqueo rapido tambien: si no, desmarcar las apps seria una
     * forma de cancelarlo.
     */
    @StringRes
    fun motivoConfigCerrada(context: Context): Int? = when {
        ModoDormir.configuracionBloqueada(context) -> R.string.dormir_config_cerrada
        BloqueoRapido.activo(context) -> R.string.rapido_config_cerrada
        else -> null
    }

    /** Todas las apps marcadas en alguna lista (general o de una regla encendida). */
    fun todasLasApps(context: Context): Set<String> =
        ReglasCondiciones.todas(CondicionesBloqueo.actuales(context), AppsBloqueadas.observar(context).value) { it.apps }

    fun todasLasSecciones(context: Context): Set<Subventana> =
        ReglasCondiciones.todas(CondicionesBloqueo.actuales(context), SeccionesBloqueadas.actuales(context)) { it.secciones }

    fun hayAlgoMarcado(context: Context): Boolean =
        todasLasApps(context).isNotEmpty() || todasLasSecciones(context).isNotEmpty()

    /** true si [paquete] esta en alguna lista: solo esas apps se vigilan enteras. */
    fun vigila(context: Context, paquete: String): Boolean = paquete in todasLasApps(context)

    /** Apps que tocan ahora: en modo estricto todas; si no, las de las reglas que se cumplen. */
    fun appsAhora(context: Context): Set<String> =
        if (estricto(context)) {
            todasLasApps(context)
        } else {
            ReglasCondiciones.listaVigenteApps(
                CondicionesBloqueo.actuales(context), LocalDateTime.now(),
                { CondicionesBloqueo.estadoLugar(context, it) }, AppsBloqueadas.observar(context).value
            )
        }

    fun seccionesAhora(context: Context): Set<Subventana> =
        if (estricto(context)) {
            todasLasSecciones(context)
        } else {
            ReglasCondiciones.listaVigenteSecciones(
                CondicionesBloqueo.actuales(context), LocalDateTime.now(),
                { CondicionesBloqueo.estadoLugar(context, it) }, SeccionesBloqueadas.actuales(context)
            )
        }

    /** ¿Toca bloquear ahora la app entera ([seccion] = null) o esa seccion? (antes del saldo) */
    fun bloqueadaAhora(context: Context, paquete: String, seccion: Subventana?): Boolean =
        if (seccion == null) paquete in appsAhora(context) else seccion in seccionesAhora(context)
}
