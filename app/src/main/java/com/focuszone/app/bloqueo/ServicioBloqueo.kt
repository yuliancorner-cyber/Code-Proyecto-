package com.focuszone.app.bloqueo

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.app.KeyguardManager
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.focuszone.app.MainActivity
import com.focuszone.app.R
import com.focuszone.app.logica.MotorSoloChats
import com.focuszone.app.logica.ReglasDormir
import com.focuszone.app.logica.ReglasAjustes
import com.focuszone.app.logica.ReglasPalabras
import com.focuszone.app.logica.ReglasSubventanas
import com.focuszone.app.logica.Subventana
import com.focuszone.app.logica.VistaApp
import com.focuszone.app.sesion.SesionActual
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId

/**
 * Servicio de accesibilidad que bloquea las apps distractoras.
 *
 * Que es un servicio de accesibilidad: una pieza que Android creo para ayudar
 * a personas con discapacidad (lectores de pantalla, por ejemplo). Recibe
 * avisos de lo que pasa en pantalla. Por eso es tan potente y Android exige
 * activarlo a mano.
 *
 * Que usamos de el:
 *  - En todas las apps: SOLO el nombre del paquete de la app que se abrio.
 *  - En WhatsApp e Instagram, y solo si marcaste alguna de sus secciones:
 *    la estructura de la pantalla (nombres internos de los elementos y cual
 *    pestaña esta seleccionada) para saber si estas en Reels, Historias o
 *    Novedades. Nunca el texto de los mensajes ni lo que escribes.
 *
 * Modo dormir (ver ReglasDormir), antes que todo lo demas:
 *  - De noche: cualquier app no permitida -> al inicio y pantalla bloqueada.
 *  - En la transicion y por la mañana: redes, juegos y tus apps, cerradas sin saldo.
 *
 * Reglas, cuando abres una app de tu lista o una seccion marcada:
 *  1. Hay una sesion de estudio en marcha -> bloqueada siempre (vuelves a la sesion).
 *  2. Tienes reglas de horario/lugar y ahora no se cumple ninguna -> libre
 *     (se vuelve a mirar cada rato, por si empieza el horario o llegas al lugar).
 *  3. Tienes una ventana de desbloqueo abierta -> se permite, y se programa
 *     una revision para cuando la ventana se acabe.
 *  4. Si no -> bloqueada; FocusZone te ofrece gastar saldo para desbloquear.
 */
class ServicioBloqueo : AccessibilityService() {

    companion object {
        private const val TAG = "ServicioBloqueo"

        /** Palabras de los ids que interesan en el diagnostico (el resto es ruido). */
        private val PISTAS_DIAGNOSTICO = listOf(
            "reel", "clip", "status", "newsletter", "update", "tab", "story",
            "direct", "inbox", "thread", "message", "feed"
        )

        /**
         * Espera entre "pulsar inicio" y abrir FocusZone. Android ejecuta el
         * "inicio" con un pequeno retraso: si abrimos FocusZone de inmediato,
         * a veces el inicio llega DESPUES y la tapa (solo se veia el escritorio).
         */
        private const val RETRASO_ABRIR_FOCUSZONE_MS = 400L

        /** Espera entre cada "atras" al salir de una seccion (deja que la app reaccione). */
        private const val RETRASO_ATRAS_MS = 200L

        /**
         * WhatsApp e Instagram cambian la pantalla muchas veces por segundo (un
         * reel en marcha, por ejemplo): miramos como mucho una vez cada este rato.
         */
        private const val RETRASO_ESCANEO_MS = 200L

        /**
         * Con "solo chats", mientras estas en Instagram se mira la pantalla
         * cada este rato aunque Instagram no avise de cambios (pasando reels,
         * por ejemplo, a veces no avisa).
         */
        private const val INTERVALO_SOLO_CHATS_MS = 300L

        /**
         * Los navegadores cambian la pantalla sin parar mientras cargan o
         * desplazas: la direccion se mira como mucho una vez cada este rato.
         */
        private const val RETRASO_ESCANEO_NAVEGADOR_MS = 500L

        /** En el navegador: tras volver atras por una palabra, esperar este rato (la pagina cambia). */
        private const val PAUSA_TRAS_PALABRA_MS = 1_500L

        /** Si una palabra vuelve a salir tantas veces seguidas (en [VENTANA_PALABRAS_MS]), al inicio. */
        private const val MAX_ATRAS_PALABRA = 3
        private const val VENTANA_PALABRAS_MS = 8_000L

        /** Momentos en que se mira que app quedo a la vista tras usar el panel de ajustes rapidos. */
        private val ESPERAS_CIERRE_PANEL_MS = listOf(500L, 1_500L, 3_000L, 6_000L)

        /** Tras sacarte de una seccion, no volver a mirar en este rato (la app aun se esta cerrando). */
        private const val PAUSA_TRAS_BLOQUEO_MS = 2_500L

        /**
         * Tras sacarte de Ajustes, esperar este rato antes de volver a mirar
         * (Android aun esta cerrandolo). Corto, para que no de tiempo a tocar nada.
         */
        private const val PAUSA_TRAS_BLOQUEO_AJUSTES_MS = 500L

        /** Cuantos textos de arriba de la pantalla se usan para reconocer su titulo. */
        private const val TEXTOS_TITULO = 2

        /**
         * En Ajustes hay que reaccionar casi al instante (no da tiempo a tocar
         * nada): se mira la pantalla en cuanto aparece y tras cada cambio.
         */
        private const val RETRASO_ESCANEO_AJUSTES_MS = 50L

        /** Pantalla de Ajustes aun sin cargar: reintentos antes de bloquearla por si acaso. */
        private const val ESPERA_AJUSTES_MS = 100L
        private const val MAX_ESPERAS_AJUSTES = 10

        /**
         * Fuera de horario/lugar, mientras sigas en una app bloqueada, se
         * vuelve a mirar cada este rato (por si empieza el horario o llegas).
         */
        private const val REVISION_CONDICIONES_MS = 30_000L

        /**
         * Con el modo dormir encendido, cada este rato se mira la app en
         * pantalla aunque no cambie (por si empieza la noche con ella abierta).
         */
        private const val REVISION_DORMIR_MS = 30_000L

        /**
         * Tras sacarte de una app, mirar en estos momentos si quedo su video en
         * una ventana flotante ("imagen en imagen"): la animacion tarda un poco.
         */
        private val ESPERAS_VENTANA_FLOTANTE_MS = listOf(700L, 2_000L)

        /** Entre "ir al inicio" y bloquear la pantalla: asi al desbloquear apareces en el inicio. */
        private const val RETRASO_BLOQUEO_PANTALLA_MS = 300L

        /** Tope de elementos a revisar por pantalla, para no gastar bateria. */
        private const val MAX_NODOS = 1_500

        /**
         * Enlaces que abren directamente la bandeja de mensajes de Instagram.
         * Se prueban en orden: si Instagram cambia uno, queda el otro.
         */
        private val ENLACES_CHATS_INSTAGRAM = listOf(
            "instagram://direct-inbox",
            "https://www.instagram.com/direct/inbox/"
        )

        private val _funcionando = MutableStateFlow(false)

        /**
         * true mientras Android tiene este servicio realmente en marcha.
         * Puede estar "activado" en Ajustes pero detenido (p. ej. si el sistema
         * lo mato para ahorrar bateria): asi la app lo detecta y te avisa.
         */
        val funcionando: StateFlow<Boolean> = _funcionando.asStateFlow()

        /** El servicio en marcha (para pedirle una revision desde fuera). */
        @Volatile
        private var instancia: ServicioBloqueo? = null

        /**
         * Al empezar un bloqueo rapido desde el panel de ajustes rapidos: si
         * detras del panel habia una app bloqueada, te saca. Se mira varias
         * veces porque el panel y su menu tardan en cerrarse.
         */
        fun revisarAlCerrarPanel() {
            val servicio = instancia ?: return
            ESPERAS_CIERRE_PANEL_MS.forEach { servicio.manejador.postDelayed(servicio.revisarLoQueSeVe, it) }
        }
    }

