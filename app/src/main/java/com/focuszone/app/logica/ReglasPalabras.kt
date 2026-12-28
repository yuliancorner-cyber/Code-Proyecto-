package com.focuszone.app.logica

import java.net.URLDecoder

/**
 * Palabras bloqueadas en el navegador: si la direccion de la pagina que
 * tienes abierta contiene una de ellas (p. ej. "youtube.com/shorts/..."),
 * FocusZone vuelve atras. Funciona siempre que la proteccion del telefono
 * este encendida, como el filtro de sitios.
 *
 * El filtro DNS bloquea sitios enteros; esto bloquea PARTES de un sitio
 * (YouTube si, Shorts no) y busquedas ("google.com/search?q=tiktok").
 *
 * Solo se mira la barra de direcciones, y solo cuando NO la estas
 * escribiendo: nunca lo que tecleas ni el contenido de las paginas.
 *
 * Sin nada de Android: probado en ReglasPalabrasTest.
 */
object ReglasPalabras {

    val POR_DEFECTO = setOf("shorts", "reels", "tiktok")

    const val LARGO_MINIMO = 3
    const val LARGO_MAXIMO = 40

    /**
     * Navegadores conocidos. Ademas, el servicio suma los que Android diga
     * que abren paginas web (por si usas otro).
     */
    val NAVEGADORES = setOf(
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev",
        "com.brave.browser", "com.microsoft.emmx", "org.mozilla.firefox",
        "org.mozilla.firefox_beta", "org.mozilla.focus", "com.opera.browser",
        "com.opera.mini.native", "com.sec.android.app.sbrowser",
        "com.duckduckgo.mobile.android", "com.vivaldi.browser",
        "com.mi.globalbrowser", "com.android.browser", "com.kiwibrowser.browser"
    )

    /**
     * Nombres internos de la barra de direcciones (sin el paquete). Exactos
     * los de los navegadores conocidos; para otros, partes tipicas del nombre.
     */
    private val IDS_BARRA = setOf(
        "url_bar", "url", "url_field", "url_edittext", "mozac_browser_toolbar_url_view",
        "location_bar_edit_text", "omnibarTextInput", "search_box_text", "title_bar_url"
    )
    private val PARTES_ID_BARRA = listOf("url", "omnibar", "address", "location_bar")

    /** true si el elemento con este id (corto) parece la barra de direcciones. */
    fun esBarraDeDirecciones(idCorto: String): Boolean =
        idCorto in IDS_BARRA || PARTES_ID_BARRA.any { it in idCorto.lowercase() }

    /**
     * Limpia una palabra que escribes para la lista: minusculas, sin espacios
     * a los lados. null si no vale (muy corta, muy larga o con espacios).
     */
    fun normalizar(palabra: String): String? {
        val limpia = palabra.trim().lowercase()
        return limpia.takeIf { it.length in LARGO_MINIMO..LARGO_MAXIMO && it.none(Char::isWhitespace) }
    }

    /**
     * La primera palabra de [palabras] que aparece en [direccion], o null.
     * Se mira tambien la direccion "decodificada" (%20 -> espacio, etc.).
     */
    fun encontrar(direccion: String, palabras: Set<String>): String? {
        if (direccion.isBlank() || palabras.isEmpty()) return null
        val cruda = direccion.lowercase()
        val legible = decodificar(cruda)
        return palabras.sorted().firstOrNull { it in cruda || it in legible }
    }

    private fun decodificar(texto: String): String = try {
        URLDecoder.decode(texto, "UTF-8")
    } catch (e: IllegalArgumentException) {
        // Un "%" suelto: se deja como estaba.
        texto
    }
}
