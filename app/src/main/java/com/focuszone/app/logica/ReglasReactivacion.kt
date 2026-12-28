package com.focuszone.app.logica

/**
 * Reglas para que FocusZone vuelva a encender sola su servicio de
 * accesibilidad cuando el sistema se lo apaga.
 *
 * Hay dos caidas distintas, y cada una se arregla de una forma:
 *  - DESACTIVADO: el interruptor esta apagado (Android lo apaga cuando algo
 *    fuerza el cierre de la app). Basta con encenderlo.
 *  - DETENIDO: el interruptor esta encendido pero el servicio no corre. Android
 *    lo tiene marcado como "caido" y no lo vuelve a arrancar hasta que el
 *    interruptor se apaga y se enciende. Eso es lo que hacemos.
 *
 * La lista de servicios encendidos es un texto "paquete/Clase:paquete/Clase".
 * Puede haber servicios de OTRAS apps: nunca se tocan.
 *
 * Sin nada de Android: probado en ReglasReactivacionTest.
 */
object ReglasReactivacion {

    /** Al arrancar, Android tarda un poco en conectar el servicio: no tocar nada hasta pasado este rato. */
    const val GRACIA_DETENIDO_MS = 45_000L

    /** Entre apagar y encender, para que Android se entere de los dos cambios. */
    const val PAUSA_APAGAR_ENCENDER_MS = 2_000L

    /** Mientras el bloqueo esta caido se comprueba mas a menudo que una vez por minuto. */
    const val INTERVALO_CAIDO_MS = 15_000L

    /** Si aguanta este rato funcionando, se olvidan los intentos anteriores. */
    const val ESTABLE_MS = 5 * 60_000L

    /** Encender es inofensivo: se insiste rapido al principio y luego cada minuto. */
    private const val INTENTOS_RAPIDOS = 5
    private const val ESPERA_RAPIDA_MS = 10_000L
    private const val ESPERA_LENTA_MS = 60_000L

    /**
     * Apagar y encender: si no sirve, cada vez se espera mas (1, 5, 15 y 30 min),
     * para no entrar en bucle si el servicio fallara nada mas arrancar.
     */
    private val ESPERAS_REINICIO_MS = listOf(1, 5, 15, 30).map { it * 60_000L }

    enum class Accion { NADA, ENCENDER, REINICIAR }

    /**
     * Que hacer ahora.
     * [caidoMs]: cuanto lleva caido. [intentos]: cuantos van sin exito.
     * [desdeUltimoIntentoMs]: tiempo desde el ultimo, o null si no hubo.
     */
    fun decidir(
        estado: ReglasGuardian.Estado,
        caidoMs: Long,
        intentos: Int,
        desdeUltimoIntentoMs: Long?
    ): Accion = when (estado) {
        ReglasGuardian.Estado.SIN_APPS, ReglasGuardian.Estado.FUNCIONANDO -> Accion.NADA
        ReglasGuardian.Estado.DESACTIVADO -> {
            val espera = if (intentos < INTENTOS_RAPIDOS) ESPERA_RAPIDA_MS else ESPERA_LENTA_MS
            if (yaToca(desdeUltimoIntentoMs, espera)) Accion.ENCENDER else Accion.NADA
        }
        ReglasGuardian.Estado.DETENIDO -> {
            val espera = ESPERAS_REINICIO_MS[(intentos - 1).coerceIn(0, ESPERAS_REINICIO_MS.lastIndex)]
            if (caidoMs >= GRACIA_DETENIDO_MS && yaToca(desdeUltimoIntentoMs, espera)) Accion.REINICIAR else Accion.NADA
        }
    }

    private fun yaToca(desdeUltimoMs: Long?, esperaMs: Long): Boolean = desdeUltimoMs == null || desdeUltimoMs >= esperaMs

    fun contiene(lista: String?, servicio: String): Boolean =
        separar(lista).any { completo(it) == completo(servicio) }

    /** La lista con nuestro servicio (al final), sin tocar los demas. */
    fun agregar(lista: String?, servicio: String): String =
        if (contiene(lista, servicio)) lista.orEmpty() else (separar(lista) + servicio).joinToString(":")

    /** La lista sin nuestro servicio, sin tocar los demas. */
    fun quitar(lista: String?, servicio: String): String =
        separar(lista).filter { completo(it) != completo(servicio) }.joinToString(":")

    private fun separar(lista: String?): List<String> = lista.orEmpty().split(':').filter { it.isNotBlank() }

    /** "com.app/.Clase" es la forma corta de "com.app/com.app.Clase". */
    private fun completo(servicio: String): String {
        val paquete = servicio.substringBefore('/')
        val clase = servicio.substringAfter('/', "")
        return if (clase.startsWith(".")) "$paquete/$paquete$clase" else servicio
    }
}