    private val manejador = Handler(Looper.getMainLooper())
    private var ultimoAvisoMs = 0L

    /** Ultima app "de verdad" en pantalla (sin contar teclado ni barra del sistema). */
    private var paqueteActual: String? = null

    /** Ultima pantalla interna (Activity) de esa app, p. ej. "...StatusPlaybackActivity". */
    private var claseActual: String? = null

    private var escaneoPendiente = false
    private var ultimoBloqueoPalabraMs = 0L
    private var atrasPorPalabraSeguidos = 0
    private var ultimoBloqueoSeccionMs = 0L
    private val motorSoloChats = MotorSoloChats()

    /** Seccion por la que esta puesta la cortina: "solo chats" o "inicio". */
    private var seccionCortina = Subventana.INSTAGRAM_SOLO_CHATS

    // --- Proteccion de Ajustes ---
    /** Estas dentro de una seccion permitida de Ajustes (Wi-Fi, Bluetooth...). */
    private var zonaAjustes = false

    /** Titulo que Android dio a la ultima ventana (suele ser el de la pantalla). */
    private var tituloVentana: String? = null
    private var ultimoBloqueoAjustesMs = 0L
    private var esperasAjustes = 0

    /** Si alguien cambia el DNS privado, lo devuelve al filtro (ver FiltroDns). */
    private var vigilanteDns: ContentObserver? = null

