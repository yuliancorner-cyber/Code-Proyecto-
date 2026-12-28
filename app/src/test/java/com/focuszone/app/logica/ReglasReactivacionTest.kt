package com.focuszone.app.logica

import com.focuszone.app.logica.ReglasGuardian.Estado
import com.focuszone.app.logica.ReglasReactivacion.Accion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasReactivacionTest {

    private val nuestro = "com.focuszone.app/com.focuszone.app.bloqueo.ServicioBloqueo"
    private val corto = "com.focuszone.app/.bloqueo.ServicioBloqueo"
    private val otro = "com.otra.app/com.otra.app.Lector"

    @Test
    fun `si todo va bien no se toca nada`() {
        assertEquals(Accion.NADA, ReglasReactivacion.decidir(Estado.FUNCIONANDO, 0, 0, null))
        assertEquals(Accion.NADA, ReglasReactivacion.decidir(Estado.SIN_APPS, 999_999, 0, null))
    }

    @Test
    fun `interruptor apagado se enciende al momento`() {
        assertEquals(Accion.ENCENDER, ReglasReactivacion.decidir(Estado.DESACTIVADO, 0, 0, null))
    }

    @Test
    fun `encender no se repite sin parar`() {
        assertEquals(Accion.NADA, ReglasReactivacion.decidir(Estado.DESACTIVADO, 5_000, 1, 2_000))
        assertEquals(Accion.ENCENDER, ReglasReactivacion.decidir(Estado.DESACTIVADO, 15_000, 1, 10_000))
        // Tras varios intentos, una vez por minuto.
        assertEquals(Accion.NADA, ReglasReactivacion.decidir(Estado.DESACTIVADO, 99_000, 5, 59_000))
        assertEquals(Accion.ENCENDER, ReglasReactivacion.decidir(Estado.DESACTIVADO, 99_000, 5, 60_000))
    }

    @Test
    fun `detenido espera por si Android lo reconecta`() {
        assertEquals(Accion.NADA, ReglasReactivacion.decidir(Estado.DETENIDO, 44_000, 0, null))
        assertEquals(Accion.REINICIAR, ReglasReactivacion.decidir(Estado.DETENIDO, 45_000, 0, null))
    }

    @Test
    fun `reiniciar espera cada vez mas`() {
        val minutos = listOf(1 to 1, 2 to 5, 3 to 15, 4 to 30, 20 to 30)
        minutos.forEach { (intentos, espera) ->
            assertEquals(Accion.NADA, ReglasReactivacion.decidir(Estado.DETENIDO, 99_999_999, intentos, espera * 60_000L - 1))
            assertEquals(Accion.REINICIAR, ReglasReactivacion.decidir(Estado.DETENIDO, 99_999_999, intentos, espera * 60_000L))
        }
    }

    @Test
    fun `agregar respeta los servicios de otras apps`() {
        assertEquals(nuestro, ReglasReactivacion.agregar(null, nuestro))
        assertEquals(nuestro, ReglasReactivacion.agregar("", nuestro))
        assertEquals("$otro:$nuestro", ReglasReactivacion.agregar(otro, nuestro))
        // Ya estaba, en cualquiera de sus dos formas: no se duplica.
        assertEquals("$nuestro:$otro", ReglasReactivacion.agregar("$nuestro:$otro", nuestro))
        assertEquals("$corto:$otro", ReglasReactivacion.agregar("$corto:$otro", nuestro))
    }

    @Test
    fun `quitar respeta los servicios de otras apps`() {
        assertEquals("", ReglasReactivacion.quitar(nuestro, nuestro))
        assertEquals(otro, ReglasReactivacion.quitar("$corto:$otro", nuestro))
        assertEquals(otro, ReglasReactivacion.quitar(otro, nuestro))
        assertEquals("", ReglasReactivacion.quitar(null, nuestro))
    }

    @Test
    fun `reconoce el servicio en forma corta y larga`() {
        assertTrue(ReglasReactivacion.contiene("$otro:$corto", nuestro))
        assertTrue(ReglasReactivacion.contiene(nuestro, corto))
        assertFalse(ReglasReactivacion.contiene(otro, nuestro))
        assertFalse(ReglasReactivacion.contiene(null, nuestro))
    }
}
