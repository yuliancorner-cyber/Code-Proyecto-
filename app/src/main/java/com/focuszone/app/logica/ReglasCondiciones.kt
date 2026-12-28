package com.focuszone.app.logica

import java.time.DayOfWeek
import java.time.LocalDateTime

/**
 * "Cuando bloquear": reglas de horario y/o lugar para el bloqueo de apps y
 * secciones.
 *
 *  - Sin reglas (o todas apagadas): el bloqueo funciona SIEMPRE, como antes.
 *  - Con reglas: solo bloquea cuando se cumple AL MENOS UNA. Fuera de ellas,
 *    las apps y secciones quedan libres sin gastar saldo.
 *  - Una regla con horario Y lugar exige las dos cosas a la vez.
 *  - Si no se sabe donde estas (ubicacion apagada, sin permiso...), cuenta
 *    como "dentro": si no, apagar la ubicacion seria una salida facil.
 *  - Las sesiones de estudio bloquean siempre (eso no pasa por aqui).
 *  - Desde la v1.7 cada regla puede tener SU PROPIA lista de apps y de
 *    secciones (p. ej. "Biblioteca": todo; "Tardes en casa": solo redes).
 *    Sin lista propia (null), la regla usa la lista general.
 *
 * Sin nada de Android: probado en ReglasCondicionesTest.
 */
object ReglasCondiciones {

    /** Radio del lugar, en metros. Menos de 100 m el GPS no es fiable. */
    const val RADIO_MINIMO = 100
    const val RADIO_MAXIMO = 500
    const val RADIO_POR_DEFECTO = 200

    /** Lo que FocusZone sabe de si estas dentro de un lugar. */
    enum class EstadoLugar { DENTRO, FUERA, DESCONOCIDO }

    /**
     * Franja horaria. Las horas van en minutos desde las 00:00 (8:30 = 510).
     * Si [inicioMinutos] > [finMinutos] la franja cruza la medianoche
     * (22:00-06:00): cuenta para el dia en que EMPIEZA. Si son iguales, es el
     * dia entero.
     */
    data class Horario(
        val dias: Set<DayOfWeek>,
        val inicioMinutos: Int,
        val finMinutos: Int
    )

    /** Un circulo en el mapa: centro (latitud, longitud) y radio en metros. */
    data class Lugar(val latitud: Double, val longitud: Double, val radioMetros: Int)

    /**
     * @param apps paquetes que bloquea esta regla; null = la lista general.
     * @param secciones secciones que bloquea esta regla; null = las generales.
     */
    data class Condicion(
        val id: Long,
        val nombre: String,
        val activa: Boolean = true,
        val horario: Horario? = null,
        val lugar: Lugar? = null,
        val apps: Set<String>? = null,
        val secciones: Set<Subventana>? = null
    )

    // --- Comprobacion activa de la ubicacion -------------------------------
    // Las geocercas de Google a veces no avisan al entrar (en Xiaomi, sobre
    // todo con la app en segundo plano). Por eso, ademas, FocusZone pregunta
    // la ubicacion cada pocos minutos y calcula la distancia al centro.

    /** Mas imprecisa que esto, una ubicacion no sirve para decir "estas fuera". */
    const val PRECISION_MAXIMA_METROS = 200

    /** Para decir "fuera" hay que estar al menos este margen mas alla del radio. */
    const val MARGEN_SALIDA_METROS = 50

    /**
     * Que dice una ubicacion medida sobre un lugar, o null si no basta para
     * saberlo (entonces se deja lo que se sabia antes).
     *  - Dentro del radio -> DENTRO (aunque la medida sea imprecisa: ante la
     *    duda, se bloquea).
     *  - Claramente lejos (mas alla del radio + la imprecision, y con una
     *    medida decente) -> FUERA.
     *  - En el borde -> null: evita que el estado salte a cada rato.
     */
    fun estadoPorDistancia(distanciaMetros: Double, precisionMetros: Double, radioMetros: Int): EstadoLugar? = when {
        distanciaMetros <= radioMetros -> EstadoLugar.DENTRO
        precisionMetros > PRECISION_MAXIMA_METROS -> null
        distanciaMetros > radioMetros + maxOf(precisionMetros, MARGEN_SALIDA_METROS.toDouble()) -> EstadoLugar.FUERA
        else -> null
    }

