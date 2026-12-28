package com.focuszone.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuszone.app.R
import com.focuszone.app.bloqueo.AppsBloqueadas
import com.focuszone.app.bloqueo.BloqueoRapido
import com.focuszone.app.bloqueo.CondicionesBloqueo
import com.focuszone.app.bloqueo.ModoDormir
import com.focuszone.app.bloqueo.RevisorDormir
import com.focuszone.app.bloqueo.SeccionesBloqueadas
import com.focuszone.app.bloqueo.SolicitudDesbloqueo
import com.focuszone.app.bloqueo.Desbloqueo
import com.focuszone.app.logica.EstadoSesion
import com.focuszone.app.logica.ReglasBloqueoRapido
import com.focuszone.app.logica.ReglasCondiciones
import com.focuszone.app.logica.ReglasDormir
import com.focuszone.app.logica.Recompensa
import com.focuszone.app.sesion.AccesoRapido
import com.focuszone.app.ui.componentes.MantenerPantallaEncendida
import com.focuszone.app.ui.componentes.VistaCamara
import com.focuszone.app.ui.componentes.ZonaEnfoque
import com.focuszone.app.ui.componentes.formatearTiempo
import com.focuszone.app.ui.componentes.recordarSegundosDesbloqueo
import com.focuszone.app.ui.theme.AmbarAlerta
import com.focuszone.app.ui.theme.VerdeEnfoque
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.delay

// Paneles oscuros translucidos: se leen bien sobre cualquier imagen de camara.
private val FondoPanel = Color.Black.copy(alpha = 0.6f)
private val TextoPanel = Color.White
private val TextoPanelSuave = Color.White.copy(alpha = 0.75f)
// Los paneles son siempre oscuros: usamos el verde brillante en ambos temas.
private val AcentoPanel = VerdeEnfoque

/**
 * Pantalla principal: camara con la zona de enfoque encima.
 *
 * Tiene dos modos:
 *  - Sin sesion ([esperando] = null): eliges la meta y pulsas "Iniciar sesion".
 *  - Esperando: ya pulsaste Iniciar y la app espera a que dejes el celular
 *    boca abajo y quieto. La zona se pone verde al detectarlo.
 */
