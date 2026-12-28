package com.focuszone.app.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasPalabrasTest {

    private val palabras = ReglasPalabras.POR_DEFECTO

    @Test
    fun bloqueaShortsDeYouTubePeroNoYouTube() {
        assertEquals("shorts", ReglasPalabras.encontrar("youtube.com/shorts/abc123", palabras))
        assertNull(ReglasPalabras.encontrar("youtube.com/watch?v=abc123", palabras))
    }

    @Test
    fun bloqueaBusquedasYMayusculas() {
        assertEquals("tiktok", ReglasPalabras.encontrar("https://www.google.com/search?q=TikTok+videos", palabras))
        assertEquals("reels", ReglasPalabras.encontrar("instagram.com/Reels/", palabras))
    }

    @Test
    fun miraLaDireccionDecodificada() {
        assertEquals("tik tok", ReglasPalabras.encontrar("google.com/search?q=tik%20tok", setOf("tik tok")))
        // Un "%" suelto no rompe nada.
        assertNull(ReglasPalabras.encontrar("ejemplo.com/100%", palabras))
    }

    @Test
    fun sinPalabrasODireccionNoHaceNada() {
        assertNull(ReglasPalabras.encontrar("", palabras))
        assertNull(ReglasPalabras.encontrar("youtube.com/shorts/x", emptySet()))
    }

    @Test
    fun normalizarPalabras() {
        assertEquals("shorts", ReglasPalabras.normalizar("  Shorts "))
        assertNull(ReglasPalabras.normalizar("ab"))
        assertNull(ReglasPalabras.normalizar("dos palabras"))
        assertNull(ReglasPalabras.normalizar("x".repeat(ReglasPalabras.LARGO_MAXIMO + 1)))
    }

    @Test
    fun reconoceLaBarraDeDirecciones() {
        assertTrue(ReglasPalabras.esBarraDeDirecciones("url_bar"))
        assertTrue(ReglasPalabras.esBarraDeDirecciones("mozac_browser_toolbar_url_view"))
        assertTrue(ReglasPalabras.esBarraDeDirecciones("addressbar_text"))
        assertFalse(ReglasPalabras.esBarraDeDirecciones("menu_button"))
    }
}