    /** Tapa Instagram fuera de los chats (ver CortinaSoloChats). */
    private val cortina by lazy {
        CortinaSoloChats(
            servicio = this,
            onIrAChats = { sinCaerse { paqueteActual?.let { volverAChats(it, MotorSoloChats.Redireccion.BOTON_MENSAJES) } } },
            onDesbloquear = {
                sinCaerse {
                    dejarInstagram()
                    SolicitudDesbloqueo.pedir(ReglasSubventanas.PAQUETE_INSTAGRAM, seccionCortina)
                    salirYMostrarFocusZone()
                }
            },
            onSalir = {
                sinCaerse {
                    dejarInstagram()
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            }
        )
    }

    /** Al acabarse la ventana de desbloqueo: si sigues en una app bloqueada, te saca. */
    private val revisarAlExpirar = Runnable {
        // Si el video seguia en una ventana flotante, tambien se cierra.
        sinCaerse { cerrarVentanasFlotantes() }
        val paquete = paqueteActual ?: return@Runnable
        sinCaerse { revisar(paquete) }
    }

    /** Fuera de horario/lugar: vuelve a mirar por si ya toca bloquear. */
    private val revisarCondiciones = Runnable {
        val paquete = paqueteActual ?: return@Runnable
        sinCaerse { revisar(paquete) }
    }

    /** Modo dormir: revision periodica de la app en pantalla. */
    private val vigilanciaDormir = object : Runnable {
        override fun run() {
            sinCaerse {
                val paquete = paqueteActual
                if (ModoDormir.activo(this@ServicioBloqueo) &&
                    ModoDormir.fase(this@ServicioBloqueo) != ReglasDormir.Fase.LIBRE
                ) {
                    paquete?.let { revisar(it) }
                    // Por si empezo la noche con un video en ventana flotante.
                    cerrarVentanasFlotantes()
                }
            }
            manejador.postDelayed(this, REVISION_DORMIR_MS)
        }
    }

    /** Cierra las ventanas flotantes de apps que ahora deben estar bloqueadas. */
    private val revisarFlotantes = Runnable { sinCaerse { cerrarVentanasFlotantes() } }

    private val bloquearPantalla = Runnable {
        sinCaerse {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }
    }

    private val escaneo = Runnable {
        escaneoPendiente = false
        sinCaerse {
            val paquete = paqueteActual
            if (paquete != null && ReglasAjustes.vigila(paquete) && ProteccionTelefono.vigente(this)) {
                revisarAjustes(paquete)
            } else if (paquete != null && PalabrasBloqueadas.esNavegador(this, paquete)) {
                revisarNavegador(paquete)
            } else {
                escanearSecciones()
            }
        }
    }

    /**
     * Mira que app esta de verdad en pantalla, sin fiarse de [paqueteActual]:
     * el menu del panel de ajustes rapidos es una ventana de FocusZone, y al
     * cerrarse Android no siempre avisa de que vuelves a la app de detras.
     */
    private val revisarLoQueSeVe = Runnable {
        sinCaerse {
            val raiz = rootInActiveWindow
            val paquete = raiz?.packageName?.toString()
            raiz?.let(::reciclar)
            if (paquete != null && !esVentanaDelSistema(paquete)) {
                if (paquete != paqueteActual) claseActual = null
                paqueteActual = paquete
                revisar(paquete)
            }
        }
    }

    private val irAInicio = Runnable {
        sinCaerse {
            performGlobalAction(GLOBAL_ACTION_HOME)
            manejador.postDelayed(abrirFocusZone, RETRASO_ABRIR_FOCUSZONE_MS)
        }
    }

    private val abrirFocusZone = Runnable {
        sinCaerse {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        _funcionando.value = true
        instancia = this
        sinCaerse { RegistroCaidas.anotarConexion(this, sola = ReactivadorAccesibilidad.tomarReactivacion()) }
        // Si el guardian no estaba corriendo (p. ej. tras un reinicio), lo arranca.
        ServicioGuardian.iniciar(this)
        // Por si instalaste otro navegador desde la ultima vez.
        PalabrasBloqueadas.olvidarNavegadores()
        vigilanteDns = FiltroDns.vigilarCambios(this, manejador)
        FiltroDns.restaurarSiHaceFalta(this)
        manejador.removeCallbacks(vigilanciaDormir)
        manejador.postDelayed(vigilanciaDormir, REVISION_DORMIR_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        // Cambio en la lista de ventanas (p. ej. aparecio una "imagen en imagen").
        // Estos avisos a veces no traen paquete: se atienden antes.
        if (event.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            manejador.removeCallbacks(revisarFlotantes)
            manejador.postDelayed(revisarFlotantes, 300L)
            return
        }
        val paquete = event.packageName?.toString() ?: return
        // Los avisos de la propia cortina no son "cambiaste de app".
        if (paquete == packageName && cortina.visible) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (esVentanaDelSistema(paquete)) return
                // Saliste de Instagram (inicio, otra app...): fuera cortina.
                if (paquete != ReglasSubventanas.PAQUETE_INSTAGRAM) quitarCortina()
                if (paquete != paqueteActual) claseActual = null
                paqueteActual = paquete
                if (!ReglasAjustes.esAjustes(paquete)) zonaAjustes = false
                tituloVentana = event.text.joinToString(" ").takeIf { it.isNotBlank() }
                // Los menus y dialogos tambien llegan aqui con clases como
                // "android.widget.FrameLayout": esos no son una pantalla nueva.
                val clase = event.className?.toString()
                if (clase != null && !clase.startsWith("android.")) claseActual = clase
                sinCaerse { revisar(paquete) }
            }
            // Algo cambio dentro de la pantalla (otra pestaña, se abrio un reel...).
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (paquete != paqueteActual) return
                val ajustes = ReglasAjustes.esAjustes(paquete) && ProteccionTelefono.vigente(this)
                if (ajustes) {
                    programarEscaneo(RETRASO_ESCANEO_AJUSTES_MS)
                } else if (ReglasSubventanas.vigila(paquete)) {
                    programarEscaneo()
                } else if (PalabrasBloqueadas.esNavegador(this, paquete) && PalabrasBloqueadas.vigentes(this)) {
                    // Cambio la pagina (o la barra de direcciones): mirar la direccion.
                    programarEscaneo(RETRASO_ESCANEO_NAVEGADOR_MS)
                }
            }
        }
    }

    /**
     * Un error aqui cerraria la app entera, y Android desactivaria el servicio
     * hasta que lo vuelvas a encender a mano. Mejor anotarlo y seguir vivos.
     */
    private inline fun sinCaerse(accion: () -> Unit) {
        try {
            accion()
        } catch (e: Exception) {
            Log.e(TAG, "Error en el servicio de bloqueo", e)
        }
    }

    private fun revisar(paquete: String) {
        // Modo dormir: manda sobre todo lo demas.
        val (fase, noche) = ModoDormir.estado(this)
        if (fase == ReglasDormir.Fase.NOCHE && noche != null) {
            if (!ModoDormir.permitidaDeNoche(this, paquete)) bloquearNoche(noche)
            return
        }
        if (ReglasDormir.redesBloqueadas(fase) && ModoDormir.esRedOJuego(this, paquete)) {
            aplicarReglas(paquete, seccion = null)
            return
        }
        // Proteccion del telefono: Ajustes, desinstalar, VPN... (antes que nada,
        // porque Ajustes nunca se bloquea como "app distractora").
        if (ReglasAjustes.vigila(paquete) && ProteccionTelefono.vigente(this)) {
            // Al instante: adelanta cualquier revision que estuviera esperando.
            manejador.removeCallbacks(escaneo)
            escaneoPendiente = false
            esperasAjustes = 0
            programarEscaneo(0L)
        } else if (ReglasAjustes.vigila(paquete) && ProteccionTelefono.activa(this)) {
            // En pausa: al salir de Ajustes se comprueba el filtro (por si acabo la pausa).
            FiltroDns.restaurarSiHaceFalta(this)
        }
        if (AppsInstaladas.protegida(paquete)) return
        if (BloqueoActual.vigila(this, paquete)) {
            // Esta en alguna lista (general o de una regla): aplicarReglas decide si toca ahora.
            aplicarReglas(paquete, seccion = null)
        } else if (ReglasSubventanas.vigila(paquete)) {
            // La app no esta bloqueada entera: hay que mirar en que seccion estas.
            programarEscaneo()
        } else if (PalabrasBloqueadas.esNavegador(this, paquete) && PalabrasBloqueadas.vigentes(this)) {
            // Navegador: mirar si la direccion tiene una palabra bloqueada.
            programarEscaneo()
        }
    }

