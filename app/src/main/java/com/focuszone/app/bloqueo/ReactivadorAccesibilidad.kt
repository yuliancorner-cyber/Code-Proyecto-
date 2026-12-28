package com.focuszone.app.bloqueo

import android.content.ComponentName
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.focuszone.app.logica.ReglasGuardian
import com.focuszone.app.logica.ReglasReactivacion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Vuelve a encender el servicio de accesibilidad cuando el sistema lo apaga.
 *
 * Normalmente eso solo se puede hacer a mano en Ajustes. FocusZone puede
 * hacerlo sola si le diste, una vez y desde el PC, el permiso especial
 * WRITE_SECURE_SETTINGS (el mismo que usa FiltroDns):
 *   adb shell pm grant com.focuszone.app android.permission.WRITE_SECURE_SETTINGS
 *
 * LIMITE: si algo fuerza el cierre de FocusZone, Android no la deja hacer nada
 * hasta que se vuelva a abrir. En cuanto arranca, lo primero que hace es esto.
 *
 * Cuando y como, en ReglasReactivacion. Todo corre en el hilo principal.
 */
object ReactivadorAccesibilidad {

    private const val TAG = "Reactivador"
    private const val ARCHIVO = "bloqueo"
    private const val CLAVE_ACTIVADO = "reactivar_accesibilidad"

    private val manejador = Handler(Looper.getMainLooper())
    private var flujo: MutableStateFlow<Boolean>? = null

    private var caidoDesdeMs: Long? = null
    private var funcionaDesdeMs: Long? = null
    private var ultimoIntentoMs: Long? = null
    private var intentos = 0

    /** true entre que FocusZone apaga el interruptor y lo vuelve a encender: no es otra caida. */
    private var reiniciando = false

    /** true si el ultimo cambio del interruptor lo hizo FocusZone (para el historial). */
    private var reactivando = false

    /** El interruptor "Reactivar sola" de la configuracion (encendido de fabrica). */
    fun observar(context: Context): StateFlow<Boolean> = obtenerFlujo(context)

    fun activar(context: Context, valor: Boolean) {
        obtenerFlujo(context).value = valor
        preferencias(context).edit().putBoolean(CLAVE_ACTIVADO, valor).apply()
    }

    /** true si se dio el permiso desde el PC. */
    fun tienePermiso(context: Context): Boolean = FiltroDns.puedeRestaurar(context)

    private fun puede(context: Context): Boolean = obtenerFlujo(context).value && tienePermiso(context)

    /**
     * Nada mas arrancar FocusZone (la abriste, un aviso, un boton del panel...):
     * si el interruptor esta apagado, encenderlo sin esperar.
     */
    fun alArrancar(context: Context) {
        if (!ServicioGuardian.hayAlgoQueProteger(context) || PermisosBloqueo.accesibilidadActiva(context)) return
        revisar(context, ReglasGuardian.Estado.DESACTIVADO)
    }

    /** Lo llama el guardian cada poco con el [estado] del bloqueo. */
    fun revisar(context: Context, estado: ReglasGuardian.Estado) {
        if (reiniciando) return
        val app = context.applicationContext
        val ahora = SystemClock.elapsedRealtime()
        if (estado == ReglasGuardian.Estado.FUNCIONANDO || estado == ReglasGuardian.Estado.SIN_APPS) {
            caidoDesdeMs = null
            val desde = funcionaDesdeMs ?: ahora.also { funcionaDesdeMs = it }
            if (ahora - desde >= ReglasReactivacion.ESTABLE_MS) intentos = 0
            return
        }
        funcionaDesdeMs = null
        val caidoDesde = caidoDesdeMs ?: ahora.also { caidoDesdeMs = it }
        // Al arrancar es normal que tarde unos segundos en conectarse: eso no se apunta.
        if (estado == ReglasGuardian.Estado.DESACTIVADO || ahora - caidoDesde >= ReglasReactivacion.GRACIA_DETENIDO_MS) {
            RegistroCaidas.anotarParada(app, interruptorApagado = estado == ReglasGuardian.Estado.DESACTIVADO)
        }
        if (!puede(app)) return
        val accion = ReglasReactivacion.decidir(estado, ahora - caidoDesde, intentos, ultimoIntentoMs?.let { ahora - it })
        if (accion == ReglasReactivacion.Accion.NADA) return
        intentos++
        ultimoIntentoMs = ahora
        reactivando = true
        Log.i(TAG, "Bloqueo caido ($estado): $accion, intento $intentos")
        if (accion == ReglasReactivacion.Accion.REINICIAR) {
            reiniciando = true
            escribir(app) { ReglasReactivacion.quitar(it, nuestroServicio(app)) }
            manejador.postDelayed({
                reiniciando = false
                encender(app)
            }, ReglasReactivacion.PAUSA_APAGAR_ENCENDER_MS)
        } else {
            encender(app)
        }
    }

    /** El servicio acaba de conectarse: true si fue gracias a FocusZone. */
    fun tomarReactivacion(): Boolean = reactivando.also { reactivando = false }

    /** Avisa ([alCambiar]) en cuanto alguien toca los interruptores de accesibilidad. */
    fun vigilarCambios(context: Context, alCambiar: () -> Unit): ContentObserver {
        val vigilante = object : ContentObserver(manejador) {
            override fun onChange(selfChange: Boolean) = alCambiar()
        }
        context.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES), false, vigilante
        )
        return vigilante
    }

    private fun encender(app: Context) {
        escribir(app) { ReglasReactivacion.agregar(it, nuestroServicio(app)) }
        try {
            // El interruptor general de accesibilidad: sin el, la lista no cuenta.
            Settings.Secure.putInt(app.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo encender la accesibilidad", e)
        }
    }

    /** Cambia la lista de servicios encendidos (se lee justo antes: puede haber de otras apps). */
    private fun escribir(app: Context, cambio: (String?) -> String) {
        try {
            val resolver = app.contentResolver
            val lista = Settings.Secure.getString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            val nueva = cambio(lista)
            if (nueva != lista.orEmpty()) {
                Settings.Secure.putString(resolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, nueva)
            }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo cambiar la lista de accesibilidad", e)
        }
    }

    private fun nuestroServicio(context: Context): String =
        ComponentName(context, ServicioBloqueo::class.java).flattenToString()

    @Synchronized
    private fun obtenerFlujo(context: Context): MutableStateFlow<Boolean> =
        flujo ?: MutableStateFlow(preferencias(context).getBoolean(CLAVE_ACTIVADO, true)).also { flujo = it }

    private fun preferencias(context: Context) =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
