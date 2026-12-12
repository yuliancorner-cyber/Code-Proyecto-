package com.focuszone.app.logica

/**
 * Proteccion del telefono: que pantallas de Ajustes (y parecidas) se permiten
 * mientras la proteccion esta activa.
 *
 * Idea: Ajustes queda cerrado salvo Wi-Fi, Bluetooth, datos/SIM, sonido,
 * pantalla y bateria. Asi no se puede tocar la VPN, el DNS privado (el filtro
 * de sitios), la accesibilidad (apagar FocusZone), la fecha y hora (trampa al
 * saldo), ni "Borrar datos" / desinstalar FocusZone.
 *
 * Como se reconoce una pantalla: por su titulo (el texto de mas arriba) y por
 * el nombre interno de la pantalla. Las pantallas de dentro de una seccion
 * permitida (p. ej. los detalles de una red Wi-Fi, cuyo titulo es el nombre de
 * la red) se permiten "por herencia" mientras no salgas de esa seccion.
 *
 * Sin nada de Android: probado en ReglasAjustesTest.
 */
object ReglasAjustes {

    enum class Veredicto {
        PERMITIR,

        /** Te saca de Ajustes. */
        BLOQUEAR,

        /** Intentabas desinstalar FocusZone: te saca y abre FocusZone. */
        BLOQUEAR_DESINSTALACION,

        /** La pantalla aun no termino de cargar (sin textos): volver a mirar en un instante. */
        ESPERAR
    }

    /**
     * @param titulos textos de mas arriba de la pantalla, de arriba a abajo
     *   (el titulo suele ser el primero).
     * @param tituloVentana el titulo que Android da a la ventana (a veces es
     *   el de la pantalla, a veces solo "Ajustes").
     * @param mencionaFocusZone la pantalla contiene el nombre "FocusZone"
     *   (solo se usa en el dialogo de desinstalar).
     * @param todosLosTextos todos los textos visibles: si alguno es una opcion
     *   peligrosa (p. ej. "DNS privado"), la pantalla se bloquea aunque su
     *   titulo no se reconozca.
     */
    data class Pantalla(
        val paquete: String,
        val clase: String?,
        val titulos: List<String>,
        val tituloVentana: String? = null,
        val mencionaFocusZone: Boolean = false,
        val todosLosTextos: List<String> = emptyList()
    )

    /** El resultado y si a partir de ahora estas dentro de una seccion permitida. */
    data class Resultado(val veredicto: Veredicto, val zonaPermitida: Boolean)

    // Apps que funcionan como Ajustes (Xiaomi reparte los ajustes en varias).
    private val PAQUETES_AJUSTES = setOf(
        "com.android.settings",
        "com.android.settings.intelligence",   // buscador de Ajustes
        "com.xiaomi.misettings",                // HyperOS: pantalla, sonido...
        "com.miui.securitycenter",              // Seguridad: info de apps, bateria
        "com.miui.powerkeeper"                  // ahorro de bateria por app
    )
    private val PAQUETES_PERMISOS = setOf(
        "com.google.android.permissioncontroller",
        "com.android.permissioncontroller"
    )
    private val PAQUETES_INSTALADOR = setOf(
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.miui.packageinstaller"
    )
    /** Dialogo "¿Permitir que X cree una VPN?": sin el, ninguna VPN nueva puede activarse. */
    private const val PAQUETE_DIALOGOS_VPN = "com.android.vpndialogs"
    private const val PAQUETE_CHROME = "com.android.chrome"

    /** Pantalla principal de Ajustes (la lista): se permite, solo es un menu. */
    private val CLASES_PRINCIPALES = setOf(
        "com.android.settings.Settings",
        "com.android.settings.MainSettings",
        "com.android.settings.MiuiSettings",
        "com.android.settings.homepage.SettingsHomepageActivity"
    )

    /** Titulo de la pantalla principal de Ajustes, por si su nombre interno es otro. */
    private val TITULOS_PRINCIPALES = setOf("ajustes", "configuración", "settings")

    /** Secciones permitidas, por titulo (en minusculas; español e ingles). */
    private val TITULOS_PERMITIDOS = setOf(
        // Wi-Fi y Bluetooth
        "wi-fi", "wifi", "wlan", "bluetooth",
        // Datos moviles / SIM
        "tarjetas sim y redes móviles", "tarjetas sim", "sim", "redes móviles", "red móvil",
        "datos móviles", "uso de datos", "red móvil y sim",
        "sim cards & mobile networks", "sim cards", "mobile network", "mobile networks",
        "mobile data", "data usage",
        // Sonido y pantalla
        "sonido y vibración", "sonidos y vibración", "sonido", "pantalla", "pantalla y brillo", "brillo",
        "sound & vibration", "sound", "display", "display & brightness", "brightness",
        // Bateria
        "batería", "ahorro de batería", "battery", "battery saver"
    )

    /** Pantallas prohibidas aunque vengas de una seccion permitida. */
    private val TITULOS_PROHIBIDOS = setOf(
        "vpn", "dns privado", "private dns",
        "accesibilidad", "accessibility",
        "aplicaciones", "apps", "administrar aplicaciones", "manage apps",
        "información de la aplicación", "info. de la aplicación", "app info",
        "fecha y hora", "date & time",
        "opciones de desarrollador", "developer options",
        "restablecer", "restablecer opciones", "reset options", "restablecimiento de fábrica", "factory reset",
        "copia de seguridad y restauración", "backup",
        "administradores de dispositivos", "apps de administración de dispositivos", "device admin apps",
        "conexión y uso compartido", "connection & sharing",
        "más opciones de conectividad", "more connectivity options", "más conexiones", "more connections",
        "contraseñas y seguridad", "passwords & security",
        "privacidad", "privacy", "permisos", "permissions",
        "usuarios", "users", "segundo espacio", "second space"
    )

