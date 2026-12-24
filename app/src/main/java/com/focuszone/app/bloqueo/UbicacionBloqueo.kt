package com.focuszone.app.bloqueo

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.focuszone.app.logica.ReglasCondiciones
import com.focuszone.app.logica.ReglasCondiciones.Condicion
import com.focuszone.app.logica.ReglasCondiciones.EstadoLugar
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime
import kotlin.math.roundToInt

/**
 * Ubicacion para las reglas de "cuando bloquear".
 *
 * Se usan GEOCERCAS de Google: un circulo virtual en el mapa. Android (los
 * servicios de Google) avisa a FocusZone cuando entras o sales de el, sin que
 * la app tenga que preguntar la ubicacion a cada rato: gasta muy poca bateria.
 *
 * Permisos: "ubicacion precisa" y, para que funcione con la app cerrada,
 * "Permitir todo el tiempo". Sin ellos el lugar queda "no se sabe", y eso
 * cuenta como "dentro" (se bloquea, ver ReglasCondiciones).
 *
 * Android borra las geocercas al reiniciar el celular o apagar la ubicacion:
 * el guardian las vuelve a registrar (ver [registrarSiHaceFalta]).
 *
 * Plan B (v1.6.1): las geocercas a veces NO avisan al entrar (en Xiaomi, con
 * la app en segundo plano, pasa). Por eso, mientras algun lugar importe
 * (regla encendida y dentro de su horario), FocusZone ademas pregunta la
 * ubicacion cada pocos minutos y mide la distancia al centro
 * ([comprobarSiHaceFalta]).
 */
object UbicacionBloqueo {

    private const val TAG = "UbicacionBloqueo"

    /** Re-registrar como mucho cada este rato si hay lugares sin estado conocido. */
    private const val REINTENTO_MS = 5 * 60_000L

    /** Y siempre cada este rato, por si Android las borro sin avisar. */
    private const val RENOVACION_MS = 60 * 60_000L

    /** Cada cuanto se pregunta la ubicacion mientras algun lugar importe. */
    private const val COMPROBACION_MS = 4 * 60_000L

    /** Al abrir una app bloqueada que quedo libre por lugar: como mucho una vez por este rato. */
    private const val COMPROBACION_RAPIDA_MS = 60_000L

    @Volatile
    private var ultimoRegistroMs = 0L

    @Volatile
    private var ultimaComprobacionMs = 0L

    @Volatile
    private var comprobando = false

    /** Ultima medida: cuando, a cuantos metros de cada lugar (por id de regla) y con que precision. */
    data class Medida(val cuandoMillis: Long, val distancias: Map<Long, Int>, val precisionMetros: Int)

    private val _ultimaMedida = MutableStateFlow<Medida?>(null)
    val ultimaMedida: StateFlow<Medida?> = _ultimaMedida

    fun tienePermiso(context: Context): Boolean =
        concedido(context, Manifest.permission.ACCESS_FINE_LOCATION)

