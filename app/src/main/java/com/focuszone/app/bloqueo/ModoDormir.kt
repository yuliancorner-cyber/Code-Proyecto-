package com.focuszone.app.bloqueo

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.provider.AlarmClock
import android.telecom.TelecomManager
import com.focuszone.app.logica.ReglasDormir
import com.focuszone.app.logica.ReglasDormir.Config
import com.focuszone.app.logica.ReglasDormir.Fase
import com.focuszone.app.logica.ReglasDormir.Horario
import com.focuszone.app.logica.ReglasDormir.Noche
import com.focuszone.app.logica.ReglasDormir.Resumen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

/**
 * Configuracion y estado del modo dormir (ver ReglasDormir para las reglas).
 * Guardado en SharedPreferences y en memoria como StateFlow.
 *
 * Lo que pasa en cada fase lo aplican:
 *  - ServicioBloqueo: bloquear la pantalla de noche, sacarte de redes y juegos.
 *  - RevisorDormir (desde el guardian, cada minuto): avisos, gris, No
 *    molestar, premio por la mañana.
 */
object ModoDormir {

    private const val ARCHIVO = "bloqueo"
    private const val CLAVE_ACTIVO = "dormir_activo"
    private const val CLAVE_ACTIVO_DESDE = "dormir_activo_desde"
    private const val CLAVE_SEMANA_DORMIR = "dormir_semana_ini"
    private const val CLAVE_SEMANA_DESPERTAR = "dormir_semana_fin"
    private const val CLAVE_FINDE_DORMIR = "dormir_finde_ini"
    private const val CLAVE_FINDE_DESPERTAR = "dormir_finde_fin"
    private const val CLAVE_PERMITIDAS = "dormir_permitidas"
    private const val CLAVE_HISTORIAL = "dormir_historial"
    private const val PREFIJO_INTENTOS = "dormir_intentos_"
    private const val PREFIJO_CARGANDO = "dormir_cargando_"
    private const val PREFIJO_CAIDO = "dormir_caido_"

    /** Varios intentos seguidos (desbloquear, abrir, bloquear...) cuentan como uno. */
    private const val PAUSA_ENTRE_INTENTOS_MS = 2 * 60_000L

    private var config: MutableStateFlow<Config>? = null
    private var permitidas: MutableStateFlow<Set<String>>? = null
    private var historial: MutableStateFlow<List<Resumen>>? = null
    private var ultimoIntentoMs = 0L

    /** Cache de "¿es un juego?" por paquete (leerlo de Android cada vez es lento). */
    private val juegos = ConcurrentHashMap<String, Boolean>()

    // --- Configuracion -----------------------------------------------------

    fun observar(context: Context): StateFlow<Config> = flujoConfig(context)

    fun config(context: Context): Config = flujoConfig(context).value

    fun activo(context: Context): Boolean = config(context).activo

    /**
     * Guarda la configuracion. Devuelve false (y no cambia nada) si ahora no
     * se puede: durante el modo dormir o a menos de 2 h. Encenderlo se puede siempre.
     */
    fun guardar(context: Context, nueva: Config): Boolean {
        val f = flujoConfig(context)
        val antes = f.value
        val soloEncender = !antes.activo && nueva.activo
        if (!soloEncender && ReglasDormir.edicionBloqueada(antes, LocalDateTime.now())) return false
        f.value = nueva
        val editor = preferencias(context).edit()
            .putBoolean(CLAVE_ACTIVO, nueva.activo)
            .putInt(CLAVE_SEMANA_DORMIR, nueva.semana.dormirMinutos)
            .putInt(CLAVE_SEMANA_DESPERTAR, nueva.semana.despertarMinutos)
            .putInt(CLAVE_FINDE_DORMIR, nueva.finde.dormirMinutos)
            .putInt(CLAVE_FINDE_DESPERTAR, nueva.finde.despertarMinutos)
        // Desde cuando esta encendido: no se premian noches de antes.
        if (soloEncender) editor.putLong(CLAVE_ACTIVO_DESDE, System.currentTimeMillis())
        editor.apply()
        ServicioGuardian.actualizar(context)
        if (!nueva.activo) RevisorDormir.deshacerEfectos(context)
        return true
    }

    fun activoDesdeMillis(context: Context): Long = preferencias(context).getLong(CLAVE_ACTIVO_DESDE, 0L)

    // --- Fase actual --------------------------------------------------------

    fun estado(context: Context, ahora: LocalDateTime = LocalDateTime.now()): Pair<Fase, Noche?> =
        ReglasDormir.estado(config(context), ahora)

    fun fase(context: Context): Fase = estado(context).first

    /** ⚙ cerrada: durante cualquier fase del modo dormir. */
    fun configuracionBloqueada(context: Context): Boolean = fase(context) != Fase.LIBRE

    fun edicionBloqueada(context: Context): Boolean =
        ReglasDormir.edicionBloqueada(config(context), LocalDateTime.now())

    // --- Apps -------------------------------------------------------------

    fun observarPermitidas(context: Context): StateFlow<Set<String>> = flujoPermitidas(context)

    /** Marca o desmarca una app como permitida de noche (no durante el modo dormir). */
    fun alternarPermitida(context: Context, paquete: String): Boolean {
        if (edicionBloqueada(context)) return false
        val f = flujoPermitidas(context)
        f.value = if (paquete in f.value) f.value - paquete else f.value + paquete
        preferencias(context).edit().putStringSet(CLAVE_PERMITIDAS, f.value).apply()
        return true
    }

