package com.focuszone.app.logica

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasCaidasTest {

    private val minuto = 60_000L

    private fun cerrar(
        caidas: List<Caida>, vararg cierres: Cierre, visto: Long = 0, apagado: Boolean = false, conexion: Long? = null
    ) = ReglasCaidas.conCierres(caidas, cierres.toList(), visto, apagado, conexion)

    @Test
    fun `traduce los motivos de Android`() {
        assertEquals(MotivoCaida.FORZADO, ReglasCaidas.motivoDe(10, "OneKeyClean"))
        assertEquals(MotivoCaida.MEMORIA, ReglasCaidas.motivoDe(3, ""))
        assertEquals(MotivoCaida.GOLPE, ReglasCaidas.motivoDe(2, ""))
        assertEquals(MotivoCaida.FALLO, ReglasCaidas.motivoDe(4, "crash"))
        assertEquals(MotivoCaida.OTRO, ReglasCaidas.motivoDe(13, ""))
        assertEquals(MotivoCaida.OTRO, ReglasCaidas.motivoDe(99, ""))
    }

    @Test
    fun `instalar una version nueva no es una caida`() {
        assertNull(ReglasCaidas.motivoDe(16, ""))
        assertNull(ReglasCaidas.motivoDe(10, "stop com.focuszone.app due to installPackageLI"))
        assertTrue(cerrar(emptyList(), Cierre(100, 16, "")).isEmpty())
    }

    @Test
    fun `un cierre queda abierto hasta que el servicio vuelve`() {
        val caidas = cerrar(emptyList(), Cierre(100, 10, "SwipeUpClean"), apagado = true)
        assertEquals(listOf(Caida(100, null, MotivoCaida.FORZADO, true, false, "SwipeUpClean")), caidas)
        val vuelta = ReglasCaidas.conVuelta(caidas, 500, sola = true)
        assertEquals(500L, vuelta.first().hasta)
        assertTrue(vuelta.first().sola)
        // Volver otra vez no cambia nada.
        assertEquals(vuelta, ReglasCaidas.conVuelta(vuelta, 900, sola = false))
    }

    @Test
    fun `los cierres ya vistos no se repiten`() {
        val caidas = cerrar(emptyList(), Cierre(100, 10, ""))
        assertEquals(caidas, cerrar(caidas, Cierre(100, 10, ""), visto = 100))
    }

    @Test
    fun `si Android lo registra tarde se cierra con la conexion que ya hubo`() {
        val caidas = cerrar(emptyList(), Cierre(100, 3, ""), conexion = 130)
        assertEquals(130L, caidas.single().hasta)
    }

    @Test
    fun `del historial solo la ultima puede seguir abierta`() {
        val hora = 60 * minuto
        val caidas = cerrar(emptyList(), Cierre(3 * hora, 2, ""), Cierre(hora, 10, ""), Cierre(2 * hora, 10, ""))
        assertEquals(listOf(3 * hora, 2 * hora, hora), caidas.map { it.desde })
        assertEquals(listOf(null, ReglasCaidas.DESCONOCIDO, ReglasCaidas.DESCONOCIDO), caidas.map { it.hasta })
    }

    @Test
    fun `un error que se repite al arrancar es una sola caida`() {
        val caidas = cerrar(emptyList(), Cierre(100, 4, "a"), Cierre(5_000, 4, "a"), Cierre(9_000, 4, "a"))
        assertEquals(1, caidas.size)
        assertEquals(100L, caidas.single().desde)
    }

    @Test
    fun `parada sin cierre distingue interruptor apagado de servicio parado`() {
        assertEquals(MotivoCaida.INTERRUPTOR, ReglasCaidas.conParada(emptyList(), 10, true).single().motivo)
        assertEquals(MotivoCaida.PARADO, ReglasCaidas.conParada(emptyList(), 10, false).single().motivo)
    }

    @Test
    fun `parada con un cierre abierto es la misma caida`() {
        val abierta = cerrar(emptyList(), Cierre(100, 10, "x"))
        val despues = ReglasCaidas.conParada(abierta, 200, interruptorApagado = true)
        assertEquals(1, despues.size)
        assertEquals(MotivoCaida.FORZADO, despues.single().motivo)
        assertTrue(despues.single().interruptorApagado)
        assertEquals(despues, ReglasCaidas.conParada(despues, 300, interruptorApagado = true))
    }

    @Test
    fun `solo se guardan las ultimas`() {
        val muchas = (1..30).map { Cierre(it * 60 * minuto, 10, "") }.toTypedArray()
        val caidas = cerrar(emptyList(), *muchas)
        assertEquals(ReglasCaidas.MAXIMO, caidas.size)
        assertEquals(30 * 60 * minuto, caidas.first().desde)
    }

    @Test
    fun `se guarda y se lee igual`() {
        val caidas = listOf(
            Caida(300, null, MotivoCaida.FALLO, true, false, "Error: a; b | Clase.metodo:12"),
            Caida(200, ReglasCaidas.DESCONOCIDO, MotivoCaida.OTRO),
            Caida(100, 150, MotivoCaida.PARADO, false, true)
        )
        assertEquals(caidas, ReglasCaidas.deTexto(ReglasCaidas.aTexto(caidas)))
        assertTrue(ReglasCaidas.deTexto(null).isEmpty())
        assertTrue(ReglasCaidas.deTexto("basura\n1;2;NO_EXISTE;true;true;x").isEmpty())
    }

    @Test
    fun `el detalle va en una linea y sin pasarse`() {
        assertEquals("a b c", ReglasCaidas.limpiar(" a\nb\t c "))
        assertEquals(200, ReglasCaidas.limpiar("x".repeat(500)).length)
    }
}