@Composable
fun PantallaInicio(
    saldoHoy: Int,
    esperando: EstadoSesion.Esperando?,
    onIniciar: (metaMin: Int) -> Unit,
    onCancelar: () -> Unit,
    onAbrirBloqueo: () -> Unit,
    onAbrirEstadisticas: () -> Unit
) {
    val context = LocalContext.current

    // --- Estado del bloqueo de apps (para la linea de aviso del panel) ------
    val permisos = recordarEstadoPermisos()
    val appsBloqueadas by remember { AppsBloqueadas.observar(context) }.collectAsStateWithLifecycle()
    val secciones by remember { SeccionesBloqueadas.observar(context) }.collectAsStateWithLifecycle()
    // Reglas de horario/lugar: si ahora no se cumple ninguna, todo esta libre.
    // Se recalcula cada 30 s para que cambie solo al empezar o acabar un horario.
    val reglas by remember { CondicionesBloqueo.observar(context) }.collectAsStateWithLifecycle()
    val estadosLugar by remember { CondicionesBloqueo.observarEstados(context) }.collectAsStateWithLifecycle()
    var ahoraReglas by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            ahoraReglas = LocalDateTime.now()
        }
    }
    // Lo marcado en cualquier lista (general o propia de una regla) y lo que toca ahora.
    val todasApps = ReglasCondiciones.todas(reglas, appsBloqueadas) { it.apps }
    val todasSecciones = ReglasCondiciones.todas(reglas, secciones) { it.secciones }
    val bloqueoListo = permisos.accesibilidadFuncionando && (todasApps.isNotEmpty() || todasSecciones.isNotEmpty())
    val estadoLugar: (Long) -> ReglasCondiciones.EstadoLugar = {
        estadosLugar[it] ?: ReglasCondiciones.EstadoLugar.DESCONOCIDO
    }
    val appsAhora = ReglasCondiciones.listaVigenteApps(reglas, ahoraReglas, estadoLugar, appsBloqueadas)
    val seccionesAhora = ReglasCondiciones.listaVigenteSecciones(reglas, ahoraReglas, estadoLugar, secciones)
    val librePorReglas = appsAhora.isEmpty() && seccionesAhora.isEmpty()
    // Bloqueo rapido (boton del panel de ajustes rapidos): no se puede cancelar.
    val rapidoHasta by remember { BloqueoRapido.observar(context) }.collectAsStateWithLifecycle()
    val rapidoActivo = ReglasBloqueoRapido.activo(rapidoHasta, System.currentTimeMillis())
    // Modo dormir: manda sobre el resto de avisos.
    val configDormir by remember { ModoDormir.observar(context) }.collectAsStateWithLifecycle()
    val (faseDormir, nocheDormir) = ReglasDormir.estado(configDormir, ahoraReglas)
    val textoBloqueo = when {
        faseDormir == ReglasDormir.Fase.TRANSICION && nocheDormir != null ->
            stringResource(R.string.inicio_dormir_transicion, RevisorDormir.hora(nocheDormir.inicio))
        faseDormir == ReglasDormir.Fase.NOCHE && nocheDormir != null ->
            stringResource(R.string.inicio_dormir_noche, RevisorDormir.hora(nocheDormir.fin))
        faseDormir == ReglasDormir.Fase.MANANA && nocheDormir != null ->
            stringResource(R.string.inicio_dormir_manana, RevisorDormir.hora(nocheDormir.finManana))
        rapidoActivo -> stringResource(
            R.string.inicio_rapido,
            RevisorDormir.hora(LocalDateTime.ofInstant(Instant.ofEpochMilli(rapidoHasta), ZoneId.systemDefault()))
        )
        bloqueoListo && librePorReglas -> stringResource(R.string.inicio_bloqueo_libre)
        bloqueoListo && seccionesAhora.isNotEmpty() ->
            stringResource(R.string.inicio_bloqueo_activo_secciones, appsAhora.size, seccionesAhora.size)
        bloqueoListo -> stringResource(R.string.inicio_bloqueo_activo, appsAhora.size)
        permisos.accesibilidadDetenida -> stringResource(R.string.inicio_bloqueo_detenido)
        else -> stringResource(R.string.inicio_bloqueo_configurar)
    }

    // --- Permiso de camara -------------------------------------------------
    var tienePermisoCamara by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    // "Launcher" = el dialogo de Android que pregunta "¿Permitir que FocusZone...?"
    val pedirCamara = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { concedido -> tienePermisoCamara = concedido }

    LaunchedEffect(Unit) {
        if (!tienePermisoCamara) pedirCamara.launch(Manifest.permission.CAMERA)
    }

    // --- Meta elegida (rememberSaveable: sobrevive a girar la pantalla) ------
    // Empieza con la ultima meta que usaste (la que usa tambien el boton del panel rapido).
    var metaElegida by rememberSaveable {
        mutableIntStateOf(
            AccesoRapido.ultimaMeta(context, Recompensa.META_POR_DEFECTO)
                .takeIf { it in Recompensa.METAS_MINUTOS } ?: Recompensa.META_POR_DEFECTO
        )
    }

    // --- Permiso de notificaciones (Android 13+), se pide al iniciar ---------
    // Aunque lo rechaces, la sesion arranca igual (solo no veras la notificacion).
    val pedirNotificaciones = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> onIniciar(metaElegida) }

    val alPulsarIniciar: () -> Unit = {
        AccesoRapido.guardarMeta(context, metaElegida)
        val faltaPermiso = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (faltaPermiso) {
            pedirNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onIniciar(metaElegida)
        }
    }

    // Boton "Sesión de estudio" del panel de ajustes rapidos: arranca sola.
    val pedidoSesion by AccesoRapido.pedidoSesion.collectAsStateWithLifecycle()
    LaunchedEffect(pedidoSesion) {
        if (pedidoSesion != 0L && esperando == null && AccesoRapido.tomarPedido()) alPulsarIniciar()
    }

    if (esperando != null) MantenerPantallaEncendida()

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {

        if (tienePermisoCamara) {
            VistaCamara(modifier = Modifier.fillMaxSize())
        } else {
            Text(
                text = stringResource(R.string.sin_permiso_camara),
                color = TextoPanelSuave,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 48.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(16.dp)
        ) {
            PanelSuperior(
                saldoHoy = saldoHoy,
                segundosDesbloqueo = recordarSegundosDesbloqueo(),
                onBloquearYa = { Desbloqueo.cerrar(context) },
                // Desbloquear sin intentar abrir una app (p. ej. Instagram con "solo chats").
                onDesbloquear = if (esperando == null && bloqueoListo && !librePorReglas && !rapidoActivo &&
                    faseDormir == ReglasDormir.Fase.LIBRE && saldoHoy > 0
                ) {
                    { SolicitudDesbloqueo.pedir(context.packageName) }
                } else {
                    null
                },
                bloqueoListo = bloqueoListo,
                textoBloqueo = textoBloqueo,
                // Solo se puede configurar / consultar sin sesion en marcha.
                onAbrirBloqueo = if (esperando == null) onAbrirBloqueo else null,
                onAbrirEstadisticas = if (esperando == null) onAbrirEstadisticas else null
            )

            // La zona ocupa solo el hueco libre entre los dos paneles
            // (weight = "todo el espacio que sobre"), asi nunca queda tapada.
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
            ) {
                ZonaEnfoque(
                    detectado = esperando?.enPosicion == true,
                    colorDetectado = AcentoPanel,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (esperando == null) {
                PanelElegirMeta(
                    metaElegida = metaElegida,
                    onElegir = { metaElegida = it },
                    onIniciar = alPulsarIniciar
                )
            } else {
                PanelEsperando(esperando, onCancelar)
            }
        }
    }
}

@Composable
private fun PanelSuperior(
    saldoHoy: Int,
    segundosDesbloqueo: Long,
    onBloquearYa: () -> Unit,
    onDesbloquear: (() -> Unit)?,
    bloqueoListo: Boolean,
    textoBloqueo: String,
    onAbrirBloqueo: (() -> Unit)?,
    onAbrirEstadisticas: (() -> Unit)?
) {
    Surface(color = FondoPanel, shape = RoundedCornerShape(20.dp)) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 4.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.guia_colocar_zona),
                    color = TextoPanel,
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = AcentoPanel,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.saldo_hoy, saldoHoy),
                        color = AcentoPanel,
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (onDesbloquear != null && segundosDesbloqueo == 0L) {
                        Spacer(Modifier.width(4.dp))
                        TextButton(onClick = onDesbloquear) {
                            Text(stringResource(R.string.boton_desbloquear), color = TextoPanel)
                        }
                    }
                }
                // Si gastaste saldo y las apps estan libres: cuenta atras + "Bloquear ya".
                if (segundosDesbloqueo > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(
                                R.string.desbloqueado_quedan,
                                formatearTiempo(segundosDesbloqueo)
                            ),
                            color = AmbarAlerta,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        TextButton(onClick = onBloquearYa) {
                            Text(stringResource(R.string.bloquear_ya), color = TextoPanel)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = textoBloqueo,
                    color = if (bloqueoListo) TextoPanelSuave else AmbarAlerta,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            // Botones en columna a la derecha: estadisticas y configuracion del bloqueo.
            Column {
                if (onAbrirEstadisticas != null) {
                    IconButton(onClick = onAbrirEstadisticas) {
                        Icon(
                            imageVector = Icons.Filled.BarChart,
                            contentDescription = stringResource(R.string.boton_estadisticas),
                            tint = TextoPanel
                        )
                    }
                }
                if (onAbrirBloqueo != null) {
                    IconButton(onClick = onAbrirBloqueo) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.boton_config_bloqueo),
                            tint = TextoPanel
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelElegirMeta(
    metaElegida: Int,
    onElegir: (Int) -> Unit,
    onIniciar: () -> Unit
) {
    Surface(color = FondoPanel, shape = RoundedCornerShape(24.dp)) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
            Text(
                text = stringResource(R.string.meta_titulo),
                color = TextoPanel,
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.height(12.dp))

            // Una "ficha" por cada meta posible
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Recompensa.METAS_MINUTOS.forEach { meta ->
                    FichaMeta(
                        minutos = meta,
                        seleccionada = meta == metaElegida,
                        onClick = { onElegir(meta) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.recompensa_meta, Recompensa.creditosPor(metaElegida)),
                color = TextoPanelSuave,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(16.dp))

            Button(
                onClick = onIniciar,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.boton_iniciar_sesion))
            }
        }
    }
}

@Composable
private fun FichaMeta(
    minutos: Int,
    seleccionada: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fondo = if (seleccionada) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f)
    val texto = if (seleccionada) MaterialTheme.colorScheme.onPrimary else TextoPanel
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(fondo)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    ) {
        Text(
            text = stringResource(R.string.minutos_corto, minutos),
            color = texto,
            fontWeight = if (seleccionada) FontWeight.Bold else FontWeight.Normal,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun PanelEsperando(esperando: EstadoSesion.Esperando, onCancelar: () -> Unit) {
    Surface(color = FondoPanel, shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Filled.Smartphone,
                contentDescription = null,
                tint = if (esperando.enPosicion) AcentoPanel else TextoPanel,
                modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(
                    if (esperando.enPosicion) R.string.esperando_detectado else R.string.esperando_colocar
                ),
                color = if (esperando.enPosicion) AcentoPanel else TextoPanel,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.minutos_meta_elegida, esperando.metaMin),
                color = TextoPanelSuave,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onCancelar) {
                Text(stringResource(R.string.cancelar), color = TextoPanel)
            }
        }
    }
}
