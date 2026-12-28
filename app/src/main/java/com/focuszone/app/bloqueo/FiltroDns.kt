package com.focuszone.app.bloqueo

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.ConnectivityManager
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import com.focuszone.app.logica.ReglasDns

/**
 * El filtro de sitios (+18, juegos...) es el "DNS privado" de Android apuntando
 * a un servicio de filtrado como NextDNS. FocusZone no filtra nada: comprueba
 * que siga puesto, la proteccion de Ajustes impide entrar a cambiarlo y, si
 * aun asi cambia, lo devuelve a su sitio al instante.
 *
 * DNS = la "guia telefonica" de internet: traduce "sitio.com" a una direccion.
 * Si la guia se niega a dar la de un sitio prohibido, ninguna app puede abrirlo.
 *
 * Para devolverlo a su sitio, FocusZone necesita el permiso especial
 * WRITE_SECURE_SETTINGS, que solo se puede dar una vez desde el PC:
 *   adb shell pm grant com.focuszone.app android.permission.WRITE_SECURE_SETTINGS
 */
object FiltroDns {

    private const val TAG = "FiltroDns"
    private const val ARCHIVO = "bloqueo"
    private const val CLAVE_FIJADO = "dns_fijado"

    // Los dos ajustes internos de Android donde vive el DNS privado.
    private const val AJUSTE_MODO = "private_dns_mode"
    private const val AJUSTE_PROVEEDOR = "private_dns_specifier"

    /** Evita restaurar en bucle (al escribir el ajuste, Android avisa de que cambio). */
    private const val MINIMO_ENTRE_RESTAURACIONES_MS = 3_000L
    private var ultimaRestauracionMs = Long.MIN_VALUE / 2

    /** El servidor de DNS privado en uso (p. ej. "abc123.dns.nextdns.io"), o null si no hay. */
    fun servidorActual(context: Context): String? = try {
        // El DNS privado existe desde Android 9 (API 28).
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            null
        } else {
            val conexiones = context.getSystemService(ConnectivityManager::class.java)
            conexiones.activeNetwork?.let { conexiones.getLinkProperties(it)?.privateDnsServerName }
        }
    } catch (e: Exception) {
        null
    }

    /** El proveedor que elegiste como filtro (se restaura si alguien lo cambia). */
    fun fijado(context: Context): String? = preferencias(context).getString(CLAVE_FIJADO, null)

    fun fijar(context: Context, proveedor: String?) {
        preferencias(context).edit().putString(CLAVE_FIJADO, proveedor).apply()
    }

    /** true si se dio el permiso por adb y FocusZone puede devolver el DNS a su sitio. */
    fun puedeRestaurar(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /**
     * Si la proteccion esta vigente y el DNS privado ya no es el filtro fijado,
     * lo vuelve a poner. true si lo restauro.
     */
    @Synchronized
    fun restaurarSiHaceFalta(context: Context): Boolean {
        val fijado = fijado(context) ?: return false
        val resolver = context.contentResolver
        val modo = leer(context, AJUSTE_MODO)
            // Si Android no deja leer el ajuste, se deduce de la conexion.
            ?: if (servidorActual(context) != null) ReglasDns.MODO_PROVEEDOR else null
        val proveedor = leer(context, AJUSTE_PROVEEDOR) ?: servidorActual(context)
        if (!ReglasDns.hayQueRestaurar(modo, proveedor, fijado, ProteccionTelefono.vigente(context))) return false
        if (!puedeRestaurar(context)) return false

        val ahora = SystemClock.elapsedRealtime()
        if (ahora - ultimaRestauracionMs < MINIMO_ENTRE_RESTAURACIONES_MS) return false
        ultimaRestauracionMs = ahora
        return try {
            Settings.Global.putString(resolver, AJUSTE_PROVEEDOR, fijado)
            Settings.Global.putString(resolver, AJUSTE_MODO, ReglasDns.MODO_PROVEEDOR)
            Log.i(TAG, "DNS privado restaurado a $fijado")
            true
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo restaurar el DNS privado", e)
            false
        }
    }

    /**
     * Avisa en cuanto alguien toca el DNS privado y lo restaura. Devuelve el
     * vigilante para poder quitarlo (unregisterContentObserver) al terminar.
     */
    fun vigilarCambios(context: Context, manejador: Handler): ContentObserver? {
        val vigilante = object : ContentObserver(manejador) {
            override fun onChange(selfChange: Boolean) {
                restaurarSiHaceFalta(context)
            }
        }
        return try {
            listOf(AJUSTE_MODO, AJUSTE_PROVEEDOR).forEach {
                context.contentResolver.registerContentObserver(Settings.Global.getUriFor(it), false, vigilante)
            }
            vigilante
        } catch (e: Exception) {
            Log.w(TAG, "No se puede vigilar el DNS privado", e)
            null
        }
    }

    /** Abre Ajustes para configurar el DNS privado (con un pase de unos minutos). */
    fun abrirAjustes(context: Context) {
        ProteccionTelefono.permitirAjustesUnRato(context)
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun leer(context: Context, ajuste: String): String? = try {
        Settings.Global.getString(context.contentResolver, ajuste)
    } catch (e: Exception) {
        null
    }

    private fun preferencias(context: Context) =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
