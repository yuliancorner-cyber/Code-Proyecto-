package com.focuszone.app.bloqueo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.focuszone.app.MainActivity
import com.focuszone.app.R
import com.focuszone.app.logica.ReglasDormir
import com.focuszone.app.logica.ReglasDormir.Fase
import com.focuszone.app.logica.ReglasDormir.Noche
import com.focuszone.app.logica.ReglasDormir.Resumen
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Lo que el modo dormir hace "por su cuenta", sin que abras nada. Lo llama el
 * guardian cada minuto:
 *  - Transicion: avisos a los 30, 10 y 1 min, y pantalla en gris.
 *  - Noche: gris, No molestar (respeta tus excepciones de llamadas), y
 *    comprueba si dejaste el telefono cargando y boca abajo.
 *  - Mañana: quita el gris y el No molestar, y anota el premio de la noche.
 *
 * El gris necesita el mismo permiso que el filtro de sitios
 * (WRITE_SECURE_SETTINGS, dado una vez con adb). Sin el, simplemente no hay gris.
 */
object RevisorDormir {

    private const val TAG = "RevisorDormir"
    private const val ARCHIVO = "bloqueo"
    private const val CANAL = "dormir"
    private const val ID_AVISO = 7
    private const val ID_RESUMEN = 8

    private const val PREFIJO_AVISO = "dormir_aviso_"
    private const val CLAVE_GRIS_PUESTO = "dormir_gris_puesto"
    private const val CLAVE_GRIS_ANTES_ACTIVO = "dormir_gris_antes_activo"
    private const val CLAVE_GRIS_ANTES_MODO = "dormir_gris_antes_modo"

    // Ajustes de Android para el filtro de color: modo 0 = blanco y negro.
    private const val AJUSTE_FILTRO_ACTIVO = "accessibility_display_daltonizer_enabled"
    private const val AJUSTE_FILTRO_MODO = "accessibility_display_daltonizer"
    private const val MODO_GRIS = 0

    /** Boca abajo: la gravedad cae casi entera en -z (igual que en las sesiones). */
    private const val UMBRAL_BOCA_ABAJO = -8f

    private val formatoHora = DateTimeFormatter.ofPattern("HH:mm")

    fun hora(momento: LocalDateTime): String = momento.format(formatoHora)

    fun revisar(context: Context) {
        val app = context.applicationContext
        if (!ModoDormir.activo(app)) {
            deshacerEfectos(app)
            return
        }
        val ahora = LocalDateTime.now()
        val (fase, noche) = ModoDormir.estado(app, ahora)
        ponerGris(app, fase == Fase.TRANSICION || fase == Fase.NOCHE)
        if (fase == Fase.NOCHE) ModoSilencio.activarNoche(app) else ModoSilencio.restaurarNoche(app)

        if (fase == Fase.TRANSICION && noche != null) avisarAntesDeDormir(app, noche, ahora)
        if (fase == Fase.NOCHE && noche != null) {
            cancelar(app, ID_AVISO)
            // Si el bloqueo no esta funcionando, esta noche no cuenta como "limpia".
            if (!ServicioBloqueo.funcionando.value) ModoDormir.marcarCaido(app, noche.dia)
            val enVentanaCarga = ahora.isBefore(noche.inicio.plusMinutes(ReglasDormir.MINUTOS_VENTANA_CARGA))
            if (enVentanaCarga && !ModoDormir.cargando(app, noche.dia)) comprobarCarga(app, noche.dia)
        }
        premiar(app)
    }

    /** Al apagar el modo dormir: color y sonido como estaban. */
    fun deshacerEfectos(context: Context) {
        ponerGris(context, false)
        ModoSilencio.restaurarNoche(context)
        cancelar(context, ID_AVISO)
    }

    // --- Avisos --------------------------------------------------------------

    private fun avisarAntesDeDormir(context: Context, noche: Noche, ahora: LocalDateTime) {
        val minutos = ReglasDormir.minutosParaDormir(ModoDormir.config(context), ahora) ?: return
        val umbral = ReglasDormir.umbralAviso(minutos) ?: return
        val prefs = preferencias(context)
        val clave = PREFIJO_AVISO + noche.dia
        if (umbral >= prefs.getInt(clave, Int.MAX_VALUE)) return
        prefs.edit().putInt(clave, umbral).apply()
        notificar(
            context, ID_AVISO,
            context.getString(R.string.dormir_aviso_titulo, minutos),
            context.getString(R.string.dormir_aviso_texto, hora(noche.inicio), hora(noche.fin))
        )
    }

    // --- Pantalla en gris ------------------------------------------------------

