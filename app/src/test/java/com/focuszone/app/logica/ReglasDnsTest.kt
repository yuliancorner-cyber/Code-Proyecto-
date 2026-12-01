package com.focuszone.app.logica

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasDnsTest {

    private val filtro = "abc123.dns.nextdns.io"

    @Test
    fun todoEnOrdenNoSeToca() {
        assertFalse(ReglasDns.hayQueRestaurar("hostname", filtro, filtro, true))
        assertFalse(ReglasDns.hayQueRestaurar("hostname", "ABC123.dns.nextdns.io", filtro, true))
    }

    @Test
    fun siLoApagasOLoCambiasSeRestaura() {
        assertTrue(ReglasDns.hayQueRestaurar("off", filtro, filtro, true))
        assertTrue(ReglasDns.hayQueRestaurar("opportunistic", filtro, filtro, true))
        assertTrue(ReglasDns.hayQueRestaurar("hostname", "dns.google", filtro, true))
        assertTrue(ReglasDns.hayQueRestaurar(null, null, filtro, true))
    }

    @Test
    fun conLaProteccionPausadaOSinFiltroFijadoNoSeToca() {
        assertFalse(ReglasDns.hayQueRestaurar("off", null, filtro, false))
        assertFalse(ReglasDns.hayQueRestaurar("off", null, null, true))
    }
}
