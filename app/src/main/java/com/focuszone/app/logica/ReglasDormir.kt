package com.focuszone.app.logica

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Modo dormir: desde cierta hora el telefono queda practicamente inutilizable
 * hasta la hora de despertar.
 *
 * Fases de cada noche:
 *  - TRANSICION (30 min antes de dormir): avisos, pantalla en gris, redes y
 *    juegos bloqueados (sin saldo).
 *  - NOCHE (de dormir a despertar): todo bloqueado salvo lo imprescindible
 *    (reloj, telefono, emergencias) y las apps que elijas. Abrir otra cosa
 *    bloquea la pantalla y cuenta como "intento".
 *  - MANANA (60 min tras despertar): redes y juegos siguen bloqueados.
 *
 * Cada noche pertenece al dia en que te acuestas ("la noche del viernes"
 * puede empezar el sabado a la 01:00). Entre semana = noches de domingo a
 * jueves; fin de semana = noches de viernes y sabado.
 *
 * Sin nada de Android: probado en ReglasDormirTest.
 */
object ReglasDormir {

    const val MINUTOS_TRANSICION = 30L
    const val MINUTOS_MANANA = 60L

    /** No se puede cambiar el modo dormir si faltan menos de esto para la transicion. */
    const val MINUTOS_EDICION_BLOQUEADA = 120L

    /** Avisos antes de dormir, en minutos. */
    val AVISOS = listOf(30, 10, 1)

    /** Para el premio "cargando lejos": hay que dejarlo asi en los primeros minutos de la noche. */
    const val MINUTOS_VENTANA_CARGA = 15L

    /** Recompensas, en minutos de saldo para el dia siguiente. */
    const val PREMIO_CARGANDO = 10
    const val PREMIO_NOCHE_LIMPIA = 10
    const val CASTIGO_POR_INTENTO = 5

    /** Una noche que empieza antes de esta hora se cuenta como del dia anterior (01:00 = noche de ayer). */
    private const val MEDIODIA = 12 * 60

    enum class Fase { LIBRE, TRANSICION, NOCHE, MANANA }

    /** Horas en minutos desde las 00:00 (23:30 = 1410). */
    data class Horario(val dormirMinutos: Int, val despertarMinutos: Int)

    data class Config(
        val activo: Boolean,
        /** Noches de domingo a jueves. */
        val semana: Horario,
        /** Noches de viernes y sabado. */
        val finde: Horario
    )

    /** Una noche concreta: la del dia [dia], de [inicio] a [fin]. */
    data class Noche(val dia: LocalDate, val inicio: LocalDateTime, val fin: LocalDateTime) {
        val inicioTransicion: LocalDateTime get() = inicio.minusMinutes(MINUTOS_TRANSICION)
        val finManana: LocalDateTime get() = fin.plusMinutes(MINUTOS_MANANA)
    }

    val CONFIG_POR_DEFECTO = Config(
        activo = false,
        semana = Horario(23 * 60, 7 * 60),
        finde = Horario(0, 9 * 60)
    )

    fun esFinde(dia: LocalDate): Boolean = dia.dayOfWeek == DayOfWeek.FRIDAY || dia.dayOfWeek == DayOfWeek.SATURDAY

    /** La noche del dia [dia], o null si el horario no tiene sentido (dormir = despertar). */
    fun noche(config: Config, dia: LocalDate): Noche? {
        val h = if (esFinde(dia)) config.finde else config.semana
        val duracion = Math.floorMod(h.despertarMinutos - h.dormirMinutos, 24 * 60)
        if (duracion == 0) return null
        val fechaInicio = if (h.dormirMinutos < MEDIODIA) dia.plusDays(1) else dia
        val inicio = LocalDateTime.of(fechaInicio, LocalTime.MIN).plusMinutes(h.dormirMinutos.toLong())
        return Noche(dia, inicio, inicio.plusMinutes(duracion.toLong()))
    }

    /** Las noches que pueden afectar a [ahora] (la de hoy, ayer, anteayer y mañana). */
    private fun cercanas(config: Config, ahora: LocalDateTime): List<Noche> {
        val hoy = ahora.toLocalDate()
        return (-2L..1L).mapNotNull { noche(config, hoy.plusDays(it)) }
    }

    /** En que fase estas ahora, y de que noche. */
    fun estado(config: Config, ahora: LocalDateTime): Pair<Fase, Noche?> {
        if (!config.activo) return Fase.LIBRE to null
        val noches = cercanas(config, ahora)
        noches.firstOrNull { !ahora.isBefore(it.inicio) && ahora.isBefore(it.fin) }?.let { return Fase.NOCHE to it }
        noches.firstOrNull { !ahora.isBefore(it.inicioTransicion) && ahora.isBefore(it.inicio) }
            ?.let { return Fase.TRANSICION to it }
        noches.firstOrNull { !ahora.isBefore(it.fin) && ahora.isBefore(it.finManana) }?.let { return Fase.MANANA to it }
        return Fase.LIBRE to null
    }

    fun fase(config: Config, ahora: LocalDateTime): Fase = estado(config, ahora).first

    /** true en transicion y mañana: redes y juegos bloqueados, sin saldo. */
    fun redesBloqueadas(fase: Fase): Boolean = fase == Fase.TRANSICION || fase == Fase.MANANA

