package com.focuszone.app.bloqueo

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Log
import com.focuszone.app.logica.Caida
import com.focuszone.app.logica.Cierre
import com.focuszone.app.logica.MotivoCaida
import com.focuszone.app.logica.ReglasCaidas
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

/**
 * Historial de caidas del bloqueo: cuando, por que y cuanto tardo en volver.
 * Se ve en ⚙, en la tarjeta "Si el bloqueo se cae".
 *
 * Desde Android 11, el sistema apunta por que cerro cada app y la deja leer su
 * propio historial (ApplicationExitInfo). Aqui se traduce a algo entendible.
 * Si el cierre fue un error de FocusZone, se guarda ademas donde fallo.
 *
 * Todo queda en el telefono: no se envia a ningun sitio.
 */
object RegistroCaidas {

    private const val TAG = "RegistroCaidas"
    private const val ARCHIVO = "bloqueo"
    private const val CLAVE_CAIDAS = "caidas"
    private const val CLAVE_VISTO = "caidas_ultimo_cierre"
    private const val CLAVE_FALLO = "caidas_fallo"
    private const val CLAVE_FALLO_MS = "caidas_fallo_ms"

    /** Un error y el cierre que provoca se apuntan casi a la vez. */
    private const val MISMO_FALLO_MS = 30_000L
    private const val MAXIMO_LINEAS_FALLO = 3

    private var flujo: MutableStateFlow<List<Caida>>? = null

    /** Cuando se conecto el servicio (en este arranque de FocusZone). */
    private var ultimaConexion: Long? = null

    fun observar(context: Context): StateFlow<List<Caida>> = obtenerFlujo(context)

    /** Lee del registro de Android los cierres que aun no se habian apuntado. */
    fun anotarCierres(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val prefs = preferencias(context)
        val visto = prefs.getLong(CLAVE_VISTO, 0L)
        val cierres = try {
            context.getSystemService(ActivityManager::class.java)
                .getHistoricalProcessExitReasons(context.packageName, 0, 0)
                .filter { it.timestamp > visto }
                .map { Cierre(it.timestamp, it.reason, it.description.orEmpty()) }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo leer el registro de cierres", e)
            return
        }
        if (cierres.isEmpty()) return
        prefs.edit().putLong(CLAVE_VISTO, cierres.maxOf { it.momento }).apply()
        // Sin nada que bloquear, que Android cierre FocusZone es lo normal.
        if (!ServicioGuardian.hayAlgoQueProteger(context)) return
        guardar(
            context,
            ReglasCaidas.conCierres(
                caidas = obtenerFlujo(context).value,
                cierres = cierres.map { conFallo(context, it) },
                ultimoVisto = visto,
                interruptorApagado = !PermisosBloqueo.accesibilidadActiva(context),
                ultimaConexion = ultimaConexion
            )
        )
    }

    /** El guardian ve el bloqueo caido. */
    fun anotarParada(context: Context, interruptorApagado: Boolean) {
        anotarCierres(context)
        guardar(context, ReglasCaidas.conParada(obtenerFlujo(context).value, System.currentTimeMillis(), interruptorApagado))
    }

    /** El servicio de accesibilidad acaba de conectarse. */
    fun anotarConexion(context: Context, sola: Boolean) {
        anotarCierres(context)
        val ahora = System.currentTimeMillis()
        ultimaConexion = ahora
        guardar(context, ReglasCaidas.conVuelta(obtenerFlujo(context).value, ahora, sola))
    }

    /** Si FocusZone falla, apunta donde antes de que Android la cierre. */
    fun vigilarFallos(context: Context) {
        val app = context.applicationContext
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            try {
                // commit() y no apply(): hay que escribirlo ya, la app se esta cerrando.
                preferencias(app).edit()
                    .putString(CLAVE_FALLO, resumen(error))
                    .putLong(CLAVE_FALLO_MS, System.currentTimeMillis())
                    .commit()
            } catch (e: Throwable) {
                Log.e(TAG, "No se pudo apuntar el fallo", e)
            }
            anterior?.uncaughtException(hilo, error)
        }
    }

    /** "TipoDeError: mensaje | Clase.funcion:linea ..." (solo las lineas de FocusZone). */
    private fun resumen(error: Throwable): String {
        // La causa de fondo dice mas que "no se pudo arrancar el servicio".
        val origen = generateSequence(error) { it.cause }.take(10).last()
        val lineas = (origen.stackTrace.toList() + error.stackTrace)
            .filter { it.className.startsWith("com.focuszone.app") }
            .map { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
            .distinct()
            .take(MAXIMO_LINEAS_FALLO)
            .joinToString(" < ")
        val mensaje = origen.message.orEmpty().take(90)
        return ReglasCaidas.limpiar("${origen.javaClass.simpleName}: $mensaje | $lineas")
    }

    /** Si el cierre fue por un error nuestro, usa el resumen del error en vez del texto de Android. */
    private fun conFallo(context: Context, cierre: Cierre): Cierre {
        if (ReglasCaidas.motivoDe(cierre.codigo, cierre.detalle) != MotivoCaida.FALLO) return cierre
        val prefs = preferencias(context)
        val fallo = prefs.getString(CLAVE_FALLO, null) ?: return cierre
        val mismo = abs(prefs.getLong(CLAVE_FALLO_MS, 0L) - cierre.momento) < MISMO_FALLO_MS
        return if (mismo) cierre.copy(detalle = fallo) else cierre
    }

    private fun guardar(context: Context, caidas: List<Caida>) {
        val flujo = obtenerFlujo(context)
        if (flujo.value == caidas) return
        flujo.value = caidas
        preferencias(context).edit().putString(CLAVE_CAIDAS, ReglasCaidas.aTexto(caidas)).apply()
    }

    @Synchronized
    private fun obtenerFlujo(context: Context): MutableStateFlow<List<Caida>> =
        flujo ?: MutableStateFlow(ReglasCaidas.deTexto(preferencias(context).getString(CLAVE_CAIDAS, null)))
            .also { flujo = it }

    private fun preferencias(context: Context) =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
