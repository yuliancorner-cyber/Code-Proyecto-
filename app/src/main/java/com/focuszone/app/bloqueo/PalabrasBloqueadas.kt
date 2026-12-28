package com.focuszone.app.bloqueo

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import com.focuszone.app.logica.ReglasPalabras
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Tu lista de palabras bloqueadas en el navegador (ver ReglasPalabras).
 * Empieza con "shorts", "reels" y "tiktok". SharedPreferences + StateFlow,
 * como las apps bloqueadas.
 *
 * Funciona mientras la proteccion del telefono este vigente (encendida y sin
 * pausa), igual que el bloqueo de Ajustes.
 */
object PalabrasBloqueadas {

    private const val ARCHIVO = "bloqueo"
    private const val CLAVE = "palabras_bloqueadas"

    private var flujo: MutableStateFlow<Set<String>>? = null

    @Volatile
    private var navegadores: Set<String>? = null

    fun observar(context: Context): StateFlow<Set<String>> = obtenerFlujo(context)

    fun actuales(context: Context): Set<String> = obtenerFlujo(context).value

    /** true si ahora hay que mirar la barra de direcciones. */
    fun vigentes(context: Context): Boolean =
        actuales(context).isNotEmpty() && ProteccionTelefono.vigente(context)

    /** Agrega la palabra. false si no vale (ver ReglasPalabras.normalizar) o ya estaba. */
    fun agregar(context: Context, palabra: String): Boolean {
        val limpia = ReglasPalabras.normalizar(palabra) ?: return false
        val f = obtenerFlujo(context)
        if (limpia in f.value) return false
        guardar(context, f.value + limpia)
        return true
    }

    fun quitar(context: Context, palabra: String) {
        guardar(context, obtenerFlujo(context).value - palabra)
    }

    /**
     * true si [paquete] es un navegador: los conocidos y los que Android dice
     * que abren paginas web. La lista se calcula una vez y se recuerda.
     */
    fun esNavegador(context: Context, paquete: String): Boolean {
        val conocidos = navegadores ?: calcularNavegadores(context).also { navegadores = it }
        return paquete in conocidos
    }

    /** Al instalar o quitar apps: se recalcula la proxima vez. */
    fun olvidarNavegadores() {
        navegadores = null
    }

    private fun calcularNavegadores(context: Context): Set<String> {
        val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")).addCategory(Intent.CATEGORY_BROWSABLE)
        val queAbrenWeb = try {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(web, PackageManager.MATCH_ALL)
                .mapNotNull { it.activityInfo?.packageName }
        } catch (e: Exception) {
            emptyList()
        }
        // Sin FocusZone ni apps protegidas (p. ej. si el telefono abre webs con Ajustes).
        return (ReglasPalabras.NAVEGADORES + queAbrenWeb).filterNot { AppsInstaladas.protegida(it) }.toSet()
    }

    private fun guardar(context: Context, nuevo: Set<String>) {
        obtenerFlujo(context).value = nuevo
        preferencias(context).edit().putStringSet(CLAVE, nuevo).apply()
    }

    @Synchronized
    private fun obtenerFlujo(context: Context): MutableStateFlow<Set<String>> =
        flujo ?: MutableStateFlow(
            // Primera vez: la lista de ejemplo. Si la vacias a mano, se queda vacia.
            preferencias(context).getStringSet(CLAVE, null)?.toSet() ?: ReglasPalabras.POR_DEFECTO
        ).also { flujo = it }

    private fun preferencias(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