    /** Minutos que faltan para dormir (redondeado hacia arriba), solo durante la transicion. */
    fun minutosParaDormir(config: Config, ahora: LocalDateTime): Long? {
        val (fase, noche) = estado(config, ahora)
        if (fase != Fase.TRANSICION || noche == null) return null
        val segundos = Duration.between(ahora, noche.inicio).seconds
        return (segundos + 59) / 60
    }

    /**
     * El aviso que corresponde a los minutos que faltan: con 25 min, el de 30.
     * El llamador avisa solo si es menor que el ultimo que ya dio esa noche.
     */
    fun umbralAviso(minutosRestantes: Long): Int? = AVISOS.filter { minutosRestantes <= it }.minOrNull()

    /**
     * true si ahora no se puede tocar el modo dormir: durante cualquier fase
     * o si faltan menos de 2 h para que empiece la transicion.
     */
    fun edicionBloqueada(config: Config, ahora: LocalDateTime): Boolean {
        if (!config.activo) return false
        if (fase(config, ahora) != Fase.LIBRE) return true
        val limite = ahora.plusMinutes(MINUTOS_EDICION_BLOQUEADA)
        return cercanas(config, ahora).any { it.inicioTransicion.isAfter(ahora) && !it.inicioTransicion.isAfter(limite) }
    }

    /** La ultima noche que ya termino (hace menos de 12 h): la que toca premiar por la mañana. */
    fun ultimaNocheTerminada(config: Config, ahora: LocalDateTime): Noche? {
        if (!config.activo) return null
        return cercanas(config, ahora)
            .filter { !ahora.isBefore(it.fin) && ahora.isBefore(it.fin.plusHours(12)) }
            .maxByOrNull { it.fin }
    }

    /**
     * Minutos de saldo que ganas por una noche.
     *  - Dejarlo cargando y boca abajo al empezar la noche: +10.
     *  - Noche limpia: +10, menos 5 por cada intento de usarlo (minimo 0).
     *    Si el bloqueo estuvo caido parte de la noche, no hay premio de noche limpia.
     */
    fun recompensa(cargandoBocaAbajo: Boolean, intentos: Int, vigilada: Boolean): Int {
        val carga = if (cargandoBocaAbajo) PREMIO_CARGANDO else 0
        val limpia = if (vigilada) (PREMIO_NOCHE_LIMPIA - CASTIGO_POR_INTENTO * intentos).coerceAtLeast(0) else 0
        return carga + limpia
    }

    /** Redes sociales y video: bloqueadas en la transicion y por la mañana (ademas de juegos y tus apps). */
    val REDES = setOf(
        "com.instagram.android",
        "com.instagram.barcelona",    // Threads
        "com.zhiliaoapp.musically",   // TikTok
        "com.ss.android.ugc.trill",   // TikTok (otras regiones)
        "com.facebook.katana",
        "com.twitter.android",        // X
        "com.google.android.youtube",
        "com.snapchat.android",
        "com.reddit.frontpage",
        "com.pinterest",
        "com.netflix.mediaclient",
        "tv.twitch.android.app"
    )

    /**
     * Siempre permitidas de noche: reloj (alarmas), telefono, contactos,
     * llamadas, emergencias y ventanas del sistema. El escritorio, el
     * marcador predeterminado y FocusZone se agregan desde Android.
     */
    val PERMITIDAS_SIEMPRE = setOf(
        "android",
        "com.android.systemui",
        "com.android.deskclock",
        "com.google.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.incallui",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.google.android.apps.safetyhub"
    )

    // --- Historial de noches (texto) ----------------------------------------

    /**
     * Lo que paso una noche, para estadisticas y para el saldo.
     * @param fechaPremio el dia en que se suman [minutosGanados] al saldo (el de despertar).
     */
    data class Resumen(
        val dia: LocalDate,
        val intentos: Int,
        val cargando: Boolean,
        val vigilada: Boolean,
        val minutosGanados: Int,
        val fechaPremio: LocalDate
    )

    /** Una noche por linea: fecha;intentos;cargando;vigilada;minutos;fechaPremio. */
    fun codificarHistorial(noches: List<Resumen>): String = noches.joinToString("\n") {
        listOf(
            it.dia, it.intentos, if (it.cargando) 1 else 0, if (it.vigilada) 1 else 0, it.minutosGanados, it.fechaPremio
        ).joinToString(";")
    }

    fun decodificarHistorial(texto: String?): List<Resumen> {
        if (texto.isNullOrBlank()) return emptyList()
        return texto.lines().mapNotNull { linea ->
            val p = linea.split(";")
            if (p.size != 6) return@mapNotNull null
            try {
                Resumen(LocalDate.parse(p[0]), p[1].toInt(), p[2] == "1", p[3] == "1", p[4].toInt(), LocalDate.parse(p[5]))
            } catch (e: Exception) {
                null
            }
        }
    }

    /** Minutos de premio que se suman al saldo del dia [fecha]. */
    fun premioDelDia(historial: List<Resumen>, fecha: LocalDate): Int =
        historial.filter { it.fechaPremio == fecha }.sumOf { it.minutosGanados }

    /** Agrega (o reemplaza) la noche y se queda con las [maximo] mas recientes. */
    fun agregarAlHistorial(historial: List<Resumen>, nueva: Resumen, maximo: Int = 14): List<Resumen> =
        (historial.filterNot { it.dia == nueva.dia } + nueva).sortedByDescending { it.dia }.take(maximo)
}
