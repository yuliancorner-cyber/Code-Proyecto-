package com.focuszone.app.logica

import com.focuszone.app.logica.ReglasCondiciones.Condicion
import com.focuszone.app.logica.ReglasCondiciones.EstadoLugar
import com.focuszone.app.logica.ReglasCondiciones.Horario
import com.focuszone.app.logica.ReglasCondiciones.Lugar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.LocalDateTime

class ReglasCondicionesTest {

    private val semana = setOf(MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, FRIDAY)

    // 2026-12-07 es lunes.
    private fun lunes(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 7, h, m)
    private fun sabado(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 12, h, m)
    private fun domingo(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 13, h, m)

    private val manana = Horario(semana, 8 * 60, 12 * 60)
    private val biblioteca = Lugar(4.6, -74.08, 200)

    private fun vigente(vararg c: Condicion, estado: EstadoLugar = EstadoLugar.DESCONOCIDO, ahora: LocalDateTime) =
        ReglasCondiciones.bloqueoVigente(c.toList(), ahora) { estado }

    @Test
    fun sinReglasBloqueaSiempre() {
        assertTrue(ReglasCondiciones.bloqueoVigente(emptyList(), lunes(3)) { EstadoLugar.FUERA })
    }

    @Test
    fun reglasApagadasEsComoNoTenerlas() {
        val c = Condicion(1, "Mañana", activa = false, horario = manana)
        assertTrue(vigente(c, ahora = sabado(20)))
    }

    @Test
    fun horarioSimple() {
        val c = Condicion(1, "Mañana", horario = manana)
        assertTrue(vigente(c, ahora = lunes(8)))
        assertTrue(vigente(c, ahora = lunes(11, 59)))
        assertFalse(vigente(c, ahora = lunes(12)))
        assertFalse(vigente(c, ahora = lunes(7, 59)))
        assertFalse(vigente(c, ahora = sabado(9)))
    }

    @Test
    fun horarioQueCruzaLaMedianoche() {
        // Viernes 22:00 a 06:00: la madrugada del sabado cuenta, la del lunes no (domingo no marcado).
        val noche = Horario(setOf(FRIDAY), 22 * 60, 6 * 60)
        assertTrue(ReglasCondiciones.enHorario(noche, LocalDateTime.of(2026, 12, 11, 23, 0)))
        assertTrue(ReglasCondiciones.enHorario(noche, sabado(5, 59)))
        assertFalse(ReglasCondiciones.enHorario(noche, sabado(6)))
        assertFalse(ReglasCondiciones.enHorario(noche, lunes(1)))
    }

    @Test
    fun mismaHoraEsTodoElDia() {
        val finde = Horario(setOf(SATURDAY, SUNDAY), 0, 0)
        assertTrue(ReglasCondiciones.enHorario(finde, domingo(23, 59)))
        assertFalse(ReglasCondiciones.enHorario(finde, lunes(10)))
    }

    @Test
    fun soloLugar() {
        val c = Condicion(1, "Biblioteca", lugar = biblioteca)
        assertTrue(vigente(c, estado = EstadoLugar.DENTRO, ahora = sabado(20)))
        assertFalse(vigente(c, estado = EstadoLugar.FUERA, ahora = sabado(20)))
    }

    @Test
    fun lugarDesconocidoCuentaComoDentro() {
        // Apagar la ubicacion no debe servir para escaparse.
        val c = Condicion(1, "Biblioteca", lugar = biblioteca)
        assertTrue(vigente(c, estado = EstadoLugar.DESCONOCIDO, ahora = sabado(20)))
    }

    @Test
    fun horarioYLugarALaVez() {
        val c = Condicion(1, "Biblio mañana", horario = manana, lugar = biblioteca)
        assertTrue(vigente(c, estado = EstadoLugar.DENTRO, ahora = lunes(9)))
        assertFalse(vigente(c, estado = EstadoLugar.FUERA, ahora = lunes(9)))
        assertFalse(vigente(c, estado = EstadoLugar.DENTRO, ahora = lunes(15)))
    }