    /** true si esta app se puede usar de noche. */
    fun permitidaDeNoche(context: Context, paquete: String): Boolean =
        paquete in ReglasDormir.PERMITIDAS_SIEMPRE ||
            AppsInstaladas.esFocusZone(paquete) ||
            paquete in flujoPermitidas(context).value ||
            paquete == escritorio(context) ||
            paquete == marcador(context) ||
            paquete == reloj(context)

    /** Redes, juegos y tus apps bloqueadas: lo que se cierra en la transicion y por la mañana. */
    fun esRedOJuego(context: Context, paquete: String): Boolean =
        !AppsInstaladas.protegida(paquete) && (
            paquete in ReglasDormir.REDES ||
                AppsBloqueadas.contiene(context, paquete) ||
                esJuego(context, paquete)
            )

    private fun esJuego(context: Context, paquete: String): Boolean = juegos.getOrPut(paquete) {
        try {
            @Suppress("DEPRECATION")
            val info = context.packageManager.getApplicationInfo(paquete, 0)
            AppsInstaladas.esJuego(info)
        } catch (e: PackageManager.NameNotFoundException) {
            false
        }
    }

    // Las apps "de sistema" que dependen del telefono: escritorio, marcador y reloj predeterminados.
    @Volatile private var escritorioCache: String? = null
    @Volatile private var relojCache: String? = null

    private fun escritorio(context: Context): String? = escritorioCache ?: run {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        context.packageManager.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.also { escritorioCache = it }
    }

    private fun reloj(context: Context): String? = relojCache ?: run {
        context.packageManager.resolveActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName?.also { relojCache = it }
    }

    private fun marcador(context: Context): String? = try {
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage
    } catch (e: Exception) {
        null
    }

    // --- Lo que pasa en cada noche ----------------------------------------------

    /** Intentaste usar el telefono de noche (lo anota ServicioBloqueo). */
    fun anotarIntento(context: Context, noche: Noche, ahoraMs: Long) {
        if (ahoraMs - ultimoIntentoMs < PAUSA_ENTRE_INTENTOS_MS) return
        ultimoIntentoMs = ahoraMs
        val clave = PREFIJO_INTENTOS + noche.dia
        val prefs = preferencias(context)
        prefs.edit().putInt(clave, prefs.getInt(clave, 0) + 1).apply()
    }

    fun intentos(context: Context, dia: LocalDate): Int = preferencias(context).getInt(PREFIJO_INTENTOS + dia, 0)

    fun marcarCargando(context: Context, dia: LocalDate) {
        preferencias(context).edit().putBoolean(PREFIJO_CARGANDO + dia, true).apply()
    }

    fun cargando(context: Context, dia: LocalDate): Boolean = preferencias(context).getBoolean(PREFIJO_CARGANDO + dia, false)

    /** El bloqueo estuvo caido en algun momento de esa noche: sin premio de noche limpia. */
    fun marcarCaido(context: Context, dia: LocalDate) {
        preferencias(context).edit().putBoolean(PREFIJO_CAIDO + dia, true).apply()
    }

    fun caido(context: Context, dia: LocalDate): Boolean = preferencias(context).getBoolean(PREFIJO_CAIDO + dia, false)

    // --- Historial y premio -----------------------------------------------------

    fun observarHistorial(context: Context): StateFlow<List<Resumen>> = flujoHistorial(context)

    fun yaPremiada(context: Context, dia: LocalDate): Boolean = flujoHistorial(context).value.any { it.dia == dia }

    /** Anota el resumen de la noche (y su premio, que se suma al saldo de [Resumen.fechaPremio]). */
    fun registrarNoche(context: Context, resumen: Resumen) {
        val f = flujoHistorial(context)
        f.value = ReglasDormir.agregarAlHistorial(f.value, resumen)
        val editor = preferencias(context).edit().putString(CLAVE_HISTORIAL, ReglasDormir.codificarHistorial(f.value))
        // Limpieza: los contadores de esa noche ya no hacen falta.
        listOf(PREFIJO_INTENTOS, PREFIJO_CARGANDO, PREFIJO_CAIDO).forEach { editor.remove(it + resumen.dia) }
        editor.apply()
    }

    // --- Almacenamiento -----------------------------------------------------------

    @Synchronized
    private fun flujoConfig(context: Context): MutableStateFlow<Config> = config ?: run {
        val p = preferencias(context)
        val d = ReglasDormir.CONFIG_POR_DEFECTO
        MutableStateFlow(
            Config(
                activo = p.getBoolean(CLAVE_ACTIVO, d.activo),
                semana = Horario(
                    p.getInt(CLAVE_SEMANA_DORMIR, d.semana.dormirMinutos),
                    p.getInt(CLAVE_SEMANA_DESPERTAR, d.semana.despertarMinutos)
                ),
                finde = Horario(
                    p.getInt(CLAVE_FINDE_DORMIR, d.finde.dormirMinutos),
                    p.getInt(CLAVE_FINDE_DESPERTAR, d.finde.despertarMinutos)
                )
            )
        ).also { config = it }
    }

    @Synchronized
    private fun flujoPermitidas(context: Context): MutableStateFlow<Set<String>> = permitidas
        ?: MutableStateFlow(preferencias(context).getStringSet(CLAVE_PERMITIDAS, null)?.toSet() ?: emptySet())
            .also { permitidas = it }

    @Synchronized
    private fun flujoHistorial(context: Context): MutableStateFlow<List<Resumen>> = historial
        ?: MutableStateFlow(ReglasDormir.decodificarHistorial(preferencias(context).getString(CLAVE_HISTORIAL, null)))
            .also { historial = it }

    private fun preferencias(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
