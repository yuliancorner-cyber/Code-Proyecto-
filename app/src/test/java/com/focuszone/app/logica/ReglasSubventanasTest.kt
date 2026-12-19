package com.focuszone.app.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasSubventanasTest {

    // Las secciones "normales"; "solo chats" e "inicio" se prueban aparte
    // (no te sacan de la app: te llevan a los chats).
    private val todas = Subventana.entries.toSet() - Subventana.INSTAGRAM_SOLO_CHATS - Subventana.INSTAGRAM_FEED

    private fun vista(
        paquete: String,
        clase: String? = null,
        ids: Set<String> = emptySet(),
        seleccionados: Set<String> = emptySet()
    ) = VistaApp(paquete, clase, ids, seleccionados)

    @Test
    fun soloVigilaWhatsAppEInstagram() {
        assertTrue(ReglasSubventanas.vigila("com.whatsapp"))
        assertTrue(ReglasSubventanas.vigila("com.whatsapp.w4b"))
        assertTrue(ReglasSubventanas.vigila("com.instagram.android"))
        assertFalse(ReglasSubventanas.vigila("com.android.chrome"))
    }

    @Test
    fun whatsAppPestanaNovedadesSeleccionada() {
        val v = vista("com.whatsapp", "com.whatsapp.HomeActivity", seleccionados = setOf("Novedades"))
        assertEquals(Subventana.WHATSAPP_NOVEDADES, ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun whatsAppEnInglesYConContador() {
        val v = vista("com.whatsapp", seleccionados = setOf("Updates, 3 new updates"))
        assertEquals(Subventana.WHATSAPP_NOVEDADES, ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun whatsAppPestanaChatsNoSeBloquea() {
        val v = vista("com.whatsapp", "com.whatsapp.HomeActivity", setOf("conversations_row"), setOf("Chats"))
        assertNull(ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun whatsAppVisorDeEstadosPorClase() {
        val v = vista("com.whatsapp", "com.whatsapp.status.playback.StatusPlaybackActivity")
        assertEquals(Subventana.WHATSAPP_NOVEDADES, ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun whatsAppCanalPorClase() {
        val v = vista("com.whatsapp", "com.whatsapp.newsletter.NewsletterDirectoryActivity")
        assertEquals(Subventana.WHATSAPP_NOVEDADES, ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun instagramHistorias() {
        val v = vista("com.instagram.android", ids = setOf("reel_viewer_root", "reel_viewer_header"))
        assertEquals(Subventana.INSTAGRAM_HISTORIAS, ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun instagramFilaDeHistoriasDelInicioNoSeBloquea() {
        val v = vista("com.instagram.android", ids = setOf("reels_tray_container", "feed_tab"), seleccionados = setOf("feed_tab", "Inicio"))
        assertNull(ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun instagramPestanaReels() {
        val v = vista("com.instagram.android", seleccionados = setOf("clips_tab", "Reels"))
        assertEquals(Subventana.INSTAGRAM_REELS, ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun instagramReelAbiertoDesdeUnChat() {
        val v = vista("com.instagram.android", ids = setOf("clips_viewer_view_pager"))
        assertEquals(Subventana.INSTAGRAM_REELS, ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun soloBloqueaLasSeccionesMarcadas() {
        val reels = vista("com.instagram.android", seleccionados = setOf("Reels"))
        assertNull(ReglasSubventanas.detectar(reels, setOf(Subventana.INSTAGRAM_HISTORIAS)))
        val novedades = vista("com.whatsapp", seleccionados = setOf("Novedades"))
        assertNull(ReglasSubventanas.detectar(novedades, emptySet()))
    }

    @Test
    fun noMezclaApps() {
        // Un id de Instagram dentro de WhatsApp no significa nada.
        val v = vista("com.whatsapp", ids = setOf("reel_viewer_root"))
        assertNull(ReglasSubventanas.detectar(v, todas))
    }

    @Test
    fun idCortoQuitaElPaquete() {
        assertEquals("clips_tab", ReglasSubventanas.idCorto("com.instagram.android:id/clips_tab"))
        assertEquals("sin_prefijo", ReglasSubventanas.idCorto("sin_prefijo"))
    }

    // --- Instagram: solo chats ---------------------------------------------

    private val soloChats = setOf(Subventana.INSTAGRAM_SOLO_CHATS)

    @Test
    fun soloChatsBloqueaElInicio() {
        val v = vista(
            "com.instagram.android",
            ids = setOf("reels_tray_container", "action_bar_inbox_button", "feed_tab"),
            seleccionados = setOf("feed_tab", "Inicio")
        )
        assertEquals(Subventana.INSTAGRAM_SOLO_CHATS, ReglasSubventanas.detectar(v, soloChats))
    }

    @Test
    fun soloChatsPermiteLaBandeja() {
        val v = vista("com.instagram.android", ids = setOf("inbox_refreshable_thread_list_recyclerview", "row_inbox_container"))
        assertNull(ReglasSubventanas.detectar(v, soloChats))
    }

    @Test
    fun soloChatsPermiteUnChatAbierto() {
        val v = vista("com.instagram.android", ids = setOf("row_thread_composer_edittext", "thread_title"))
        assertNull(ReglasSubventanas.detectar(v, soloChats))
    }

    @Test
    fun soloChatsPermiteLaPestanaMensajes() {
        val v = vista("com.instagram.android", seleccionados = setOf("direct_tab", "Mensajes"))
        assertNull(ReglasSubventanas.detectar(v, soloChats))
    }

    @Test
    fun soloChatsBloqueaUnReelAbiertoDesdeUnChat() {
        val v = vista("com.instagram.android", ids = setOf("clips_viewer_view_pager", "thread_title"))
        assertEquals(Subventana.INSTAGRAM_SOLO_CHATS, ReglasSubventanas.detectar(v, soloChats))
    }

    @Test
    fun soloChatsBloqueaPantallaDesconocida() {
        // Pantalla de carga o algo que no reconocemos: fuera de los chats.
        val v = vista("com.instagram.android")
        assertEquals(Subventana.INSTAGRAM_SOLO_CHATS, ReglasSubventanas.detectar(v, soloChats))
    }

    @Test
    fun soloChatsNoAfectaAWhatsApp() {
        val v = vista("com.whatsapp", seleccionados = setOf("Chats"))
        assertNull(ReglasSubventanas.detectar(v, soloChats))
        assertFalse(ReglasSubventanas.enChatsDeInstagram(v))
    }

    @Test
    fun visorYBotonDeMensajes() {
        val reel = vista("com.instagram.android", ids = setOf("clips_viewer_view_pager"))
        assertTrue(ReglasSubventanas.enVisorDeInstagram(reel))
        val inicio = vista("com.instagram.android", ids = setOf("action_bar_inbox_button", "feed_tab"))
        assertFalse(ReglasSubventanas.enVisorDeInstagram(inicio))
        assertEquals("action_bar_inbox_button", ReglasSubventanas.botonMensajes(inicio))
        assertNull(ReglasSubventanas.botonMensajes(reel))
    }

    // --- Instagram: inicio (feed) ------------------------------------------

    private val feed = setOf(Subventana.INSTAGRAM_FEED)

    @Test
    fun feedSeBloqueaConLaCasitaSeleccionada() {
        val v = vista(
            "com.instagram.android",
            ids = setOf("reels_tray_container", "action_bar_inbox_button", "feed_tab"),
            seleccionados = setOf("feed_tab", "Inicio")
        )
        assertTrue(ReglasSubventanas.enFeedDeInstagram(v))
        assertEquals(Subventana.INSTAGRAM_FEED, ReglasSubventanas.detectar(v, feed))
    }

    @Test
    fun feedSeReconocePorSuEtiquetaOPorLaFilaDeHistorias() {
        val porEtiqueta = vista("com.instagram.android", seleccionados = setOf("Home"))
        assertTrue(ReglasSubventanas.enFeedDeInstagram(porEtiqueta))
        val porFila = vista("com.instagram.android", ids = setOf("reels_tray_container"))
        assertTrue(ReglasSubventanas.enFeedDeInstagram(porFila))
    }

    @Test
    fun feedNoBloqueaOtrasPestanas() {
        // "feed_tab" visible pero sin seleccionar: estas en Buscar o en tu perfil.
        val buscar = vista("com.instagram.android", ids = setOf("feed_tab", "search_tab"), seleccionados = setOf("search_tab", "Buscar"))
        assertNull(ReglasSubventanas.detectar(buscar, feed))
        val perfil = vista("com.instagram.android", ids = setOf("feed_tab", "profile_tab"), seleccionados = setOf("profile_tab", "Perfil"))
        assertNull(ReglasSubventanas.detectar(perfil, feed))
    }

    @Test
    fun feedNoBloqueaLosChatsNiLosVisores() {
        // La bandeja abierta desde el boton de arriba del inicio (la casita sigue marcada debajo).
        val bandeja = vista("com.instagram.android", ids = setOf("inbox_refreshable_thread_list_recyclerview"), seleccionados = setOf("feed_tab"))
        assertNull(ReglasSubventanas.detectar(bandeja, feed))
        // Una historia abierta desde la fila del inicio la decide "Historias", no "inicio".
        val historia = vista("com.instagram.android", ids = setOf("reel_viewer_root"), seleccionados = setOf("feed_tab"))
        assertNull(ReglasSubventanas.detectar(historia, feed))
        assertEquals(Subventana.INSTAGRAM_HISTORIAS, ReglasSubventanas.detectar(historia, feed + Subventana.INSTAGRAM_HISTORIAS))
    }

    @Test
    fun feedEsDeInstagram() {
        assertTrue(Subventana.INSTAGRAM_FEED in ReglasSubventanas.de("com.instagram.android"))
        assertFalse(ReglasSubventanas.enFeedDeInstagram(vista("com.whatsapp", seleccionados = setOf("Inicio"))))
    }
}