    @Test
    fun bastaConQueSeCumplaUna() {
        val a = Condicion(1, "Mañana", horario = manana)
        val b = Condicion(2, "Biblioteca", lugar = biblioteca)
        val estados = mapOf(2L to EstadoLugar.DENTRO)
        assertTrue(ReglasCondiciones.bloqueoVigente(listOf(a, b), sabado(20)) { estados[it] ?: EstadoLugar.FUERA })
        assertFalse(ReglasCondiciones.bloqueoVigente(listOf(a, b), sabado(20)) { EstadoLugar.FUERA })
    }

    @Test
    fun reglaSinNadaOSinDiasNoCuenta() {
        assertFalse(ReglasCondiciones.valida(Condicion(1, "Vacía")))
        assertFalse(ReglasCondiciones.valida(Condicion(1, "Sin días", horario = Horario(emptySet(), 0, 60))))
        // Una regla invalida no "activa" el modo con reglas: se bloquea siempre.
        assertTrue(vigente(Condicion(1, "Vacía"), ahora = sabado(3)))
    }

    @Test
    fun codificarYDecodificar() {
        val lista = listOf(
            Condicion(1, "Mañana; con punto y coma", horario = manana),
            Condicion(2, "Biblioteca", activa = false, lugar = biblioteca),
            Condicion(3, "Ambos", horario = Horario(setOf(SUNDAY), 1290, 360), lugar = Lugar(-33.45, -70.66, 500))
        )
        assertEquals(lista, ReglasCondiciones.decodificar(ReglasCondiciones.codificar(lista)))
    }

    @Test
    fun lineasDanadasSeIgnoran() {
        val texto = "basura\n" + ReglasCondiciones.codificar(listOf(Condicion(5, "Ok", horario = manana))) + "\n1;1;x;y"
        assertEquals(listOf(5L), ReglasCondiciones.decodificar(texto).map { it.id })
        assertTrue(ReglasCondiciones.decodificar(null).isEmpty())
    }

    // --- Comprobacion activa de la ubicacion --------------------------------

    @Test
    fun distanciaEntreDosPuntos() {
        // 0,001 grados de latitud son unos 111 m.
        val d = ReglasCondiciones.distanciaMetros(4.6000, -74.0800, 4.6010, -74.0800)
        assertTrue("d = $d", d in 108.0..114.0)
        assertEquals(0.0, ReglasCondiciones.distanciaMetros(4.6, -74.08, 4.6, -74.08), 0.001)
    }

    @Test
    fun dentroDelRadioEsDentroAunqueLaMedidaSeaMala() {
        assertEquals(EstadoLugar.DENTRO, ReglasCondiciones.estadoPorDistancia(150.0, 20.0, 200))
        assertEquals(EstadoLugar.DENTRO, ReglasCondiciones.estadoPorDistancia(150.0, 900.0, 200))
    }

    @Test
    fun claramenteLejosEsFuera() {
        assertEquals(EstadoLugar.FUERA, ReglasCondiciones.estadoPorDistancia(600.0, 30.0, 200))
    }

    @Test
    fun enElBordeOConMedidaMalaNoSeSabe() {
        // 230 m con radio 200: dentro del margen de 50 m.
        assertEquals(null, ReglasCondiciones.estadoPorDistancia(230.0, 10.0, 200))
        // 320 m pero con +-150 m de error: podria estar dentro.
        assertEquals(null, ReglasCondiciones.estadoPorDistancia(320.0, 150.0, 200))
        // Muy lejos pero la medida no sirve (+-500 m).
        assertEquals(null, ReglasCondiciones.estadoPorDistancia(2000.0, 500.0, 200))
    }

    @Test
    fun soloImportaElLugarDeReglasEnSuHorario() {
        val lugar = Lugar(4.6, -74.08, 200)
        val conHorario = Condicion(1, "Biblio mañanas", horario = Horario(setOf(MONDAY), 8 * 60, 12 * 60), lugar = lugar)
        val sinHorario = Condicion(2, "Biblio", lugar = lugar)
        val apagada = Condicion(3, "Apagada", activa = false, lugar = lugar)
        val soloHorario = Condicion(4, "Mañanas", horario = Horario(setOf(MONDAY), 8 * 60, 12 * 60))
        val todas = listOf(conHorario, sinHorario, apagada, soloHorario)
        val nueve = lunes(9)
        val tres = lunes(15)
        assertEquals(listOf(1L, 2L), ReglasCondiciones.lugaresQueImportan(todas, nueve).map { it.id })
        assertEquals(listOf(2L), ReglasCondiciones.lugaresQueImportan(todas, tres).map { it.id })
    }

