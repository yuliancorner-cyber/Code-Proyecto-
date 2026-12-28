package com.focuszone.app.logica

/** Por que se cayo el bloqueo. */
enum class MotivoCaida {
    /** Algo forzo el cierre: limpieza de recientes, app Seguridad, "Forzar detencion"... */
    FORZADO,

    /** El sistema se quedo sin memoria. */
    MEMORIA,

    /** El sistema la mato de golpe, sin decir por que (memoria o limpieza). */
    GOLPE,

    /** Android la cerro por gastar demasiado (bateria, procesador). */
    CONSUMO,

    /** Un error de FocusZone. */
    FALLO,

    /** FocusZone se quedo colgada y Android la cerro. */
    COLGADA,

    /** Cambio un permiso de FocusZone (Android la cierra al quitarle uno). */
    PERMISO,

    /** El interruptor se apago con FocusZone abierta. */
    INTERRUPTOR,

    /** Android paro el servicio sin cerrar FocusZone. */
    PARADO,

    /** Android no da un motivo claro. */
    OTRO
}

/**
 * Una caida del bloqueo.
 * [hasta]: null = sigue caido; [ReglasCaidas.DESCONOCIDO] = volvio, pero no se sabe cuando.
 * [interruptorApagado]: ademas, Android apago el interruptor de accesibilidad.
 * [sola]: lo volvio a encender FocusZone.
 * [detalle]: el texto tecnico de Android (o del error), para poder investigarlo.
 */
data class Caida(
    val desde: Long,
    val hasta: Long?,
    val motivo: MotivoCaida,
    val interruptorApagado: Boolean = false,
    val sola: Boolean = false,
    val detalle: String = ""
)

/** Un cierre de FocusZone segun el registro de Android (ApplicationExitInfo). */
data class Cierre(val momento: Long, val codigo: Int, val detalle: String)

/**
 * El historial de caidas: la mas reciente primero.
 *
 * Sin nada de Android: probado en ReglasCaidasTest.
 */
object ReglasCaidas {

    const val DESCONOCIDO = 0L
    const val MAXIMO = 12
    private const val MAXIMO_DETALLE = 200

    /** Cierres iguales tan seguidos son la misma caida (p. ej. un error que se repite al arrancar). */
    private const val MISMA_CAIDA_MS = 10 * 60_000L

    /**
     * Traduce el codigo de Android (constantes REASON_* de ApplicationExitInfo).
     * null = no es una caida (se instalo una version nueva).
     */
    fun motivoDe(codigo: Int, detalle: String): MotivoCaida? = when {
        codigo == 16 || detalle.contains("installPackage", ignoreCase = true) -> null
        codigo == 2 -> MotivoCaida.GOLPE
        codigo == 3 -> MotivoCaida.MEMORIA
        codigo == 4 || codigo == 5 || codigo == 7 -> MotivoCaida.FALLO
        codigo == 6 -> MotivoCaida.COLGADA
        codigo == 8 -> MotivoCaida.PERMISO
        codigo == 9 -> MotivoCaida.CONSUMO
        codigo == 10 || codigo == 11 -> MotivoCaida.FORZADO
        else -> MotivoCaida.OTRO
    }

    /**
     * Añade los [cierres] que aun no se habian visto (posteriores a [ultimoVisto]).
     * [ultimaConexion]: cuando se conecto el servicio por ultima vez, o null si
     * aun no; sirve para cerrar una caida que Android registro tarde.
     */
    fun conCierres(
        caidas: List<Caida>,
        cierres: List<Cierre>,
        ultimoVisto: Long,
        interruptorApagado: Boolean,
        ultimaConexion: Long?
    ): List<Caida> {
        var lista = caidas
        var nuevas = 0
        cierres.filter { it.momento > ultimoVisto }.sortedBy { it.momento }.forEach { cierre ->
            val motivo = motivoDe(cierre.codigo, cierre.detalle) ?: return@forEach
            val anterior = lista.firstOrNull()
            if (anterior != null && anterior.hasta == null) {
                if (anterior.motivo == motivo && cierre.momento - anterior.desde < MISMA_CAIDA_MS) return@forEach
                lista = listOf(anterior.copy(hasta = DESCONOCIDO)) + lista.drop(1)
            }
            lista = listOf(Caida(cierre.momento, null, motivo, detalle = limpiar(cierre.detalle))) + lista
            nuevas++
        }
        if (nuevas == 0) return lista
        val ultima = lista.first()
        lista = listOf(
            if (ultimaConexion != null && ultimaConexion > ultima.desde) {
                ultima.copy(hasta = ultimaConexion)
            } else {
                ultima.copy(interruptorApagado = interruptorApagado)
            }
        ) + lista.drop(1)
        return lista.take(MAXIMO)
    }

    /** El bloqueo se ve caido ahora. Si ya habia una caida abierta, es la misma. */
    fun conParada(caidas: List<Caida>, ahora: Long, interruptorApagado: Boolean): List<Caida> {
        val abierta = caidas.firstOrNull()?.takeIf { it.hasta == null }
        return when {
            abierta == null -> {
                val motivo = if (interruptorApagado) MotivoCaida.INTERRUPTOR else MotivoCaida.PARADO
                (listOf(Caida(ahora, null, motivo, interruptorApagado)) + caidas).take(MAXIMO)
            }
            interruptorApagado && !abierta.interruptorApagado ->
                listOf(abierta.copy(interruptorApagado = true)) + caidas.drop(1)
            else -> caidas
        }
    }

    /** El servicio volvio a conectarse. */
    fun conVuelta(caidas: List<Caida>, ahora: Long, sola: Boolean): List<Caida> {
        val abierta = caidas.firstOrNull()?.takeIf { it.hasta == null } ?: return caidas
        return listOf(abierta.copy(hasta = ahora, sola = sola)) + caidas.drop(1)
    }

    // --- Guardado: una caida por linea ---------------------------------------

    fun aTexto(caidas: List<Caida>): String = caidas.joinToString("\n") {
        listOf(it.desde, it.hasta ?: "", it.motivo.name, it.interruptorApagado, it.sola, limpiar(it.detalle)).joinToString(";")
    }

    /** Las lineas que no se entiendan se ignoran. */
    fun deTexto(texto: String?): List<Caida> = texto.orEmpty().lines().mapNotNull { linea ->
        val partes = linea.split(";", limit = 6)
        if (partes.size < 6) return@mapNotNull null
        val desde = partes[0].toLongOrNull() ?: return@mapNotNull null
        val motivo = MotivoCaida.entries.firstOrNull { it.name == partes[2] } ?: return@mapNotNull null
        Caida(desde, partes[1].toLongOrNull(), motivo, partes[3].toBoolean(), partes[4].toBoolean(), partes[5])
    }

    /** En una sola linea y sin pasarse de largo. */
    fun limpiar(detalle: String): String = detalle.replace(Regex("\\s+"), " ").trim().take(MAXIMO_DETALLE)
}
