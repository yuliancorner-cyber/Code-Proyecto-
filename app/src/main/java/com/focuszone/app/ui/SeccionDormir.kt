package com.focuszone.app.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuszone.app.R
import com.focuszone.app.bloqueo.AppInstalada
import com.focuszone.app.bloqueo.AppsInstaladas
import com.focuszone.app.bloqueo.FiltroDns
import com.focuszone.app.bloqueo.ModoDormir
import com.focuszone.app.bloqueo.ModoSilencio
import com.focuszone.app.bloqueo.RevisorDormir
import com.focuszone.app.logica.ReglasAjustes
import com.focuszone.app.logica.ReglasDormir
import com.focuszone.app.logica.ReglasDormir.Config
import com.focuszone.app.logica.ReglasDormir.Fase
import com.focuszone.app.logica.ReglasDormir.Horario
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/**
 * Tarjeta "Modo dormir" de la configuracion (⚙, con PIN): horario de cada
 * noche, apps permitidas de noche y estado. Durante el modo dormir y en las
 * 2 h previas no se puede cambiar nada (salvo encenderlo).
 */
@Composable
fun SeccionDormir() {
    val context = LocalContext.current
    val colores = MaterialTheme.colorScheme

    val config by remember { ModoDormir.observar(context) }.collectAsStateWithLifecycle()
    val permitidas by remember { ModoDormir.observarPermitidas(context) }.collectAsStateWithLifecycle()

    // Se refresca cada 30 s: la fase y el "se puede editar" cambian con la hora.
    var ahora by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            ahora = LocalDateTime.now()
        }
    }
    val (fase, noche) = ReglasDormir.estado(config, ahora)
    val bloqueada = ReglasDormir.edicionBloqueada(config, ahora)
    var verApps by remember { mutableStateOf(false) }

    val noSePuede = stringResource(R.string.dormir_no_editable)
    val guardar: (Config) -> Unit = { nueva ->
        if (!ModoDormir.guardar(context, nueva)) Toast.makeText(context, noSePuede, Toast.LENGTH_LONG).show()
    }

    Surface(
        color = colores.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.dormir_interruptor), style = MaterialTheme.typography.bodyLarge, color = colores.onSurface)
                    Text(
                        stringResource(R.string.dormir_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.onSurface.copy(alpha = 0.7f)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = config.activo,
                    // Apagarlo cuenta como "cambiar": no se puede de noche ni poco antes.
                    enabled = !config.activo || !bloqueada,
                    onCheckedChange = { guardar(config.copy(activo = it)) }
                )
            }

            if (config.activo) {
                Text(
                    when (fase) {
                        Fase.LIBRE -> stringResource(R.string.dormir_estado_libre)
                        Fase.TRANSICION -> stringResource(R.string.dormir_estado_transicion, noche?.let { RevisorDormir.hora(it.inicio) } ?: "")
                        Fase.NOCHE -> stringResource(R.string.dormir_estado_noche, noche?.let { RevisorDormir.hora(it.fin) } ?: "")
                        Fase.MANANA -> stringResource(R.string.dormir_estado_manana, noche?.let { RevisorDormir.hora(it.finManana) } ?: "")
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (fase == Fase.LIBRE) colores.primary else colores.tertiary
                )
            }

            Spacer(Modifier.height(4.dp))
            FilaHorario(
                titulo = stringResource(R.string.dormir_semana),
                horario = config.semana,
                habilitado = !bloqueada,
                onCambiar = { guardar(config.copy(semana = it)) }
            )
            FilaHorario(
                titulo = stringResource(R.string.dormir_finde),
                horario = config.finde,
                habilitado = !bloqueada,
                onCambiar = { guardar(config.copy(finde = it)) }
            )

            Text(
                stringResource(R.string.dormir_fases),
                style = MaterialTheme.typography.bodySmall,
                color = colores.onSurface.copy(alpha = 0.7f)
            )

            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.dormir_permitidas_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.onSurface.copy(alpha = 0.7f)
            )
            OutlinedButton(enabled = !bloqueada, onClick = { verApps = true }) {
                Text(stringResource(R.string.dormir_permitidas_boton, permitidas.size))
            }

            if (bloqueada) {
                Text(noSePuede, style = MaterialTheme.typography.bodyMedium, color = colores.tertiary)
            }
            if (!FiltroDns.puedeRestaurar(context)) {
                Text(
                    stringResource(R.string.dormir_sin_gris),
                    style = MaterialTheme.typography.bodySmall,
                    color = colores.onSurface.copy(alpha = 0.7f)
                )
            }
            if (!ModoSilencio.tienePermiso(context)) {
                Text(
                    stringResource(R.string.dormir_sin_no_molestar),
                    style = MaterialTheme.typography.bodySmall,
                    color = colores.onSurface.copy(alpha = 0.7f)
                )
            }
        }
    }

    if (verApps) {
        DialogoAppsPermitidas(
            permitidas = permitidas,
            onAlternar = { paquete ->
                if (!ModoDormir.alternarPermitida(context, paquete)) {
                    Toast.makeText(context, noSePuede, Toast.LENGTH_LONG).show()
                }
            },
            onCerrar = { verApps = false }
        )
    }
}

/** "Noches de domingo a jueves: Dormir [23:00] Despertar [07:00]". */
@Composable
private fun FilaHorario(titulo: String, horario: Horario, habilitado: Boolean, onCambiar: (Horario) -> Unit) {
    val colores = MaterialTheme.colorScheme
    Column {
        Text(titulo, style = MaterialTheme.typography.bodyMedium, color = colores.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.dormir_hora_dormir), color = colores.onSurface)
            Spacer(Modifier.width(6.dp))
            BotonHora(horario.dormirMinutos, habilitado) { onCambiar(horario.copy(dormirMinutos = it)) }
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.dormir_hora_despertar), color = colores.onSurface)
            Spacer(Modifier.width(6.dp))
            BotonHora(horario.despertarMinutos, habilitado) { onCambiar(horario.copy(despertarMinutos = it)) }
        }
    }
}

/** Lista de apps para marcar cuales se pueden usar de noche. */
@Composable
private fun DialogoAppsPermitidas(permitidas: Set<String>, onAlternar: (String) -> Unit, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val colores = MaterialTheme.colorScheme
    // Sin Ajustes ni FocusZone, ni lo que ya se permite siempre (reloj, telefono...).
    val apps by produceState<List<AppInstalada>?>(initialValue = null) {
        value = AppsInstaladas.cargar(context).filter {
            !ReglasAjustes.vigila(it.paquete) &&
                !AppsInstaladas.esFocusZone(it.paquete) &&
                !ModoDormir.permitidaDeNoche(context, it.paquete).let { siempre -> siempre && it.paquete !in permitidas }
        }
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(stringResource(R.string.dormir_permitidas_titulo)) },
        text = {
            val lista = apps
            if (lista == null) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(lista, key = { it.paquete }) { app ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAlternar(app.paquete) }
                                .padding(vertical = 4.dp)
                        ) {
                            Image(bitmap = app.icono, contentDescription = null, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(app.nombre, color = colores.onSurface, modifier = Modifier.weight(1f))
                            Checkbox(checked = app.paquete in permitidas, onCheckedChange = { onAlternar(app.paquete) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCerrar) { Text(stringResource(R.string.listo)) }
        }
    )
}