    /**
     * Opciones que, si aparecen en cualquier parte de una pantalla (no solo en
     * el titulo), la hacen prohibida: ahi se cambia el filtro o se pone una VPN.
     */
    private val TEXTOS_DELATORES = setOf("dns privado", "private dns", "vpn")

    /**
     * "Bloqueo de aplicaciones" de Xiaomi: la pantalla que pide la clave al
     * abrir una app protegida es de la app Seguridad. Se permite siempre: solo
     * comprueba tu clave, desde ahi no se puede cambiar nada.
     */
    private const val PAQUETE_SEGURIDAD_XIAOMI = "com.miui.securitycenter"
    private val CLASES_CLAVE_APPS = listOf("confirmaccesscontrol", "applicationlock.confirm", "applock.confirm")
    private val TEXTOS_CLAVE_APPS = listOf(
        "introduce la contraseña", "introducir contraseña", "ingresa la contraseña", "ingresa tu contraseña",
        "introduce el pin", "ingresa el pin", "dibuja el patrón", "dibujar patrón", "dibuja tu patrón",
        "huella", "enter password", "enter pin", "draw pattern", "draw your pattern", "fingerprint"
    )

    /** true si es la pantalla de clave del bloqueo de apps de Xiaomi. */
    private fun esPantallaDeClave(pantalla: Pantalla, claseMin: String): Boolean {
        if (pantalla.paquete != PAQUETE_SEGURIDAD_XIAOMI) return false
        if (CLASES_CLAVE_APPS.any { it in claseMin }) return true
        val textos = (pantalla.titulos + pantalla.todosLosTextos).map(::normalizar)
        return textos.any { texto -> TEXTOS_CLAVE_APPS.any { it in texto } }
    }

    /** true si FocusZone debe mirar esta app mientras la proteccion este activa. */
    fun vigila(paquete: String): Boolean =
        paquete in PAQUETES_AJUSTES || paquete in PAQUETES_PERMISOS ||
            paquete in PAQUETES_INSTALADOR || paquete == PAQUETE_DIALOGOS_VPN || paquete == PAQUETE_CHROME

    /** true si es una app de Ajustes (para saber cuando "sales" de Ajustes). */
    fun esAjustes(paquete: String): Boolean = paquete in PAQUETES_AJUSTES

    fun evaluar(pantalla: Pantalla, zonaPermitida: Boolean): Resultado {
        val clase = pantalla.clase.orEmpty()
        val claseMin = clase.lowercase()
        return when (pantalla.paquete) {
            in PAQUETES_INSTALADOR ->
                if (pantalla.mencionaFocusZone) bloquear(Veredicto.BLOQUEAR_DESINSTALACION) else permitir(zonaPermitida)

            PAQUETE_DIALOGOS_VPN -> bloquear()

            // De Chrome solo se cierran sus ajustes (ahi se puede poner un DNS propio).
            PAQUETE_CHROME -> if ("settings" in claseMin) bloquear() else permitir(zonaPermitida)

            // Los dialogos de "¿Permitir camara?" de cualquier app siguen funcionando;
            // la gestion de permisos, no.
            in PAQUETES_PERMISOS ->
                if (clase.isEmpty() || "grantpermissions" in claseMin) permitir(zonaPermitida) else bloquear()

            in PAQUETES_AJUSTES -> evaluarAjustes(pantalla, clase, claseMin, zonaPermitida)

            else -> permitir(zonaPermitida)
        }
    }

    private fun evaluarAjustes(pantalla: Pantalla, clase: String, claseMin: String, zona: Boolean): Resultado {
        val arriba = pantalla.titulos.map { normalizar(it) }.filter { it.isNotEmpty() }
        val titulos = arriba + listOfNotNull(pantalla.tituloVentana?.let(::normalizar))
        val esPrincipal = clase in CLASES_PRINCIPALES ||
            (pantalla.paquete == "com.android.settings" && arriba.firstOrNull() in TITULOS_PRINCIPALES)
        val delatora = pantalla.todosLosTextos.any { normalizar(it) in TEXTOS_DELATORES }
        return when {
            esPrincipal -> Resultado(Veredicto.PERMITIR, zonaPermitida = false)
            // Clave del bloqueo de apps de Xiaomi: dejar pasar para poder abrir tus apps.
            esPantallaDeClave(pantalla, claseMin) && !delatora -> Resultado(Veredicto.PERMITIR, zonaPermitida = false)
            titulos.any { it in TITULOS_PROHIBIDOS } -> bloquear()
            delatora -> bloquear()
            titulos.any { it in TITULOS_PERMITIDOS } || "wifi" in claseMin || "bluetooth" in claseMin ->
                Resultado(Veredicto.PERMITIR, zonaPermitida = true)
            zona -> Resultado(Veredicto.PERMITIR, zonaPermitida = true)
            // Sin ningun texto todavia: en vez de decidir a ciegas, mirar otra vez enseguida.
            titulos.isEmpty() && pantalla.todosLosTextos.isEmpty() -> Resultado(Veredicto.ESPERAR, zona)
            else -> bloquear()
        }
    }

    private fun permitir(zona: Boolean) = Resultado(Veredicto.PERMITIR, zona)

    private fun bloquear(veredicto: Veredicto = Veredicto.BLOQUEAR) = Resultado(veredicto, zonaPermitida = false)

    /** "  Wi‑Fi " -> "wi-fi" (minusculas, sin espacios de mas, guiones normales). */
    fun normalizar(texto: String): String =
        texto.trim().lowercase()
            .replace('‑', '-').replace('‐', '-').replace('–', '-')
            .replace(Regex("\\s+"), " ")
}