    /** Las mismas reglas para apps enteras y para secciones ([seccion] != null). */
    private fun aplicarReglas(paquete: String, seccion: Subventana?) {
        when {
            SesionActual.bloqueoActivo -> bloquearPorSesion(paquete, seccion)
            BloqueoRapido.activo(this) -> bloquearPorBloqueoRapido(paquete, seccion)
            ReglasDormir.redesBloqueadas(ModoDormir.fase(this)) -> bloquearPorDormir(paquete, seccion)
            // Ninguna regla de horario/lugar con esta app (o seccion) se cumple ahora: libre.
            !BloqueoActual.bloqueadaAhora(this, paquete, seccion) -> {
                esperarCondiciones()
                // La app entera esta libre, pero alguna de sus secciones puede no estarlo.
                if (seccion == null && ReglasSubventanas.vigila(paquete)) programarEscaneo()
            }
            Desbloqueo.activo(this) -> programarRevision()
            else -> bloquearPorSaldo(paquete, seccion)
        }
    }

    /** Libre por horario/lugar: se vuelve a mirar en un rato mientras sigas aqui. */
    private fun esperarCondiciones() {
        manejador.removeCallbacks(revisarCondiciones)
        manejador.postDelayed(revisarCondiciones, REVISION_CONDICIONES_MS)
        // ¿Libre por estar "fuera"? Puede que la geocerca no avisara al llegar:
        // se mira la ubicacion ya y, si resulta que estas dentro, se revisa al momento.
        UbicacionBloqueo.comprobarSiHaceFalta(this, rapido = true) {
            manejador.removeCallbacks(revisarCondiciones)
            manejador.post(revisarCondiciones)
        }
    }