    /** Permiso para recibir avisos con la app cerrada ("Permitir todo el tiempo"). */
    fun tienePermisoSiempre(context: Context): Boolean =
        tienePermiso(context) &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                concedido(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION))

    /**
     * Registra una geocerca por cada regla encendida que tenga lugar (y quita
     * las demas). Seguro de llamar muchas veces.
     */
    @SuppressLint("MissingPermission") // se comprueba en tienePermisoSiempre()
    fun registrar(context: Context) {
        val app = context.applicationContext
        val cliente = LocationServices.getGeofencingClient(app)
        val conLugar = CondicionesBloqueo.actuales(app).filter { it.activa && it.lugar != null }
        ultimoRegistroMs = SystemClock.elapsedRealtime()
        try {
            if (conLugar.isEmpty() || !tienePermisoSiempre(app)) {
                cliente.removeGeofences(intencion(app))
                return
            }
            val geocercas = conLugar.map { c ->
                val lugar = c.lugar!!
                Geofence.Builder()
                    .setRequestId(c.id.toString())
                    .setCircularRegion(lugar.latitud, lugar.longitud, lugar.radioMetros.toFloat())
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_EXIT)
                    .build()
            }
            val solicitud = GeofencingRequest.Builder()
                // Avisar ya mismo si estas dentro O fuera: asi se sabe el estado sin esperar a moverte.
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_EXIT)
                .addGeofences(geocercas)
                .build()
            cliente.addGeofences(solicitud, intencion(app))
                .addOnFailureListener { e ->
                    // Ubicacion apagada, sin permiso...: el lugar queda "no se sabe" (= bloquea).
                    Log.w(TAG, "No se pudieron registrar las geocercas", e)
                    CondicionesBloqueo.anotarEstado(app, conLugar.map { it.id }, EstadoLugar.DESCONOCIDO)
                }
        } catch (e: Exception) {
            Log.w(TAG, "Error con las geocercas", e)
        }
    }

    /** Lo llama el guardian cada minuto: vuelve a registrar solo si hace falta. */
    fun registrarSiHaceFalta(context: Context) {
        val conLugar = CondicionesBloqueo.actuales(context).filter { it.activa && it.lugar != null }
        if (conLugar.isEmpty()) return
        val desde = SystemClock.elapsedRealtime() - ultimoRegistroMs
        val hayDesconocidos = conLugar.any {
            CondicionesBloqueo.estadoLugar(context, it.id) == EstadoLugar.DESCONOCIDO
        }
        if (ultimoRegistroMs == 0L || desde > RENOVACION_MS || (hayDesconocidos && desde > REINTENTO_MS)) {
            registrar(context)
        }
    }

    /**
     * Pregunta la ubicacion si hace rato que no se hace y algun lugar importa
     * ahora. Lo llaman el guardian (cada minuto) y el servicio de bloqueo
     * ([rapido] = true) al abrir una app que quedo libre por estar "fuera".
     * [alCambiar] se llama solo si cambio el dentro/fuera de algun lugar.
     */
    fun comprobarSiHaceFalta(context: Context, rapido: Boolean = false, alCambiar: (() -> Unit)? = null) {
        val espera = if (rapido) COMPROBACION_RAPIDA_MS else COMPROBACION_MS
        if (ultimaComprobacionMs != 0L && SystemClock.elapsedRealtime() - ultimaComprobacionMs < espera) return
        val reglas = ReglasCondiciones.lugaresQueImportan(CondicionesBloqueo.actuales(context), LocalDateTime.now())
        comprobar(context, reglas, alCambiar)
    }

    /** Boton "Comprobar ubicación ahora": todas las reglas con lugar, sin esperar. */
    fun comprobarAhora(context: Context, alTerminar: () -> Unit) {
        val reglas = ReglasCondiciones.vigentes(CondicionesBloqueo.actuales(context)).filter { it.lugar != null }
        if (!comprobar(context, reglas, alTerminar = alTerminar)) alTerminar()
    }

    /** false si no se pudo ni empezar (sin reglas, sin permiso o ya comprobando). */
    private fun comprobar(
        context: Context,
        reglas: List<Condicion>,
        alCambiar: (() -> Unit)? = null,
        alTerminar: (() -> Unit)? = null
    ): Boolean {
        val app = context.applicationContext
        if (reglas.isEmpty() || !tienePermiso(app) || comprobando) return false
        comprobando = true
        ultimaComprobacionMs = SystemClock.elapsedRealtime()
        obtenerActual(app) { ubicacion ->
            comprobando = false
            if (ubicacion == null) {
                Diagnostico.anotar("Ubicación · no se pudo leer (¿ubicación apagada o sin permiso «todo el tiempo»?)")
            } else if (aplicarMedida(app, reglas, ubicacion)) {
                alCambiar?.invoke()
            }
            alTerminar?.invoke()
        }
        return true
    }

    /** Anota dentro/fuera segun la distancia. true si cambio algun estado. */
    private fun aplicarMedida(context: Context, reglas: List<Condicion>, ubicacion: Location): Boolean {
        // Sin dato de precision: se trata como mala (solo sirve para decir "dentro").
        val precision = if (ubicacion.hasAccuracy()) ubicacion.accuracy.toDouble()
        else ReglasCondiciones.PRECISION_MAXIMA_METROS + 1.0
        val distancias = mutableMapOf<Long, Int>()
        var cambio = false
        for (c in reglas) {
            val lugar = c.lugar ?: continue
            val distancia = ReglasCondiciones.distanciaMetros(
                lugar.latitud, lugar.longitud, ubicacion.latitude, ubicacion.longitude
            )
            distancias[c.id] = distancia.roundToInt()
            val estado = ReglasCondiciones.estadoPorDistancia(distancia, precision, lugar.radioMetros)
            if (estado != null && estado != CondicionesBloqueo.estadoLugar(context, c.id)) {
                CondicionesBloqueo.anotarEstado(context, listOf(c.id), estado)
                cambio = true
            }
            Diagnostico.anotar(
                "Ubicación · ${c.nombre} · a ${distancia.roundToInt()} m (±${precision.roundToInt()} m) · " +
                    (estado?.name ?: "en el borde, sin cambios")
            )
        }
        _ultimaMedida.value = Medida(System.currentTimeMillis(), distancias, precision.roundToInt())
        return cambio
    }

    /**
     * Pide la ubicacion actual una vez (para "Usar mi ubicación actual").
     * [alTerminar] recibe null si no se pudo (sin permiso o ubicacion apagada).
     */
    @SuppressLint("MissingPermission") // se comprueba en tienePermiso()
    fun obtenerActual(context: Context, alTerminar: (Location?) -> Unit) {
        if (!tienePermiso(context)) {
            alTerminar(null)
            return
        }
        try {
            LocationServices.getFusedLocationProviderClient(context)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { alTerminar(it) }
                .addOnFailureListener { alTerminar(null) }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo leer la ubicacion", e)
            alTerminar(null)
        }
    }

    private fun intencion(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReceptorGeocerca::class.java),
        // MUTABLE: los servicios de Google le agregan los datos del aviso.
        PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
    )

    private fun concedido(context: Context, permiso: String): Boolean =
        ContextCompat.checkSelfPermission(context, permiso) == PackageManager.PERMISSION_GRANTED
}

/** Recibe "entraste" / "saliste" de un lugar y lo anota en CondicionesBloqueo. */
class ReceptorGeocerca : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val evento = GeofencingEvent.fromIntent(intent) ?: return
        if (evento.hasError()) {
            // 1000 = la ubicacion se apago: Android borro las geocercas. No se sabe donde estas.
            if (evento.errorCode == GeofenceStatusCodes.GEOFENCE_NOT_AVAILABLE) {
                CondicionesBloqueo.olvidarEstados(context)
            }
            return
        }
        val estado = when (evento.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_ENTER, Geofence.GEOFENCE_TRANSITION_DWELL -> EstadoLugar.DENTRO
            Geofence.GEOFENCE_TRANSITION_EXIT -> EstadoLugar.FUERA
            else -> return
        }
        val ids = evento.triggeringGeofences.orEmpty().mapNotNull { it.requestId.toLongOrNull() }
        CondicionesBloqueo.anotarEstado(context, ids, estado)
    }
}
