package com.focuszone.app.logica

/**
 * "Bloqueo rapido": desde el panel de ajustes rapidos (la cortina de arriba)
 * bloqueas todo lo marcado durante un rato, como en una sesion de estudio
 * pero sin contar como estudio ni dar saldo.
 *
 * NO se puede cancelar: esa es la gracia (protege del impulso de un rato
 * despues). Si se puede ALARGAR: pedir mas tiempo lo suma al final.
 *
 * Sin nada de Android: probado en ReglasBloqueoRapidoTest.
 */
object ReglasBloqueoRapido {

    /** Opciones del menu, en minutos. */
    val DURACIONES_MINUTOS = listOf(30, 60, 120)

    /**
     * Tope: como mucho este rato por delante, por mucho que alargues (para
     * no encerrarte un dia entero por error).
     */
    const val MAXIMO_MINUTOS = 8 * 60

    fun activo(hastaMillis: Long, ahoraMillis: Long): Boolean = ahoraMillis < hastaMillis

    /**
     * El nuevo final al pedir [minutos] mas. Si ya estaba activo, se suman al
     * final; si no, empiezan ahora. Nunca acorta un bloqueo en marcha.
     */
    fun alargar(hastaMillis: Long, ahoraMillis: Long, minutos: Int): Long {
        val base = maxOf(hastaMillis, ahoraMillis)
        val tope = ahoraMillis + MAXIMO_MINUTOS * 60_000L
        return minOf(base + minutos * 60_000L, tope).coerceAtLeast(hastaMillis)
    }

    /** Minutos que faltan, redondeando hacia arriba (0 si ya acabo). */
    fun minutosRestantes(hastaMillis: Long, ahoraMillis: Long): Int =
        if (!activo(hastaMillis, ahoraMillis)) 0 else ((hastaMillis - ahoraMillis + 59_999L) / 60_000L).toInt()
}