    private fun ponerGris(context: Context, poner: Boolean) {
        val prefs = preferencias(context)
        val puesto = prefs.getBoolean(CLAVE_GRIS_PUESTO, false)
        if (poner == puesto) return
        if (!FiltroDns.puedeRestaurar(context)) return // sin WRITE_SECURE_SETTINGS no se puede
        val cr = context.contentResolver
        try {
            if (poner) {
                // Guardar como estaba, para devolverlo igual por la mañana.
                prefs.edit()
                    .putInt(CLAVE_GRIS_ANTES_ACTIVO, Settings.Secure.getInt(cr, AJUSTE_FILTRO_ACTIVO, 0))
                    .putInt(CLAVE_GRIS_ANTES_MODO, Settings.Secure.getInt(cr, AJUSTE_FILTRO_MODO, -1))
                    .putBoolean(CLAVE_GRIS_PUESTO, true)
                    .apply()
                Settings.Secure.putInt(cr, AJUSTE_FILTRO_MODO, MODO_GRIS)
                Settings.Secure.putInt(cr, AJUSTE_FILTRO_ACTIVO, 1)
            } else {
                val modoAntes = prefs.getInt(CLAVE_GRIS_ANTES_MODO, -1)
                if (modoAntes >= 0) Settings.Secure.putInt(cr, AJUSTE_FILTRO_MODO, modoAntes)
                Settings.Secure.putInt(cr, AJUSTE_FILTRO_ACTIVO, prefs.getInt(CLAVE_GRIS_ANTES_ACTIVO, 0))
                prefs.edit().putBoolean(CLAVE_GRIS_PUESTO, false).apply()
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Sin permiso para poner la pantalla en gris", e)
        }
    }

    // --- "Cargando lejos y boca abajo" ------------------------------------------

    private fun comprobarCarga(context: Context, dia: LocalDate) {
        val bateria = context.getSystemService(BatteryManager::class.java) ?: return
        if (!bateria.isCharging) return
        val sensores = context.getSystemService(SensorManager::class.java) ?: return
        val acelerometro = sensores.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
        val manejador = Handler(Looper.getMainLooper())
        // Unas pocas lecturas y se apaga el sensor: no gasta bateria.
        val oyente = object : SensorEventListener {
            private var lecturas = 0
            override fun onSensorChanged(evento: SensorEvent) {
                lecturas++
                if (evento.values[2] < UMBRAL_BOCA_ABAJO) {
                    ModoDormir.marcarCargando(context, dia)
                    sensores.unregisterListener(this)
                } else if (lecturas >= 5) {
                    sensores.unregisterListener(this)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, precision: Int) = Unit
        }
        sensores.registerListener(oyente, acelerometro, SensorManager.SENSOR_DELAY_NORMAL)
        manejador.postDelayed({ sensores.unregisterListener(oyente) }, 5_000L)
    }

    // --- Premio por la mañana ---------------------------------------------------

    private fun premiar(context: Context) {
        val config = ModoDormir.config(context)
        val noche = ReglasDormir.ultimaNocheTerminada(config, LocalDateTime.now()) ?: return
        if (ModoDormir.yaPremiada(context, noche.dia)) return
        // Solo noches que empezaron con el modo dormir ya encendido.
        val inicioMs = noche.inicioTransicion.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val desde = ModoDormir.activoDesdeMillis(context)
        if (desde == 0L || inicioMs < desde) return

        val intentos = ModoDormir.intentos(context, noche.dia)
        val cargando = ModoDormir.cargando(context, noche.dia)
        val vigilada = !ModoDormir.caido(context, noche.dia)
        val minutos = ReglasDormir.recompensa(cargando, intentos, vigilada)
        ModoDormir.registrarNoche(context, Resumen(noche.dia, intentos, cargando, vigilada, minutos, noche.fin.toLocalDate()))
        preferencias(context).edit().remove(PREFIJO_AVISO + noche.dia).apply()

        val horas = Duration.between(noche.inicio, noche.fin).toMinutes() / 60.0
        val partes = buildList {
            add(context.getString(R.string.dormir_resumen_intentos, intentos))
            if (cargando) add(context.getString(R.string.dormir_resumen_cargando))
            if (!vigilada) add(context.getString(R.string.dormir_resumen_caido))
        }
        notificar(
            context, ID_RESUMEN,
            context.getString(R.string.dormir_resumen_titulo, minutos),
            context.getString(R.string.dormir_resumen_texto, String.format(java.util.Locale.US, "%.1f", horas)) +
                " " + partes.joinToString(" · ")
        )
    }

    // --- Notificaciones -------------------------------------------------------

    private fun notificar(context: Context, id: Int, titulo: String, texto: String) {
        try {
            val gestor = context.getSystemService(NotificationManager::class.java)
            gestor.createNotificationChannel(
                NotificationChannel(CANAL, context.getString(R.string.canal_dormir), NotificationManager.IMPORTANCE_DEFAULT)
            )
            val abrir = PendingIntent.getActivity(
                context, 10 + id,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notificacion = NotificationCompat.Builder(context, CANAL)
                .setSmallIcon(R.drawable.ic_notificacion)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setAutoCancel(true)
                .setContentIntent(abrir)
                .build()
            gestor.notify(id, notificacion)
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo mostrar el aviso", e)
        }
    }

    private fun cancelar(context: Context, id: Int) {
        context.getSystemService(NotificationManager::class.java)?.cancel(id)
    }

    private fun preferencias(context: Context) =
        context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
}
