package com.focuszone.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuszone.app.R
import com.focuszone.app.bloqueo.ReactivadorAccesibilidad
import com.focuszone.app.bloqueo.RegistroCaidas
import com.focuszone.app.logica.Caida
import com.focuszone.app.logica.MotivoCaida
import com.focuszone.app.logica.ReglasCaidas
import com.focuszone.app.ui.componentes.fechaRelativa
import com.focuszone.app.ui.componentes.formatearDuracion

/** Cuantas caidas se ven sin tocar "Ver todas". */
private const val CAIDAS_A_LA_VISTA = 3

/**
 * Tarjeta "Si el bloqueo se cae": reactivarlo solo (ReactivadorAccesibilidad)
 * y el historial de caidas con su motivo (RegistroCaidas).
 */
@Composable
fun SeccionCaidas() {
    val context = LocalContext.current
    val colores = MaterialTheme.colorScheme
    val activado by remember { ReactivadorAccesibilidad.observar(context) }.collectAsStateWithLifecycle()
    val caidas by remember { RegistroCaidas.observar(context) }.collectAsStateWithLifecycle()
    var permiso by remember { mutableStateOf(ReactivadorAccesibilidad.tienePermiso(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        permiso = ReactivadorAccesibilidad.tienePermiso(context)
    }
    var verTodas by rememberSaveable { mutableStateOf(false) }

    Surface(
        color = colores.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.reactivar_titulo),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colores.onSurface
                    )
                    Text(
                        stringResource(R.string.reactivar_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.onSurface.copy(alpha = 0.7f)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = activado && permiso,
                    enabled = permiso,
                    onCheckedChange = { ReactivadorAccesibilidad.activar(context, it) }
                )
            }
            if (!permiso) {
                Text(
                    stringResource(R.string.reactivar_falta_permiso),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tertiary
                )
            }

            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.caidas_titulo),
                style = MaterialTheme.typography.bodyLarge,
                color = colores.onSurface
            )
            if (caidas.isEmpty()) {
                Text(
                    stringResource(R.string.caidas_vacio),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.onSurface.copy(alpha = 0.7f)
                )
            }
            (if (verTodas) caidas else caidas.take(CAIDAS_A_LA_VISTA)).forEach { FilaCaida(it) }
            if (caidas.size > CAIDAS_A_LA_VISTA) {
                TextButton(onClick = { verTodas = !verTodas }) {
                    Text(
                        if (verTodas) stringResource(R.string.caidas_ver_menos)
                        else stringResource(R.string.caidas_ver_todas, caidas.size)
                    )
                }
            }
        }
    }
}

@Composable
private fun FilaCaida(caida: Caida) {
    val colores = MaterialTheme.colorScheme
    val hasta = caida.hasta
    val vuelta = when {
        hasta == null -> stringResource(R.string.caida_sigue)
        hasta == ReglasCaidas.DESCONOCIDO -> null
        else -> stringResource(
            if (caida.sola) R.string.caida_volvio_sola else R.string.caida_volvio,
            duracion(hasta - caida.desde)
        )
    }
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(
            listOfNotNull(fechaRelativa(caida.desde), vuelta).joinToString(" · "),
            style = MaterialTheme.typography.labelLarge,
            color = if (hasta == null) colores.error else colores.primary
        )
        Text(
            stringResource(textoMotivo(caida.motivo)),
            style = MaterialTheme.typography.bodyMedium,
            color = colores.onSurface
        )
        if (caida.interruptorApagado && caida.motivo != MotivoCaida.INTERRUPTOR) {
            Text(
                stringResource(R.string.caida_interruptor_apagado),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.onSurface
            )
        }
        if (caida.detalle.isNotEmpty()) {
            Text(
                caida.detalle,
                style = MaterialTheme.typography.bodySmall,
                color = colores.onSurface.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun duracion(millis: Long): String {
    val minutos = (millis / 60_000).toInt()
    return if (minutos < 1) stringResource(R.string.duracion_segundos) else formatearDuracion(minutos)
}

@StringRes
private fun textoMotivo(motivo: MotivoCaida): Int = when (motivo) {
    MotivoCaida.FORZADO -> R.string.caida_forzado
    MotivoCaida.MEMORIA -> R.string.caida_memoria
    MotivoCaida.GOLPE -> R.string.caida_golpe
    MotivoCaida.CONSUMO -> R.string.caida_consumo
    MotivoCaida.FALLO -> R.string.caida_fallo
    MotivoCaida.COLGADA -> R.string.caida_colgada
    MotivoCaida.PERMISO -> R.string.caida_permiso
    MotivoCaida.INTERRUPTOR -> R.string.caida_interruptor
    MotivoCaida.PARADO -> R.string.caida_parado
    MotivoCaida.OTRO -> R.string.caida_otro
}
