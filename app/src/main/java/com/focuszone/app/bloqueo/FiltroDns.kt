package com.focuszone.app.bloqueo

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.provider.Settings

/**
 * El filtro de sitios (+18, juegos...) es el "DNS privado" de Android apuntando
 * a un servicio de filtrado como NextDNS. FocusZone no filtra nada: solo
 * comprueba que siga puesto, y la proteccion de Ajustes impide quitarlo.
 *
 * DNS = la "guia telefonica" de internet: traduce "sitio.com" a una direccion.
 * Si la guia se niega a dar la de un sitio prohibido, ninguna app puede abrirlo.
 */
object FiltroDns {

    /** El servidor de DNS privado en uso (p. ej. "abc123.dns.nextdns.io"), o null si no hay. */
    fun servidorActual(context: Context): String? = try {
        val conexiones = context.getSystemService(ConnectivityManager::class.java)
        val red = conexiones.activeNetwork
        red?.let { conexiones.getLinkProperties(it)?.privateDnsServerName }
    } catch (e: Exception) {
        null
    }

    /** Abre Ajustes para configurar el DNS privado (con un pase de unos minutos). */
    fun abrirAjustes(context: Context) {
        ProteccionTelefono.permitirAjustesUnRato(context)
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