    /**
     * De noche, una app no permitida: al inicio y pantalla bloqueada, sin
     * mensajes. Cuenta como intento (varios seguidos cuentan como uno).
     */
    private fun bloquearNoche(noche: ReglasDormir.Noche) {
        // Con la pantalla apagada o en la pantalla de bloqueo no hay nada que hacer.
        if (!getSystemService(PowerManager::class.java).isInteractive) return
        if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) return
        quitarCortina()
        ModoDormir.anotarIntento(this, noche, System.currentTimeMillis())
        manejador.removeCallbacks(irAInicio)
        manejador.removeCallbacks(abrirFocusZone)
        performGlobalAction(GLOBAL_ACTION_HOME)
        programarCierreDeFlotantes()
        manejador.removeCallbacks(bloquearPantalla)
        manejador.postDelayed(bloquearPantalla, RETRASO_BLOQUEO_PANTALLA_MS)
    }

    // ---------------------------------------------------------------------
    // Ventanas flotantes ("imagen en imagen")
    // ---------------------------------------------------------------------

    /**
     * Al pulsar "inicio" sobre un video, apps como YouTube lo pasan a una
     * ventanita flotante que sigue reproduciendose. Se revisa un par de veces
     * despues de sacarte (la animacion tarda).
     */
    private fun programarCierreDeFlotantes() {
        manejador.removeCallbacks(revisarFlotantes)
        ESPERAS_VENTANA_FLOTANTE_MS.forEach { manejador.postDelayed(revisarFlotantes, it) }
    }

    /**
     * Cierra las ventanas "imagen en imagen" de apps que ahora deben estar
     * bloqueadas, con la accion "Descartar" (la misma que usa el lector de
     * pantalla de Android).
     */
    private fun cerrarVentanasFlotantes() {
        val ventanas = try {
            windows
        } catch (e: Exception) {
            emptyList()
        }
        for (ventana in ventanas) {
            if (!ventana.isInPictureInPictureMode) continue
            val raiz = ventana.root ?: continue
            val paquete = raiz.packageName?.toString()
            if (paquete != null && debeBloquearseAhora(paquete)) {
                val cerrada = raiz.performAction(AccessibilityNodeInfo.ACTION_DISMISS)
                Diagnostico.anotar("Ventana flotante · $paquete · ${if (cerrada) "CERRADA" else "no se pudo cerrar"}")
            }
            reciclar(raiz)
        }
    }

    /** true si [paquete] deberia estar bloqueada ahora mismo (mismas reglas que al abrirla). */
    private fun debeBloquearseAhora(paquete: String): Boolean {
        if (AppsInstaladas.protegida(paquete)) return false
        val fase = ModoDormir.fase(this)
        if (fase == ReglasDormir.Fase.NOCHE) return !ModoDormir.permitidaDeNoche(this, paquete)
        if (ReglasDormir.redesBloqueadas(fase) && ModoDormir.esRedOJuego(this, paquete)) return true
        if (!BloqueoActual.vigila(this, paquete)) return false
        if (BloqueoActual.estricto(this)) return true
        if (!BloqueoActual.bloqueadaAhora(this, paquete, null)) return false
        return !Desbloqueo.activo(this)
    }

    /** Transicion o mañana: redes, juegos y tus apps cerradas hasta que acabe la mañana. */
    private fun bloquearPorDormir(paquete: String, seccion: Subventana?) {
        val noche = ModoDormir.estado(this).second
        val nombre = if (seccion == null) nombreDe(paquete) else getString(SeccionesBloqueadas.nombre(seccion))
        val hasta = noche?.finManana?.let(RevisorDormir::hora) ?: ""
        avisar(getString(R.string.dormir_redes_bloqueadas, nombre, hasta))
        salirYMostrarFocusZone(seccion)
    }

    private fun bloquearPorSesion(paquete: String, seccion: Subventana?) {
        val texto = if (seccion == null) {
            getString(R.string.bloqueo_aviso, nombreDe(paquete))
        } else {
            getString(R.string.bloqueo_aviso_seccion, getString(SeccionesBloqueadas.nombre(seccion)))
        }
        avisar(texto)
        salirYMostrarFocusZone(seccion)
    }

    /** Bloqueo rapido en marcha: como una sesion, pero el aviso dice hasta cuando. */
    private fun bloquearPorBloqueoRapido(paquete: String, seccion: Subventana?) {
        val nombre = if (seccion == null) nombreDe(paquete) else getString(SeccionesBloqueadas.nombre(seccion))
        val hasta = Instant.ofEpochMilli(BloqueoRapido.hasta(this)).atZone(ZoneId.systemDefault()).toLocalDateTime()
        avisar(getString(R.string.rapido_aviso, nombre, RevisorDormir.hora(hasta)))
        salirYMostrarFocusZone(seccion)
    }

    private fun bloquearPorSaldo(paquete: String, seccion: Subventana?) {
        // FocusZone lee esta solicitud y muestra "¿Desbloquear X min?".
        SolicitudDesbloqueo.pedir(paquete, seccion)
        salirYMostrarFocusZone(seccion)
    }

    /**
     * 1. Si es una seccion: "atras" dos veces, para que al volver a abrir la app
     *    aparezca en Chats o en el Inicio y no otra vez en Reels o Novedades.
     * 2. "Pulsar inicio": lo que de verdad te saca de la app (siempre funciona).
     * 3. Un momento despues, abrir FocusZone encima. En Xiaomi esto requiere el
     *    permiso "Mostrar ventanas emergentes en segundo plano"; si falta, al
     *    menos quedas en el escritorio, fuera de la app bloqueada.
     */
    private fun salirYMostrarFocusZone(seccion: Subventana? = null) {
        manejador.removeCallbacks(irAInicio)
        manejador.removeCallbacks(abrirFocusZone)
        programarCierreDeFlotantes()
        if (seccion == null) {
            irAInicio.run()
            return
        }
        ultimoBloqueoSeccionMs = SystemClock.elapsedRealtime()
        performGlobalAction(GLOBAL_ACTION_BACK)
        manejador.postDelayed({ sinCaerse { performGlobalAction(GLOBAL_ACTION_BACK) } }, RETRASO_ATRAS_MS)
        manejador.postDelayed(irAInicio, RETRASO_ATRAS_MS * 2)
    }

    // ---------------------------------------------------------------------
    // Secciones de WhatsApp e Instagram
    // ---------------------------------------------------------------------

    private fun programarEscaneo(retrasoMs: Long = RETRASO_ESCANEO_MS) {
        if (escaneoPendiente) return
        escaneoPendiente = true
        manejador.postDelayed(escaneo, retrasoMs)
    }

    private fun escanearSecciones() {
        val paquete = paqueteActual ?: return
        // De noche ya se encarga revisar() (bloquea la pantalla): nada de cortinas.
        if (ModoDormir.fase(this) == ReglasDormir.Fase.NOCHE) {
            quitarCortina()
            return
        }
        if (!ReglasSubventanas.vigila(paquete)) return
        // Si la app entera esta bloqueada ahora, ya se encarga revisar().
        if (BloqueoActual.vigila(this, paquete) && BloqueoActual.bloqueadaAhora(this, paquete, null)) return
        val marcadas = BloqueoActual.todasLasSecciones(this).intersect(ReglasSubventanas.de(paquete))
        if (marcadas.isEmpty()) {
            quitarCortina()
            return
        }
        // Las que tocan ahora. En la transicion y la mañana del modo dormir, todas.
        val activas = if (ReglasDormir.redesBloqueadas(ModoDormir.fase(this))) {
            marcadas
        } else {
            BloqueoActual.seccionesAhora(this).intersect(marcadas)
        }
        // Fuera de horario/lugar: nada que vigilar por ahora (ni cortina).
        if (activas.isEmpty()) {
            quitarCortina()
            esperarCondiciones()
            return
        }
        // "Solo chats" e "inicio" no te sacan de Instagram: cortina + chats.
        if (Subventana.INSTAGRAM_SOLO_CHATS in activas || Subventana.INSTAGRAM_FEED in activas) {
            vigilarSoloChats(paquete, activas)
            return
        }
        if (SystemClock.elapsedRealtime() - ultimoBloqueoSeccionMs < PAUSA_TRAS_BLOQUEO_MS) return

        val raiz = rootInActiveWindow ?: return
        if (raiz.packageName?.toString() != paquete) {
            reciclar(raiz)
            return
        }
        val vista = leerVista(raiz, paquete)
        val seccion = ReglasSubventanas.detectar(vista, activas)
        Diagnostico.anotar(describir(vista, seccion))
        if (seccion != null) aplicarReglas(paquete, seccion)
    }

    // ---------------------------------------------------------------------
    // Palabras bloqueadas en el navegador
    // ---------------------------------------------------------------------

    /**
     * Lee la barra de direcciones y, si la direccion tiene una palabra
     * bloqueada, vuelve atras. Si la palabra vuelve a salir varias veces
     * seguidas (p. ej. "atras" lleva a otro Short), al inicio.
     */
    private fun revisarNavegador(paquete: String) {
        if (!PalabrasBloqueadas.vigentes(this)) return
        val ahora = SystemClock.elapsedRealtime()
        val desde = ahora - ultimoBloqueoPalabraMs
        if (desde < PAUSA_TRAS_PALABRA_MS) {
            programarEscaneo(PAUSA_TRAS_PALABRA_MS - desde)
            return
        }
        val raiz = rootInActiveWindow ?: return
        if (raiz.packageName?.toString() != paquete) {
            reciclar(raiz)
            return
        }
        val direccion = leerDireccion(raiz)
        if (direccion == null) {
            Diagnostico.anotar("Navegador · $paquete · barra de direcciones no encontrada (o la estás escribiendo)")
            return
        }
        val palabra = ReglasPalabras.encontrar(direccion, PalabrasBloqueadas.actuales(this))
        if (palabra == null) {
            // Sin decir que pagina es: solo si el navegador enseña la direccion entera o solo el sitio.
            val conRuta = '/' in direccion.substringAfter("://").trimEnd('/')
            Diagnostico.anotar("Navegador · $paquete · libre (se ve ${if (conRuta) "la dirección entera" else "solo el sitio"})")
            return
        }

        atrasPorPalabraSeguidos = if (desde < VENTANA_PALABRAS_MS) atrasPorPalabraSeguidos + 1 else 1
        ultimoBloqueoPalabraMs = ahora
        avisar(getString(R.string.palabra_bloqueada, palabra))
        // En el diagnostico, solo el sitio (no la direccion entera) y la palabra.
        val sitio = direccion.substringAfter("://").substringBefore('/')
        if (atrasPorPalabraSeguidos >= MAX_ATRAS_PALABRA) {
            atrasPorPalabraSeguidos = 0
            Diagnostico.anotar("Navegador · $sitio · «$palabra» · INICIO")
            performGlobalAction(GLOBAL_ACTION_HOME)
        } else {
            Diagnostico.anotar("Navegador · $sitio · «$palabra» · ATRÁS")
            performGlobalAction(GLOBAL_ACTION_BACK)
            // Mirar otra vez despues: por si "atras" llevo a otra pagina bloqueada.
            programarEscaneo(PAUSA_TRAS_PALABRA_MS)
        }
    }

    /**
     * El texto de la barra de direcciones, o null si no se encontro o la
     * estas escribiendo (lo que tecleas no se mira). Devuelve los elementos leidos.
     */
    private fun leerDireccion(raiz: AccessibilityNodeInfo): String? {
        var encontrada: String? = null
        val pendientes = ArrayDeque<AccessibilityNodeInfo>()
        pendientes.addLast(raiz)
        var revisados = 0
        while (pendientes.isNotEmpty()) {
            val nodo = pendientes.removeFirst()
            if (encontrada == null && revisados < MAX_NODOS) {
                revisados++
                val id = nodo.viewIdResourceName?.let(ReglasSubventanas::idCorto)
                if (id != null && ReglasPalabras.esBarraDeDirecciones(id) && !nodo.isFocused) {
                    encontrada = nodo.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                }
                for (i in 0 until nodo.childCount) {
                    nodo.getChild(i)?.let { pendientes.addLast(it) }
                }
            }
            reciclar(nodo)
        }
        return encontrada
    }

    // ---------------------------------------------------------------------
    // Proteccion del telefono (Ajustes, desinstalar, VPN)
    // ---------------------------------------------------------------------

    private fun revisarAjustes(paquete: String) {
        val desdeBloqueo = SystemClock.elapsedRealtime() - ultimoBloqueoAjustesMs
        if (desdeBloqueo < PAUSA_TRAS_BLOQUEO_AJUSTES_MS) {
            // No se salta la revision: se aplaza hasta que acabe la pausa.
            programarEscaneo(PAUSA_TRAS_BLOQUEO_AJUSTES_MS - desdeBloqueo)
            return
        }

        var titulos = emptyList<String>()
        var todos = emptyList<String>()
        var mencionaFocusZone = false
        val raiz = rootInActiveWindow
        if (raiz != null && raiz.packageName?.toString() == paquete) {
            val textos = textosOrdenados(raiz)
            titulos = textos.take(TEXTOS_TITULO)
            todos = textos
            mencionaFocusZone = raiz.findAccessibilityNodeInfosByText(nombreFocusZone()).isNotEmpty()
        }
        raiz?.let(::reciclar)

        val resultado = ReglasAjustes.evaluar(
            ReglasAjustes.Pantalla(paquete, claseActual, titulos, tituloVentana, mencionaFocusZone, todos),
            zonaAjustes
        )
        zonaAjustes = resultado.zonaPermitida
        Diagnostico.anotar(
            "Ajustes · ${claseActual?.substringAfterLast('.') ?: "?"} · " +
                "títulos: ${titulos.joinToString()} · ventana: ${tituloVentana ?: "-"} · ${resultado.veredicto}"
        )
        if (resultado.veredicto != ReglasAjustes.Veredicto.ESPERAR) esperasAjustes = 0
        when (resultado.veredicto) {
            ReglasAjustes.Veredicto.PERMITIR -> Unit
            ReglasAjustes.Veredicto.ESPERAR -> {
                esperasAjustes++
                if (esperasAjustes <= MAX_ESPERAS_AJUSTES) {
                    programarEscaneo(ESPERA_AJUSTES_MS)
                } else {
                    // Nunca cargo nada reconocible: mejor fuera, por si acaso.
                    esperasAjustes = 0
                    ultimoBloqueoAjustesMs = SystemClock.elapsedRealtime()
                    avisar(getString(R.string.ajustes_bloqueados))
                    performGlobalAction(GLOBAL_ACTION_HOME)
                }
            }
            ReglasAjustes.Veredicto.BLOQUEAR -> {
                ultimoBloqueoAjustesMs = SystemClock.elapsedRealtime()
                avisar(getString(R.string.ajustes_bloqueados))
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
            ReglasAjustes.Veredicto.BLOQUEAR_DESINSTALACION -> {
                ultimoBloqueoAjustesMs = SystemClock.elapsedRealtime()
                avisar(getString(R.string.desinstalar_bloqueado))
                // "Atras" cancela el dialogo; luego al inicio y FocusZone encima.
                performGlobalAction(GLOBAL_ACTION_BACK)
                salirYMostrarFocusZone()
            }
        }
    }

    /**
     * Los textos visibles de la pantalla, de arriba a abajo: en Ajustes, el
     * primero suele ser el titulo ("Wi-Fi", "VPN"...). No se leen campos de texto.
     */
    private fun textosOrdenados(raiz: AccessibilityNodeInfo): List<String> {
        val encontrados = mutableListOf<Pair<Rect, String>>()
        val pendientes = ArrayDeque<AccessibilityNodeInfo>()
        pendientes.addLast(raiz)
        var revisados = 0
        while (pendientes.isNotEmpty()) {
            val nodo = pendientes.removeFirst()
            if (revisados < MAX_NODOS) {
                revisados++
                val texto = nodo.text?.toString()?.trim()
                if (!texto.isNullOrEmpty() && nodo.isVisibleToUser && !nodo.isEditable) {
                    val borde = Rect()
                    nodo.getBoundsInScreen(borde)
                    encontrados += borde to texto.take(60)
                }
                for (i in 0 until nodo.childCount) {
                    nodo.getChild(i)?.let { pendientes.addLast(it) }
                }
            }
            if (nodo != raiz) reciclar(nodo)
        }
        return encontrados
            .sortedWith(compareBy<Pair<Rect, String>>({ it.first.top }, { it.first.left }))
            .map { it.second }
    }

    private fun nombreFocusZone(): String = applicationInfo.loadLabel(packageManager).toString()

    // ---------------------------------------------------------------------
    // Instagram "solo chats" e "inicio"
    // ---------------------------------------------------------------------

    /**
     * Mira la pantalla de Instagram y, si estas donde no debes, la tapa con
     * la cortina e intenta llevarte a los chats. Se repite cada
     * [INTERVALO_SOLO_CHATS_MS] mientras sigas en Instagram.
     *  - "Solo chats": todo lo que no sean los mensajes.
     *  - "Inicio": solo el inicio (feed). Si ademas marcaste Reels o
     *    Historias, esas te sacan de la app como siempre.
     *
     * Con desbloqueo activo, todo libre. Durante una sesion, los chats siguen
     * permitidos.
     */
    private fun vigilarSoloChats(paquete: String, activas: Set<Subventana>) {
        if (Desbloqueo.activo(this)) {
            quitarCortina()
            programarRevision()
            return
        }
        // Pantalla apagada: no gastar bateria, y sin cortina (no debe tapar la
        // pantalla de bloqueo). Al encenderla, Instagram vuelve a avisar de
        // cambios y la vigilancia se reanuda sola.
        if (!getSystemService(PowerManager::class.java).isInteractive) {
            quitarCortina()
            return
        }
        val raiz = rootInActiveWindow
        if (raiz == null || raiz.packageName?.toString() != paquete) {
            // Instagram aun no esta en primer plano (o se esta abriendo): reintentar.
            raiz?.let(::reciclar)
            programarEscaneo(INTERVALO_SOLO_CHATS_MS)
            return
        }
        val vista = leerVista(raiz, paquete)
        val soloChats = Subventana.INSTAGRAM_SOLO_CHATS in activas
        // La seccion que toca tapar ahora, o null si estas en un sitio permitido.
        val tapar = when {
            soloChats -> Subventana.INSTAGRAM_SOLO_CHATS.takeUnless { ReglasSubventanas.enChatsDeInstagram(vista) }
            ReglasSubventanas.enFeedDeInstagram(vista) -> Subventana.INSTAGRAM_FEED
            else -> null
        }
        if (tapar == null && !soloChats) {
            // Fuera del inicio: Reels e Historias (si los marcaste) te sacan como siempre.
            val otra = ReglasSubventanas.detectar(vista, activas - Subventana.INSTAGRAM_FEED)
            if (otra != null) {
                Diagnostico.anotar(describir(vista, otra))
                quitarCortina()
                if (SystemClock.elapsedRealtime() - ultimoBloqueoSeccionMs >= PAUSA_TRAS_BLOQUEO_MS) {
                    aplicarReglas(paquete, otra)
                }
                programarEscaneo(INTERVALO_SOLO_CHATS_MS)
                return
            }
        }
        Diagnostico.anotar(describir(vista, tapar))
        if (tapar != null) seccionCortina = tapar

        val accion = motorSoloChats.evaluar(
            // "En los chats" para el motor = en un sitio permitido.
            enChats = tapar == null,
            enVisor = ReglasSubventanas.enVisorDeInstagram(vista),
            hayBotonMensajes = ReglasSubventanas.botonMensajes(vista) != null,
            ahoraMs = SystemClock.elapsedRealtime()
        )
        when (accion) {
            MotorSoloChats.Accion.Nada -> Unit
            MotorSoloChats.Accion.QuitarCortina -> cortina.ocultar()
            is MotorSoloChats.Accion.Cubrir -> {
                if (!cortina.mostrar(soloChats = seccionCortina == Subventana.INSTAGRAM_SOLO_CHATS)) {
                    // Plan B si Android no deja poner la cortina: te saca como las demas secciones.
                    aplicarReglas(paquete, seccionCortina)
                    return
                }
                accion.redireccion?.let { volverAChats(paquete, it) }
            }
        }
        programarEscaneo(INTERVALO_SOLO_CHATS_MS)
    }

    private fun volverAChats(paquete: String, forma: MotorSoloChats.Redireccion) {
        when (forma) {
            MotorSoloChats.Redireccion.ATRAS -> performGlobalAction(GLOBAL_ACTION_BACK)
            MotorSoloChats.Redireccion.ENLACE -> abrirChatsDeInstagram(paquete)
            MotorSoloChats.Redireccion.BOTON_MENSAJES ->
                if (!tocarBotonMensajes(paquete)) abrirChatsDeInstagram(paquete)
        }
    }

    /**
     * Toca el boton de mensajes de Instagram, como si lo hicieras tu.
     * false si no se encontro en pantalla.
     */
    private fun tocarBotonMensajes(paquete: String): Boolean {
        val raiz = rootInActiveWindow ?: return false
        try {
            for (id in ReglasSubventanas.IDS_BOTON_MENSAJES) {
                val encontrados = raiz.findAccessibilityNodeInfosByViewId("$paquete:id/$id")
                for (nodo in encontrados) {
                    // A veces el que reacciona al toque es el "padre" del icono.
                    var actual: AccessibilityNodeInfo? = nodo
                    while (actual != null && !actual.isClickable) actual = actual.parent
                    if (actual?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
                }
            }
            return false
        } finally {
            reciclar(raiz)
        }
    }

    private fun quitarCortina() {
        motorSoloChats.reiniciar()
        if (cortina.visible) cortina.ocultar()
    }

    /** Al salir de Instagram desde la cortina: deja de vigilar ya, sin esperar al aviso de Android. */
    private fun dejarInstagram() {
        paqueteActual = null
        quitarCortina()
    }

    /** Abre la bandeja de mensajes de Instagram. false si ningun enlace funciono. */
    private fun abrirChatsDeInstagram(paquete: String): Boolean {
        for (enlace in ENLACES_CHATS_INSTAGRAM) {
            try {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(enlace))
                        .setPackage(paquete)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                return true
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "Instagram no abre $enlace", e)
            }
        }
        return false
    }

    /**
     * Recorre los elementos de la pantalla y anota solo su nombre interno y,
     * si estan seleccionados (la pestaña activa), su etiqueta corta.
     */
    private fun leerVista(raiz: AccessibilityNodeInfo, paquete: String): VistaApp {
        val ids = HashSet<String>()
        val seleccionados = HashSet<String>()
        val pendientes = ArrayDeque<AccessibilityNodeInfo>()
        pendientes.addLast(raiz)
        var revisados = 0
        while (pendientes.isNotEmpty()) {
            val nodo = pendientes.removeFirst()
            if (revisados < MAX_NODOS) {
                revisados++
                if (nodo.isVisibleToUser) {
                    val id = nodo.viewIdResourceName?.let(ReglasSubventanas::idCorto)
                    if (id != null) ids += id
                    if (nodo.isSelected) {
                        if (id != null) seleccionados += id
                        etiqueta(nodo)?.let { seleccionados += it }
                    }
                }
                for (i in 0 until nodo.childCount) {
                    nodo.getChild(i)?.let { pendientes.addLast(it) }
                }
            }
            reciclar(nodo)
        }
        return VistaApp(paquete, claseActual, ids, seleccionados)
    }

    private fun etiqueta(nodo: AccessibilityNodeInfo): String? =
        (nodo.contentDescription ?: nodo.text)?.toString()?.trim()?.take(40)?.takeIf { it.isNotEmpty() }

    /** Antes de Android 13 hay que devolver cada elemento leido, o se acumulan en memoria. */
    @Suppress("DEPRECATION")
    private fun reciclar(nodo: AccessibilityNodeInfo) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) nodo.recycle()
    }

    /** Una linea para el diagnostico: lo minimo para poder ajustar ReglasSubventanas. */
    private fun describir(vista: VistaApp, seccion: Subventana?): String {
        val app = if (vista.paquete == ReglasSubventanas.PAQUETE_INSTAGRAM) "Instagram" else "WhatsApp"
        val pantalla = vista.clase?.substringAfterLast('.') ?: "?"
        val pistas = vista.ids
            .filter { id -> PISTAS_DIAGNOSTICO.any { it in id.lowercase() } }
            .sorted()
            .take(8)
        val resultado = seccion?.let { "BLOQUEA ${it.name}" } ?: "libre"
        return "$app · $pantalla · sel: ${vista.seleccionados.sorted().joinToString()} · " +
            "ids: ${pistas.joinToString()} · $resultado"
    }

    private fun programarRevision() {
        manejador.removeCallbacks(revisarAlExpirar)
        val espera = (Desbloqueo.hasta(this) - System.currentTimeMillis()).coerceAtLeast(0L)
        // +500 ms de margen para revisar cuando la ventana ya este cerrada seguro.
        manejador.postDelayed(revisarAlExpirar, espera + 500L)
    }

    /** Aviso breve, sin repetirlo si la app lanza varios eventos seguidos. */
    private fun avisar(texto: String) {
        val ahora = SystemClock.elapsedRealtime()
        if (ahora - ultimoAvisoMs > 2_000L) {
            Toast.makeText(this, texto, Toast.LENGTH_SHORT).show()
            ultimoAvisoMs = ahora
        }
    }

    /**
     * La barra de notificaciones y el teclado tambien generan avisos de
     * "cambio de ventana", pero no son la app que estas usando: los ignoramos
     * para no perder de vista en que app estas.
     */
    private fun esVentanaDelSistema(paquete: String): Boolean {
        if (paquete == "com.android.systemui") return true
        val teclado = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
        return paquete == teclado
    }

    private fun nombreDe(paquete: String): String = try {
        @Suppress("DEPRECATION")
        val info = packageManager.getApplicationInfo(paquete, 0)
        packageManager.getApplicationLabel(info).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        paquete
    }

    // Obligatorio: Android lo llama si tiene que interrumpir el servicio. No hay nada que parar.
    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        _funcionando.value = false
        if (instancia === this) instancia = null
        quitarCortina()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        _funcionando.value = false
        if (instancia === this) instancia = null
        vigilanteDns?.let { contentResolver.unregisterContentObserver(it) }
        vigilanteDns = null
        quitarCortina()
        manejador.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
