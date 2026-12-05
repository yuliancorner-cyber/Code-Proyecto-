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
import com.focuszone.app.logica.ReglasCondiciones.EstadoLugar
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofenceStatusCodes
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource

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
 */
object UbicacionBloqueo {

    private const val TAG = "UbicacionBloqueo"

    /** Re-registrar como mucho cada este rato si hay lugares sin estado conocido. */
    private const val REINTENTO_MS = 5 * 60_000L

    /** Y siempre cada este rato, por si Android las borro sin avisar. */
    private const val RENOVACION_MS = 60 * 60_000L

    @Volatile
    private var ultimoRegistroMs = 0L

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
