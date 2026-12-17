package com.focuszone.app.logica

import com.focuszone.app.logica.ReglasDormir.Config
import com.focuszone.app.logica.ReglasDormir.Fase
import com.focuszone.app.logica.ReglasDormir.Horario
import com.focuszone.app.logica.ReglasDormir.Resumen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ReglasDormirTest {

    // Entre semana 23:00-07:00; viernes y sabado 00:30-09:00.
    private val config = Config(
        activo = true,
        semana = Horario(23 * 60, 7 * 60),
        finde = Horario(30, 9 * 60)
    )

    // 2026-12-07 lunes ... 2026-12-11 viernes, 2026-12-12 sabado, 2026-12-13 domingo.
    private fun dia(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m)

    private fun fase(ahora: LocalDateTime) = ReglasDormir.fase(config, ahora)

    @Test
    fun apagadoSiempreLibre() {
        assertEquals(Fase.LIBRE, ReglasDormir.fase(config.copy(activo = false), dia(8, 2)))
    }

    @Test
    fun fasesDeUnaNocheEntreSemana() {
        assertEquals(Fase.LIBRE, fase(dia(7, 22, 29)))
        assertEquals(Fase.TRANSICION, fase(dia(7, 22, 30)))
        assertEquals(Fase.NOCHE, fase(dia(7, 23, 0)))
        assertEquals(Fase.NOCHE, fase(dia(8, 3)))
        assertEquals(Fase.MANANA, fase(dia(8, 7, 0)))
        assertEquals(Fase.MANANA, fase(dia(8, 7, 59)))
        assertEquals(Fase.LIBRE, fase(dia(8, 8, 0)))
    }

    @Test
    fun nocheDelViernesEmpiezaPasadaLaMedianoche() {
        // Viernes 23:30: todavia libre (la noche del viernes empieza el sabado a las 00:30).
        assertEquals(Fase.LIBRE, fase(dia(11, 23, 30)))
        assertEquals(Fase.TRANSICION, fase(dia(12, 0, 0)))
        assertEquals(Fase.NOCHE, fase(dia(12, 0, 30)))
        assertEquals(Fase.NOCHE, fase(dia(12, 8, 59)))
        assertEquals(Fase.MANANA, fase(dia(12, 9, 30)))
        val noche = ReglasDormir.estado(config, dia(12, 3)).second!!
        assertEquals(LocalDate.of(2026, 12, 11), noche.dia)
    }

    @Test
    fun domingoVuelveAlHorarioDeSemana() {
        // La noche del domingo es "entre semana": 23:00.
        assertEquals(Fase.NOCHE, fase(dia(13, 23, 30)))
        // El domingo a las 08:00 sigue la noche del sabado (hasta las 09:00).
        assertEquals(Fase.NOCHE, fase(dia(13, 8)))
    }

    @Test
    fun mismaHoraNoHaceNada() {
        val rara = config.copy(semana = Horario(22 * 60, 22 * 60))
        assertEquals(Fase.LIBRE, ReglasDormir.fase(rara, dia(8, 2)))
    }

    @Test
    fun avisos() {
        assertEquals(30L, ReglasDormir.minutosParaDormir(config, dia(7, 22, 30)))
        assertEquals(1L, ReglasDormir.minutosParaDormir(config, LocalDateTime.of(2026, 12, 7, 22, 59, 30)))
        assertNull(ReglasDormir.minutosParaDormir(config, dia(7, 20)))
        assertEquals(30, ReglasDormir.umbralAviso(25))
        assertEquals(10, ReglasDormir.umbralAviso(10))
        assertEquals(1, ReglasDormir.umbralAviso(1))
        assertNull(ReglasDormir.umbralAviso(45))
    }

    @Test
    fun noSePuedeEditarCercaDeLaHora() {
        assertFalse(ReglasDormir.edicionBloqueada(config, dia(7, 20, 29)))
        // A las 20:31 faltan menos de 2 h para la transicion (22:30).
        assertTrue(ReglasDormir.edicionBloqueada(config, dia(7, 20, 31)))
        assertTrue(ReglasDormir.edicionBloqueada(config, dia(8, 3)))
        assertTrue(ReglasDormir.edicionBloqueada(config, dia(8, 7, 30)))
        assertFalse(ReglasDormir.edicionBloqueada(config, dia(8, 12)))
        // Apagado se puede tocar siempre (encenderlo nunca es trampa).
        assertFalse(ReglasDormir.edicionBloqueada(config.copy(activo = false), dia(8, 3)))
    }

    @Test
    fun ultimaNocheTerminada() {
        val n = ReglasDormir.ultimaNocheTerminada(config, dia(8, 7, 5))!!
        assertEquals(LocalDate.of(2026, 12, 7), n.dia)
        // De madrugada la noche aun no termino (y la anterior acabo hace mas de 12 h).
        assertNull(ReglasDormir.ultimaNocheTerminada(config, dia(8, 3)))
        assertNull(ReglasDormir.ultimaNocheTerminada(config, dia(8, 20)))
    }

    @Test
    fun recompensas() {
        assertEquals(20, ReglasDormir.recompensa(cargandoBocaAbajo = true, intentos = 0, vigilada = true))
        assertEquals(15, ReglasDormir.recompensa(cargandoBocaAbajo = true, intentos = 1, vigilada = true))
        assertEquals(10, ReglasDormir.recompensa(cargandoBocaAbajo = true, intentos = 5, vigilada = true))
        assertEquals(0, ReglasDormir.recompensa(cargandoBocaAbajo = false, intentos = 0, vigilada = false))
        assertEquals(10, ReglasDormir.recompensa(cargandoBocaAbajo = false, intentos = 0, vigilada = true))
    }

    @Test
    fun historialYPremioDelDia() {
        val a = Resumen(LocalDate.of(2026, 12, 7), 0, true, true, 20, LocalDate.of(2026, 12, 8))
        val b = Resumen(LocalDate.of(2026, 12, 8), 2, false, true, 0, LocalDate.of(2026, 12, 9))
        val historial = ReglasDormir.agregarAlHistorial(listOf(a), b)
        assertEquals(listOf(b, a), historial)
        assertEquals(historial, ReglasDormir.decodificarHistorial(ReglasDormir.codificarHistorial(historial)))
        assertEquals(20, ReglasDormir.premioDelDia(historial, LocalDate.of(2026, 12, 8)))
        assertEquals(0, ReglasDormir.premioDelDia(historial, LocalDate.of(2026, 12, 10)))
        // Reemplaza la misma noche en vez de duplicarla.
        assertEquals(2, ReglasDormir.agregarAlHistorial(historial, a.copy(intentos = 3)).size)
        assertTrue(ReglasDormir.decodificarHistorial("basura\n1;2").isEmpty())
    }
}