    // --- Listas propias de cada regla (v1.7) -------------------------------

    private val general = setOf("com.instagram.android", "com.zhiliaoapp.musically")
    private val fuera: (Long) -> EstadoLugar = { EstadoLugar.FUERA }

    @Test
    fun sinReglasSeUsaLaListaGeneral() {
        assertEquals(general, ReglasCondiciones.listaVigenteApps(emptyList(), lunes(9), fuera, general))
    }

    @Test
    fun cadaReglaBloqueaSuPropiaLista() {
        val biblio = Condicion(1, "Biblio", horario = manana, apps = setOf("com.whatsapp", "com.instagram.android"))
        val tardes = Condicion(2, "Tardes", horario = Horario(semana, 15 * 60, 20 * 60)) // usa la general
        val reglas = listOf(biblio, tardes)
        assertEquals(setOf("com.whatsapp", "com.instagram.android"), ReglasCondiciones.listaVigenteApps(reglas, lunes(9), fuera, general))
        assertEquals(general, ReglasCondiciones.listaVigenteApps(reglas, lunes(16), fuera, general))
        // Ninguna se cumple: nada bloqueado.
        assertTrue(ReglasCondiciones.listaVigenteApps(reglas, lunes(13), fuera, general).isEmpty())
    }

    @Test
    fun reglasQueSeSolapanSuman() {
        val a = Condicion(1, "A", horario = manana, apps = setOf("a"))
        val b = Condicion(2, "B", horario = manana, apps = setOf("b"))
        assertEquals(setOf("a", "b"), ReglasCondiciones.listaVigenteApps(listOf(a, b), lunes(9), fuera, general))
    }

    @Test
    fun listaPropiaVaciaNoBloqueaNada() {
        val soloSecciones = Condicion(
            1, "Solo reels", horario = manana, apps = emptySet(), secciones = setOf(Subventana.INSTAGRAM_REELS)
        )
        assertTrue(ReglasCondiciones.listaVigenteApps(listOf(soloSecciones), lunes(9), fuera, general).isEmpty())
        assertEquals(
            setOf(Subventana.INSTAGRAM_REELS),
            ReglasCondiciones.listaVigenteSecciones(listOf(soloSecciones), lunes(9), fuera, setOf(Subventana.WHATSAPP_NOVEDADES))
        )
    }

    @Test
    fun todasJuntaLaGeneralYLasPropiasDeReglasEncendidas() {
        val a = Condicion(1, "A", horario = manana, apps = setOf("a"))
        val apagada = Condicion(2, "B", activa = false, horario = manana, apps = setOf("b"))
        val conGeneral = Condicion(3, "C", horario = manana)
        assertEquals(general + "a", ReglasCondiciones.todas(listOf(a, apagada, conGeneral), general) { it.apps })
    }

    @Test
    fun codificarListasPropias() {
        val lista = listOf(
            Condicion(1, "General", horario = manana),
            Condicion(2, "Propia; rara", horario = manana, apps = setOf("b.app", "a.app"), secciones = setOf(Subventana.INSTAGRAM_FEED)),
            Condicion(3, "Vacía", lugar = biblioteca, apps = emptySet(), secciones = emptySet())
        )
        assertEquals(lista, ReglasCondiciones.decodificar(ReglasCondiciones.codificar(lista)))
    }

    @Test
    fun seLeenLasReglasGuardadasAntesDeLaV17() {
        // Formato viejo, sin "v2;" ni listas: usan la lista general.
        val viejas = ReglasCondiciones.decodificar("7;1;12345;480;720;-;-;-;Mañanas\n8;0;-;-;-;4.6;-74.08;200;Biblio")
        assertEquals(listOf(7L, 8L), viejas.map { it.id })
        assertEquals("Mañanas", viejas[0].nombre)
        assertEquals(null, viejas[0].apps)
        assertEquals(null, viejas[1].secciones)
        assertEquals(biblioteca, viejas[1].lugar)
    }
}
