package com.focuszone.app.bloqueo

import android.content.Context
import android.content.SharedPreferences
import com.focuszone.app.logica.ReglasCondiciones
import com.focuszone.app.logica.ReglasCondiciones.Condicion
import com.focuszone.app.logica.ReglasCondiciones.EstadoLugar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime

/**
 * Las reglas de "cuando bloquear" (horario y/o lugar) y lo que se sabe de si
 * estas dentro de cada lugar. Guardadas en SharedPreferences y en memoria
 * como StateFlow, igual que las apps bloqueadas. Ver ReglasCondiciones.
 */
object CondicionesBloqueo {

    private const val ARCHIVO = "bloqueo"
    private const val CLAVE_REGLAS = "condiciones"
    private const val PREFIJO_ESTADO = "lugar_estado_"

    private var reglas: MutableStateFlow<List<Condicion>>? = null
    private var estados: MutableStateFlow<Map<Long, EstadoLugar>>? = null

    fun observar(context: Context): StateFlow<List<Condicion>> = flujoReglas(context)

    fun actuales(context: Context): List<Condicion> = flujoReglas(context).value

    /** Dentro/fuera de cada lugar, por id de regla (lo actualizan las geocercas). */
    fun observarEstados(context: Context): StateFlow<Map<Long, EstadoLugar>> = flujoEstados(context)

    fun estadoLugar(context: Context, id: Long): EstadoLugar =
        flujoEstados(context).value[id] ?: EstadoLugar.DESCONOCIDO

    /**
     * true si el bloqueo de apps y secciones debe funcionar ahora mismo.
     * Barato: el servicio de bloqueo lo consulta cada vez que mira la pantalla.
     */
    fun bloqueoVigente(context: Context): Boolean =
        ReglasCondiciones.bloqueoVigente(actuales(context), LocalDateTime.now()) { estadoLugar(context, it) }

    /** true si hay alguna regla encendida (si no, el bloqueo es "siempre"). */
    fun hayReglas(context: Context): Boolean = ReglasCondiciones.vigentes(actuales(context)).isNotEmpty()

    /** Agrega la regla o reemplaza la que tenga su mismo id. */
    fun guardar(context: Context, condicion: Condicion) {
        val f = flujoReglas(context)
        val anterior = f.value.firstOrNull { it.id == condicion.id }
        f.value = if (anterior != null) f.value.map { if (it.id == condicion.id) condicion else it } else f.value + condicion
        persistir(context)
        // Si cambio el lugar, lo que sabiamos de el ya no vale.
        if (anterior?.lugar != condicion.lugar) olvidarEstado(context, condicion.id)
        UbicacionBloqueo.registrar(context)
        // Una regla con lista propia puede ser lo unico marcado: el guardian debe vigilar.
        ServicioGuardian.actualizar(context)
    }

    fun eliminar(context: Context, id: Long) {
        val f = flujoReglas(context)
        f.value = f.value.filterNot { it.id == id }
        persistir(context)
        olvidarEstado(context, id)
        UbicacionBloqueo.registrar(context)
        ServicioGuardian.actualizar(context)
    }

    fun alternar(context: Context, id: Long) {
        val actual = actuales(context).firstOrNull { it.id == id } ?: return
        guardar(context, actual.copy(activa = !actual.activa))
    }

    /** Lo anota el receptor de geocercas al entrar o salir de un lugar. */
    fun anotarEstado(context: Context, ids: Collection<Long>, estado: EstadoLugar) {
        if (ids.isEmpty()) return
        val f = flujoEstados(context)
        f.value = f.value + ids.associateWith { estado }
        val editor = preferencias(context).edit()
        ids.forEach { editor.putString(PREFIJO_ESTADO + it, estado.name) }
        editor.apply()
    }

    /** Todos los lugares a "no se sabe" (p. ej. tras reiniciar el celular). */
    fun olvidarEstados(context: Context) {
        anotarEstado(context, actuales(context).filter { it.lugar != null }.map { it.id }, EstadoLugar.DESCONOCIDO)
    }

    private fun olvidarEstado(context: Context, id: Long) {
        flujoEstados(context).value = flujoEstados(context).value - id
        preferencias(context).edit().remove(PREFIJO_ESTADO + id).apply()
    }

    private fun persistir(context: Context) {
        preferencias(context).edit()
            .putString(CLAVE_REGLAS, ReglasCondiciones.codificar(flujoReglas(context).value))
            .apply()
    }

    @Synchronized
    private fun flujoReglas(context: Context): MutableStateFlow<List<Condicion>> =
        reglas ?: MutableStateFlow(
            ReglasCondiciones.decodificar(preferencias(context).getString(CLAVE_REGLAS, null))
        ).also { reglas = it }

    @Synchronized
    private fun flujoEstados(context: Context): MutableStateFlow<Map<Long, EstadoLugar>> =
        estados ?: MutableStateFlow(leerEstados(context)).also { estados = it }

    private fun leerEstados(context: Context): Map<Long, EstadoLugar> {
        val prefs = preferencias(context)
        return flujoReglas(context).value.mapNotNull { c ->
            val guardado = prefs.getString(PREFIJO_ESTADO + c.id, null) ?: return@mapNotNull null
            val estado = EstadoLugar.entries.firstOrNull { it.name == guardado } ?: return@mapNotNull null
            c.id to estado
        }.toMap()
    }

    private fun preferencias(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