    /** Distancia en metros entre dos puntos del mapa (formula del haversine). */
    fun distanciaMetros(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val radioTierra = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2).let { it * it } +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2).let { it * it }
        return 2 * radioTierra * Math.asin(Math.sqrt(a.coerceIn(0.0, 1.0)))
    }

    /**
     * Las reglas cuyo lugar importa AHORA: encendidas, con lugar y dentro de
     * su horario (o sin horario). Fuera del horario da igual donde estes, asi
     * que no hace falta gastar bateria preguntando la ubicacion.
     */
    fun lugaresQueImportan(condiciones: List<Condicion>, ahora: LocalDateTime): List<Condicion> =
        vigentes(condiciones).filter { c -> c.lugar != null && (c.horario?.let { enHorario(it, ahora) } ?: true) }

    /** Una regla sirve si tiene algo que comprobar (y, si tiene horario, algun dia). */
    fun valida(c: Condicion): Boolean =
        (c.horario != null || c.lugar != null) && (c.horario == null || c.horario.dias.isNotEmpty())

    fun enHorario(h: Horario, ahora: LocalDateTime): Boolean {
        val minuto = ahora.hour * 60 + ahora.minute
        val hoy = ahora.dayOfWeek
        val ayer = hoy.minus(1)
        return when {
            h.inicioMinutos == h.finMinutos -> hoy in h.dias
            h.inicioMinutos < h.finMinutos -> hoy in h.dias && minuto >= h.inicioMinutos && minuto < h.finMinutos
            // Cruza la medianoche: la parte de la noche es de hoy, la de la madrugada, de ayer.
            else -> (hoy in h.dias && minuto >= h.inicioMinutos) || (ayer in h.dias && minuto < h.finMinutos)
        }
    }

    /** true si la regla se cumple ahora. [estadoLugar] solo importa si la regla tiene lugar. */
    fun cumple(c: Condicion, ahora: LocalDateTime, estadoLugar: EstadoLugar): Boolean {
        if (!c.activa || !valida(c)) return false
        val horarioOk = c.horario?.let { enHorario(it, ahora) } ?: true
        val lugarOk = c.lugar == null || estadoLugar != EstadoLugar.FUERA
        return horarioOk && lugarOk
    }

    /** Las reglas que cuentan (encendidas y completas). */
    fun vigentes(condiciones: List<Condicion>): List<Condicion> = condiciones.filter { it.activa && valida(it) }

    /**
     * true si el bloqueo de apps y secciones debe funcionar ahora.
     * [estado] dice, para cada regla con lugar (por su id), si estas dentro.
     */
    fun bloqueoVigente(
        condiciones: List<Condicion>,
        ahora: LocalDateTime,
        estado: (Long) -> EstadoLugar
    ): Boolean {
        val activas = vigentes(condiciones)
        if (activas.isEmpty()) return true
        return activas.any { cumple(it, ahora, estado(it.id)) }
    }

    /**
     * Lo que hay que bloquear ahora (apps o secciones, segun [propia]).
     *  - Sin reglas encendidas: la lista [general], siempre.
     *  - Con reglas: la union de las listas de las reglas que se cumplen
     *    ahora (cada una con la suya, o la general si no tiene propia).
     *    Si no se cumple ninguna: nada.
     */
    fun <T> listaVigente(
        condiciones: List<Condicion>,
        ahora: LocalDateTime,
        estado: (Long) -> EstadoLugar,
        general: Set<T>,
        propia: (Condicion) -> Set<T>?
    ): Set<T> {
        val activas = vigentes(condiciones)
        if (activas.isEmpty()) return general
        return activas.filter { cumple(it, ahora, estado(it.id)) }
            .flatMap { propia(it) ?: general }
            .toSet()
    }

    /**
     * Todo lo marcado en cualquier lista: la general y las propias de las
     * reglas encendidas. Lo que bloquean una sesion de estudio o un bloqueo rapido.
     */
    fun <T> todas(condiciones: List<Condicion>, general: Set<T>, propia: (Condicion) -> Set<T>?): Set<T> =
        general + vigentes(condiciones).flatMap { propia(it) ?: emptySet() }

    fun listaVigenteApps(c: List<Condicion>, ahora: LocalDateTime, estado: (Long) -> EstadoLugar, general: Set<String>) =
        listaVigente(c, ahora, estado, general) { it.apps }

    fun listaVigenteSecciones(c: List<Condicion>, ahora: LocalDateTime, estado: (Long) -> EstadoLugar, general: Set<Subventana>) =
        listaVigente(c, ahora, estado, general) { it.secciones }

    // --- Guardar como texto ----------------------------------------------
    // Una regla por linea (v2, desde la v1.7):
    //   v2;id;activa;dias;inicio;fin;lat;lon;radio;apps;secciones;nombre
    // ("-" si no tiene horario o lugar; "*" si usa la lista general; si no,
    // los paquetes o secciones separados por comas). El nombre va al final
    // para que pueda contener cualquier cosa salvo saltos de linea.
    // Las lineas viejas (v1, sin "v2;" ni listas) se siguen leyendo.

    private const val VERSION_2 = "v2"
    private const val LISTA_GENERAL = "*"

    fun codificar(condiciones: List<Condicion>): String = condiciones.joinToString("\n") { c ->
        val h = c.horario
        val l = c.lugar
        listOf(
            VERSION_2,
            c.id.toString(),
            if (c.activa) "1" else "0",
            h?.dias?.sorted()?.joinToString("") { it.value.toString() }?.ifEmpty { "0" } ?: "-",
            h?.inicioMinutos?.toString() ?: "-",
            h?.finMinutos?.toString() ?: "-",
            l?.latitud?.toString() ?: "-",
            l?.longitud?.toString() ?: "-",
            l?.radioMetros?.toString() ?: "-",
            c.apps?.sorted()?.joinToString(",") ?: LISTA_GENERAL,
            c.secciones?.map { it.name }?.sorted()?.joinToString(",") ?: LISTA_GENERAL,
            c.nombre.replace('\n', ' ').replace('\r', ' ')
        ).joinToString(";")
    }

    /** Lo contrario de [codificar]. Las lineas danadas se ignoran. */
    fun decodificar(texto: String?): List<Condicion> {
        if (texto.isNullOrBlank()) return emptyList()
        return texto.lines().mapNotNull { linea ->
            val v2 = linea.startsWith("$VERSION_2;")
            val p = if (v2) linea.removePrefix("$VERSION_2;").split(";", limit = 11) else linea.split(";", limit = 9)
            if (p.size < (if (v2) 11 else 9)) return@mapNotNull null
            try {
                val horario = if (p[2] == "-") null else Horario(
                    dias = p[2].mapNotNull { it.digitToIntOrNull()?.takeIf { d -> d in 1..7 }?.let(DayOfWeek::of) }.toSet(),
                    inicioMinutos = p[3].toInt().coerceIn(0, 24 * 60 - 1),
                    finMinutos = p[4].toInt().coerceIn(0, 24 * 60 - 1)
                )
                val lugar = if (p[5] == "-") null else Lugar(
                    latitud = p[5].toDouble(),
                    longitud = p[6].toDouble(),
                    radioMetros = p[7].toInt().coerceIn(RADIO_MINIMO, RADIO_MAXIMO)
                )
                if (v2) {
                    val apps = if (p[8] == LISTA_GENERAL) null else p[8].split(",").filter { it.isNotBlank() }.toSet()
                    val secciones = if (p[9] == LISTA_GENERAL) null else p[9].split(",").mapNotNull { nombre ->
                        Subventana.entries.firstOrNull { it.name == nombre }
                    }.toSet()
                    Condicion(p[0].toLong(), p[10], p[1] == "1", horario, lugar, apps, secciones)
                } else {
                    Condicion(p[0].toLong(), p[8], p[1] == "1", horario, lugar)
                }
            } catch (e: NumberFormatException) {
                null
            }
        }
    }
}
