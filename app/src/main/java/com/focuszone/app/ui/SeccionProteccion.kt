package com.focuszone.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.focuszone.app.bloqueo.AdministradorDispositivo
import com.focuszone.app.bloqueo.FiltroDns
import com.focuszone.app.bloqueo.ProteccionTelefono
import com.focuszone.app.ui.componentes.formatearTiempo
import kotlinx.coroutines.delay

/**
 * Tarjeta "Proteccion del telefono" de la configuracion (⚙, con PIN):
 *  1. Bloquear Ajustes (salvo Wi-Fi, Bluetooth, datos, sonido, pantalla, bateria),
 *     con pausa de 15 min.
 *  2. Evitar que se desinstale FocusZone (administrador del dispositivo).
 *  3. Estado del filtro de sitios (DNS privado).
 *
 * Como esta pantalla pide tu PIN, aqui esta la "salida": pausar o quitar.
 */
@Composable
fun SeccionProteccion() {
    val context = LocalContext.current
    val colores = MaterialTheme.colorScheme

    val activa by remember { ProteccionTelefono.observarActiva(context) }.collectAsStateWithLifecycle()
    val pausaHasta by remember { ProteccionTelefono.observarPausa(context) }.collectAsStateWithLifecycle()

    // Estos dos se cambian fuera de la app (en pantallas de Android): se releen al volver.
    var adminActivo by remember { mutableStateOf(AdministradorDispositivo.activo(context)) }
    var servidorDns by remember { mutableStateOf(FiltroDns.servidorActual(context)) }
    var dnsFijado by remember { mutableStateOf(FiltroDns.fijado(context)) }
    var puedeRestaurar by remember { mutableStateOf(FiltroDns.puedeRestaurar(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        adminActivo = AdministradorDispositivo.activo(context)
        servidorDns = FiltroDns.servidorActual(context)
        puedeRestaurar = FiltroDns.puedeRestaurar(context)
    }

    // Cuenta atras de la pausa.
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(pausaHasta) {
        ahora = System.currentTimeMillis()
        while (ahora < pausaHasta) {
            delay(1_000L)
            ahora = System.currentTimeMillis()
        }
    }
    val pausada = activa && ahora < pausaHasta

    Surface(
        color = colores.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // --- 1. Ajustes ---------------------------------------------------
            FilaInterruptor(
                titulo = stringResource(R.string.proteccion_ajustes_titulo),
                descripcion = stringResource(R.string.proteccion_ajustes_desc),
                activado = activa,
                onCambiar = { ProteccionTelefono.activar(context, it) }
            )
            if (activa) {
                if (pausada) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.proteccion_pausada, formatearTiempo((pausaHasta - ahora + 999) / 1000)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colores.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { ProteccionTelefono.reanudar(context) }) {
                            Text(stringResource(R.string.proteccion_reanudar))
                        }
                    }
                } else {
                    TextButton(onClick = { ProteccionTelefono.pausar(context) }) {
                        Text(stringResource(R.string.proteccion_pausar, ProteccionTelefono.MINUTOS_PAUSA))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // --- 2. Desinstalar -----------------------------------------------
            Text(
                stringResource(R.string.proteccion_desinstalar_titulo),
                style = MaterialTheme.typography.bodyLarge,
                color = colores.onSurface
            )
            Text(
                stringResource(R.string.proteccion_desinstalar_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.onSurface.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(4.dp))
            if (adminActivo) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.permiso_activado),
                        style = MaterialTheme.typography.labelLarge,
                        color = colores.primary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        AdministradorDispositivo.desactivar(context)
                        adminActivo = false
                    }) {
                        Text(stringResource(R.string.proteccion_permitir_desinstalar))
                    }
                }
            } else {
                Button(
                    onClick = { AdministradorDispositivo.pedirActivacion(context) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.permiso_activar))
                }
            }

            Spacer(Modifier.height(12.dp))

            // --- 3. Filtro de sitios (DNS privado) ------------------------------
            Text(
                stringResource(R.string.dns_titulo),
                style = MaterialTheme.typography.bodyLarge,
                color = colores.onSurface
            )
            val servidor = servidorDns
            Text(
                if (servidor != null) {
                    stringResource(R.string.dns_activo, servidor)
                } else {
                    stringResource(R.string.dns_sin_configurar)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (servidor != null) colores.primary else colores.error
            )
            Text(
                stringResource(R.string.dns_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.onSurface.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = { FiltroDns.abrirAjustes(context) }, shape = RoundedCornerShape(12.dp)) {
                Text(stringResource(R.string.dns_abrir_ajustes))
            }

            // Filtro "fijado": si alguien cambia el DNS, FocusZone lo devuelve a este.
            val fijado = dnsFijado
            if (fijado != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.dns_fijado, fijado),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        FiltroDns.fijar(context, null)
                        dnsFijado = null
                    }) {
                        Text(stringResource(R.string.dns_quitar_fijado))
                    }
                }
            }
            if (servidor != null && !servidor.equals(fijado, ignoreCase = true)) {
                TextButton(onClick = {
                    FiltroDns.fijar(context, servidor)
                    dnsFijado = servidor
                }) {
                    Text(stringResource(R.string.dns_fijar, servidor))
                }
            }
            Text(
                stringResource(if (puedeRestaurar) R.string.dns_restaurar_activo else R.string.dns_restaurar_inactivo),
                style = MaterialTheme.typography.bodyMedium,
                color = if (puedeRestaurar) colores.primary else colores.onSurface.copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun FilaInterruptor(titulo: String, descripcion: String, activado: Boolean, onCambiar: (Boolean) -> Unit) {
    val colores = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge, color = colores.onSurface)
            Text(
                descripcion,
                style = MaterialTheme.typography.bodyMedium,
                color = colores.onSurface.copy(alpha = 0.7f)
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = activado, onCheckedChange = onCambiar)
    }
}
