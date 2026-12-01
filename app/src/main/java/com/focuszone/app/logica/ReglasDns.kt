package com.focuszone.app.logica

/**
 * Cuando hay que devolver el DNS privado (el filtro de sitios) a su sitio.
 *
 * Android guarda el DNS privado en dos ajustes: el modo ("off",
 * "opportunistic" = automatico, "hostname" = un proveedor concreto) y el
 * nombre del proveedor (p. ej. "abc123.dns.nextdns.io").
 *
 * Sin nada de Android: probado en ReglasDnsTest.
 */
object ReglasDns {

    const val MODO_PROVEEDOR = "hostname"

    /**
     * @param fijado el proveedor que elegiste como filtro (null = aun no fijaste ninguno).
     * @param proteccionVigente la proteccion del telefono esta activa y sin pausa.
     */
    fun hayQueRestaurar(modo: String?, proveedor: String?, fijado: String?, proteccionVigente: Boolean): Boolean {
        if (!proteccionVigente || fijado.isNullOrBlank()) return false
        return modo != MODO_PROVEEDOR || !proveedor.equals(fijado, ignoreCase = true)
    }
}
