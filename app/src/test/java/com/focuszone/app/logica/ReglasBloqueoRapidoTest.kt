package com.focuszone.app.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasBloqueoRapidoTest {

    private val minuto = 60_000L
    private val ahora = 1_000_000_000L

    @Test
    fun empiezaAhoraSiNoHabiaBloqueo() {
        assertEquals(ahora + 30 * minuto, ReglasBloqueoRapido.alargar(0L, ahora, 30))
    }

    @Test
    fun alargarSumaAlFinal() {
        val hasta = ahora + 20 * minuto
        assertEquals(hasta + 60 * minuto, ReglasBloqueoRapido.alargar(hasta, ahora, 60))
    }

    @Test
    fun tieneUnTopeYNuncaAcorta() {
        val casiTope = ahora + (ReglasBloqueoRapido.MAXIMO_MINUTOS - 10) * minuto
        assertEquals(ahora + ReglasBloqueoRapido.MAXIMO_MINUTOS * minuto, ReglasBloqueoRapido.alargar(casiTope, ahora, 120))
        // Ya por encima del tope (p. ej. se cambio el tope): se queda como estaba.
        val pasado = ahora + (ReglasBloqueoRapido.MAXIMO_MINUTOS + 30) * minuto
        assertEquals(pasado, ReglasBloqueoRapido.alargar(pasado, ahora, 30))
    }

    @Test
    fun activoYMinutosRestantes() {
        val hasta = ahora + 90 * minuto - 1
        assertTrue(ReglasBloqueoRapido.activo(hasta, ahora))
        assertEquals(90, ReglasBloqueoRapido.minutosRestantes(hasta, ahora))
        assertFalse(ReglasBloqueoRapido.activo(ahora, ahora))
        assertEquals(0, ReglasBloqueoRapido.minutosRestantes(ahora - 5, ahora))
    }
}
