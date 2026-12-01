package com.focuszone.app.logica

import com.focuszone.app.logica.ReglasAjustes.Pantalla
import com.focuszone.app.logica.ReglasAjustes.Veredicto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglasAjustesTest {

    private fun ajustes(clase: String?, vararg titulos: String) =
        Pantalla("com.android.settings", clase, titulos.toList())

    private fun veredicto(p: Pantalla, zona: Boolean = false) = ReglasAjustes.evaluar(p, zona).veredicto

    @Test
    fun vigilaAjustesYNoOtrasApps() {
        assertTrue(ReglasAjustes.vigila("com.android.settings"))
        assertTrue(ReglasAjustes.vigila("com.android.vpndialogs"))
        assertFalse(ReglasAjustes.vigila("com.whatsapp"))
    }

    @Test
    fun laListaPrincipalSePermite() {
        val r = ReglasAjustes.evaluar(ajustes("com.android.settings.MainSettings", "Ajustes", "Wi-Fi"), zonaPermitida = true)
        assertEquals(Veredicto.PERMITIR, r.veredicto)
        // Volver a la lista cierra la seccion en la que estabas.
        assertFalse(r.zonaPermitida)
    }

    @Test
    fun wifiYBluetoothSePermitenYAbrenZona() {
        val r = ReglasAjustes.evaluar(ajustes("com.android.settings.SubSettings", "Wi‑Fi"), false)
        assertEquals(Veredicto.PERMITIR, r.veredicto)
        assertTrue(r.zonaPermitida)
        assertEquals(Veredicto.PERMITIR, veredicto(ajustes("com.android.settings.SubSettings", "Bluetooth")))
    }

    @Test
    fun seccionesElegidasSePermiten() {
        listOf("Tarjetas SIM y redes móviles", "Sonido y vibración", "Pantalla", "Batería").forEach {
            assertEquals(it, Veredicto.PERMITIR, veredicto(ajustes("com.android.settings.SubSettings", it)))
        }
    }

    @Test
    fun porClaseDeWifi() {
        assertEquals(Veredicto.PERMITIR, veredicto(ajustes("com.android.settings.wifi.WifiSettingsActivity")))
    }

    @Test
    fun detallesDeUnaRedSePermitenPorHerencia() {
        val red = ajustes("com.android.settings.SubSettings", "MiCasa_5G")
        assertEquals(Veredicto.PERMITIR, veredicto(red, zona = true))
        // La misma pantalla sin venir de Wi-Fi: desconocida, bloqueada.
        assertEquals(Veredicto.BLOQUEAR, veredicto(red, zona = false))
    }

    @Test
    fun loPeligrosoSeBloqueaSiempre() {
        listOf("VPN", "DNS privado", "Accesibilidad", "Fecha y hora", "Opciones de desarrollador", "Conexión y uso compartido")
            .forEach { assertEquals(it, Veredicto.BLOQUEAR, veredicto(ajustes("com.android.settings.SubSettings", it), zona = true)) }
    }

    @Test
    fun pantallaDesconocidaSeBloquea() {
        assertEquals(Veredicto.BLOQUEAR, veredicto(ajustes("com.android.settings.SubSettings", "Ajustes adicionales")))
    }

    @Test
    fun infoDeAppsDeXiaomiSeBloquea() {
        val p = Pantalla("com.miui.securitycenter", "com.miui.appmanager.ApplicationsDetailsActivity", listOf("FocusZone"))
        assertEquals(Veredicto.BLOQUEAR, veredicto(p))
    }

    @Test
    fun bateriaDeXiaomiSePermite() {
        val p = Pantalla("com.miui.securitycenter", "com.miui.powercenter.PowerMainActivity", listOf("Batería"))
        assertEquals(Veredicto.PERMITIR, veredicto(p))
    }

    @Test
    fun desinstalarFocusZoneSeBloqueaYOtrasAppsNo() {
        val focus = Pantalla("com.google.android.packageinstaller", null, emptyList(), mencionaFocusZone = true)
        assertEquals(Veredicto.BLOQUEAR_DESINSTALACION, veredicto(focus))
        val otra = Pantalla("com.google.android.packageinstaller", null, emptyList(), mencionaFocusZone = false)
        assertEquals(Veredicto.PERMITIR, veredicto(otra))
    }

    @Test
    fun noSePuedeActivarOtraVpn() {
        assertEquals(Veredicto.BLOQUEAR, veredicto(Pantalla("com.android.vpndialogs", "com.android.vpndialogs.ConfirmDialog", emptyList())))
    }

    @Test
    fun dialogosDePermisoSiguenFuncionando() {
        val dialogo = Pantalla("com.google.android.permissioncontroller", "com.android.permissioncontroller.permission.ui.GrantPermissionsActivity", emptyList())
        assertEquals(Veredicto.PERMITIR, veredicto(dialogo))
        val gestion = Pantalla("com.google.android.permissioncontroller", "com.android.permissioncontroller.permission.ui.ManagePermissionsActivity", emptyList())
        assertEquals(Veredicto.BLOQUEAR, veredicto(gestion))
    }

    @Test
    fun chromeSoloBloqueaSusAjustes() {
        assertEquals(Veredicto.BLOQUEAR, veredicto(Pantalla("com.android.chrome", "org.chromium.chrome.browser.settings.SettingsActivity", emptyList())))
        assertEquals(Veredicto.PERMITIR, veredicto(Pantalla("com.android.chrome", "org.chromium.chrome.browser.ChromeTabbedActivity", emptyList())))
    }

    @Test
    fun principalReconocidaPorSuTitulo() {
        val r = ReglasAjustes.evaluar(ajustes("com.android.settings.OtraClase", "Ajustes", "Wi-Fi"), zonaPermitida = true)
        assertEquals(Veredicto.PERMITIR, r.veredicto)
        assertFalse(r.zonaPermitida)
    }

    @Test
    fun tituloDeVentanaGenericoNoAbreNada() {
        // Muchas pantallas internas se llaman "Ajustes" como ventana: eso no las hace la principal.
        val vpn = Pantalla("com.android.settings", "com.android.settings.SubSettings", listOf("VPN"), tituloVentana = "Ajustes")
        assertEquals(Veredicto.BLOQUEAR, veredicto(vpn, zona = true))
        val desconocida = Pantalla("com.android.settings", "com.android.settings.SubSettings", listOf("Huella"), tituloVentana = "Ajustes")
        assertEquals(Veredicto.BLOQUEAR, veredicto(desconocida))
        // Pero si la ventana se llama como una seccion permitida, vale.
        val wifi = Pantalla("com.android.settings", "com.android.settings.SubSettings", emptyList(), tituloVentana = "Wi-Fi")
        assertEquals(Veredicto.PERMITIR, veredicto(wifi))
    }

    @Test
    fun masOpcionesDeConectividadSeBloquea() {
        val p = ajustes("com.android.settings.SubSettings", "Más opciones de conectividad")
        assertEquals(Veredicto.BLOQUEAR, veredicto(p, zona = true))
    }

    @Test
    fun pantallaConDnsPrivadoEnCualquierParteSeBloquea() {
        // Titulo desconocido pero con la opcion "DNS privado" dentro, aunque vengas de Wi-Fi.
        val p = Pantalla(
            "com.android.settings", "com.android.settings.SubSettings", listOf("Otras"),
            todosLosTextos = listOf("Otras", "Impresión", "DNS privado", "Automático")
        )
        assertEquals(Veredicto.BLOQUEAR, veredicto(p, zona = true))
    }

    @Test
    fun laListaPrincipalPuedeMencionarVpnSinBloquearse() {
        val p = Pantalla(
            "com.android.settings", "com.android.settings.MainSettings", listOf("Ajustes"),
            todosLosTextos = listOf("Ajustes", "Wi-Fi", "VPN")
        )
        assertEquals(Veredicto.PERMITIR, veredicto(p))
    }

    @Test
    fun pantallaSinCargarEspera() {
        assertEquals(Veredicto.ESPERAR, veredicto(Pantalla("com.android.settings", null, emptyList())))
    }
}
