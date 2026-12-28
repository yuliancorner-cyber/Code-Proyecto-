package com.focuszone.app.ui

import android.Manifest
import android.app.TimePickerDialog
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.focuszone.app.bloqueo.AppsBloqueadas
import com.focuszone.app.bloqueo.CondicionesBloqueo
import com.focuszone.app.bloqueo.PermisosBloqueo
import com.focuszone.app.bloqueo.ProteccionTelefono
import com.focuszone.app.bloqueo.RevisorDormir
import com.focuszone.app.bloqueo.SeccionesBloqueadas
import com.focuszone.app.bloqueo.UbicacionBloqueo
import com.focuszone.app.logica.ReglasCondiciones
import com.focuszone.app.logica.ReglasCondiciones.Condicion
import com.focuszone.app.logica.ReglasCondiciones.EstadoLugar
import com.focuszone.app.logica.ReglasCondiciones.Horario
import com.focuszone.app.logica.ReglasCondiciones.Lugar
import com.focuszone.app.logica.Subventana
import com.focuszone.app.ui.componentes.DialogoElegirApps
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val LUNES_A_VIERNES = setOf(
    DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY
)
private val FIN_DE_SEMANA = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

/**
 * Tarjeta "Cuándo bloquear" de la configuracion (⚙, con PIN): reglas de
 * horario y/o lugar. Sin reglas, el bloqueo de apps y secciones funciona
 * siempre; con reglas, solo cuando se cumple alguna (ver ReglasCondiciones).
 */
@Composable
fun SeccionCondiciones() {
    val context = LocalContext.current
    val colores = MaterialTheme.colorScheme

    val reglas by remember { CondicionesBloqueo.observar(context) }.collectAsStateWithLifecycle()
    val estados by remember { CondicionesBloqueo.observarEstados(context) }.collectAsStateWithLifecycle()
    val medida by UbicacionBloqueo.ultimaMedida.collectAsStateWithLifecycle()
    var comprobando by remember { mutableStateOf(false) }

    // El permiso se da en una pantalla de Android: se relee al volver.
    var permisoSiempre by remember { mutableStateOf(UbicacionBloqueo.tienePermisoSiempre(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val antes = permisoSiempre
        permisoSiempre = UbicacionBloqueo.tienePermisoSiempre(context)
        if (permisoSiempre && !antes) UbicacionBloqueo.registrar(context)
    }

    // "Ahora": se refresca cada 30 s para que el estado cambie solo al empezar o acabar un horario.
    var ahora by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            ahora = LocalDateTime.now()
        }
    }
    val hayReglas = ReglasCondiciones.vigentes(reglas).isNotEmpty()
    val vigente = ReglasCondiciones.bloqueoVigente(reglas, ahora) { estados[it] ?: EstadoLugar.DESCONOCIDO }
    val necesitaUbicacion = reglas.any { it.activa && it.lugar != null }

    var editando by remember { mutableStateOf<Condicion?>(null) }

    // Permisos de ubicacion: primero "precisa" (dialogo normal) y luego "todo el tiempo".
    val pedirSiempre = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        permisoSiempre = UbicacionBloqueo.tienePermisoSiempre(context)
        if (permisoSiempre) {
            UbicacionBloqueo.registrar(context)
        } else if (!concedido) {
            // Android ya no muestra el dialogo: a mano en Info de la app > Permisos > Ubicacion.
            PermisosBloqueo.abrirAjustesDeLaApp(context)
        }
    }
    val pedirPrecisa = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permisoSiempre = UbicacionBloqueo.tienePermisoSiempre(context)
        if (UbicacionBloqueo.tienePermiso(context) && !permisoSiempre && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ProteccionTelefono.permitirAjustesUnRato(context)
            pedirSiempre.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        } else if (permisoSiempre) {
            UbicacionBloqueo.registrar(context)
        }
    }
    val pedirPermisoUbicacion: () -> Unit = {
        if (!UbicacionBloqueo.tienePermiso(context)) {
            pedirPrecisa.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // En Android 11+ esto abre la pantalla de permisos: la proteccion la deja pasar un rato.
            ProteccionTelefono.permitirAjustesUnRato(context)
            pedirSiempre.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    Surface(
        color = colores.surface,
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.condiciones_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.onSurface.copy(alpha = 0.7f)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    when {
                        !hayReglas -> R.string.condiciones_ahora_siempre
                        vigente -> R.string.condiciones_ahora_bloqueo
                        else -> R.string.condiciones_ahora_libre
                    }
                ),
                style = MaterialTheme.typography.labelLarge,
                color = if (hayReglas && !vigente) colores.tertiary else colores.primary
            )

            reglas.forEach { c ->
                FilaCondicion(
                    condicion = c,
                    estado = estados[c.id] ?: EstadoLugar.DESCONOCIDO,
                    medida = medida,
                    cumpleAhora = ReglasCondiciones.cumple(c, ahora, estados[c.id] ?: EstadoLugar.DESCONOCIDO),
                    onAlternar = { CondicionesBloqueo.alternar(context, c.id) },
                    onEditar = { editando = c }
                )
            }

            if (necesitaUbicacion && permisoSiempre) {
                TextButton(
                    enabled = !comprobando,
                    onClick = {
                        comprobando = true
                        UbicacionBloqueo.comprobarAhora(context) { comprobando = false }
                    }
                ) {
                    Text(stringResource(if (comprobando) R.string.condiciones_comprobando else R.string.condiciones_comprobar))
                }
                Text(
                    stringResource(R.string.condiciones_xiaomi),
                    style = MaterialTheme.typography.bodySmall,
                    color = colores.onSurface.copy(alpha = 0.6f)
                )
            }

            if (necesitaUbicacion && !permisoSiempre) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.condiciones_falta_permiso),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.error
                )
                TextButton(onClick = pedirPermisoUbicacion) {
                    Text(stringResource(R.string.condiciones_dar_permiso))
                }
            }

            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    editando = Condicion(
                        id = System.currentTimeMillis(),
                        nombre = "",
                        horario = Horario(LUNES_A_VIERNES, 8 * 60, 12 * 60)
                    )
                },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.condiciones_agregar))
            }
        }
    }

    editando?.let { inicial ->
        DialogoCondicion(
            inicial = inicial,
            esNueva = reglas.none { it.id == inicial.id },
            onGuardar = { nueva ->
                CondicionesBloqueo.guardar(context, nueva)
                editando = null
                // Una regla con lugar necesita el permiso de ubicacion "todo el tiempo".
                if (nueva.lugar != null && !UbicacionBloqueo.tienePermisoSiempre(context)) pedirPermisoUbicacion()
            },
            onEliminar = {
                CondicionesBloqueo.eliminar(context, inicial.id)
                editando = null
            },
            onCerrar = { editando = null }
        )
    }
}

@Composable
private fun FilaCondicion(
    condicion: Condicion,
    estado: EstadoLugar,
    medida: UbicacionBloqueo.Medida?,
    cumpleAhora: Boolean,
    onAlternar: () -> Unit,
    onEditar: () -> Unit
) {
    val colores = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEditar)
            .padding(vertical = 6.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                condicion.nombre + if (condicion.activa && cumpleAhora) " ●" else "",
                style = MaterialTheme.typography.bodyLarge,
                color = colores.onSurface
            )
            condicion.horario?.let {
                Text(
                    "🕒 " + textoDias(it.dias) + " · " + textoFranja(it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.onSurface.copy(alpha = 0.7f)
                )
            }
            Text(
                "🔒 " + if (condicion.apps == null && condicion.secciones == null) {
                    stringResource(R.string.condiciones_usa_general)
                } else {
                    stringResource(
                        R.string.condiciones_usa_propia,
                        condicion.apps?.size ?: 0,
                        condicion.secciones?.size ?: 0
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colores.onSurface.copy(alpha = 0.7f)
            )
            condicion.lugar?.let {
                Text(
                    "📍 " + stringResource(R.string.condiciones_radio, it.radioMetros) + " · " + textoEstado(estado) +
                        // Ultima medida: "a 340 m (±20 m), 14:32".
                        (medida?.let { m ->
                            m.distancias[condicion.id]?.let { metros ->
                                " · " + stringResource(
                                    R.string.lugar_distancia,
                                    metros,
                                    m.precisionMetros,
                                    RevisorDormir.hora(
                                        LocalDateTime.ofInstant(Instant.ofEpochMilli(m.cuandoMillis), ZoneId.systemDefault())
                                    )
                                )
                            }
                        } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.onSurface.copy(alpha = 0.7f)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = condicion.activa, onCheckedChange = { onAlternar() })
    }
}

/** Crear o editar una regla: nombre, horario (dias + desde/hasta) y/o lugar (+ radio). */
@Composable
private fun DialogoCondicion(
    inicial: Condicion,
    esNueva: Boolean,
    onGuardar: (Condicion) -> Unit,
    onEliminar: () -> Unit,
    onCerrar: () -> Unit
) {
    val context = LocalContext.current
    val colores = MaterialTheme.colorScheme

    var nombre by remember { mutableStateOf(inicial.nombre) }
    var conHorario by remember { mutableStateOf(inicial.horario != null) }
    var dias by remember { mutableStateOf(inicial.horario?.dias ?: LUNES_A_VIERNES) }
    var inicio by remember { mutableIntStateOf(inicial.horario?.inicioMinutos ?: (8 * 60)) }
    var fin by remember { mutableIntStateOf(inicial.horario?.finMinutos ?: (12 * 60)) }
    var conLugar by remember { mutableStateOf(inicial.lugar != null) }
    var centro by remember { mutableStateOf(inicial.lugar) }
    var radio by remember { mutableIntStateOf(inicial.lugar?.radioMetros ?: ReglasCondiciones.RADIO_POR_DEFECTO) }
    var buscando by remember { mutableStateOf(false) }
    var errorUbicacion by remember { mutableStateOf(false) }
    // Que bloquea: la lista general, o una propia (empieza como copia de la general).
    var listaPropia by remember { mutableStateOf(inicial.apps != null || inicial.secciones != null) }
    var apps by remember { mutableStateOf(inicial.apps ?: AppsBloqueadas.observar(context).value) }
    var secciones by remember { mutableStateOf(inicial.secciones ?: SeccionesBloqueadas.actuales(context)) }
    var eligiendoApps by remember { mutableStateOf(false) }

    val usarUbicacionActual: () -> Unit = {
        buscando = true
        errorUbicacion = false
        UbicacionBloqueo.obtenerActual(context) { ubicacion ->
            buscando = false
            if (ubicacion == null) {
                errorUbicacion = true
            } else {
                centro = Lugar(ubicacion.latitude, ubicacion.longitude, radio)
            }
        }
    }
    val pedirPrecisa = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (UbicacionBloqueo.tienePermiso(context)) usarUbicacionActual() else errorUbicacion = true
    }

    val nombrePorDefecto = stringResource(R.string.condiciones_nombre_defecto)
    val resultado = Condicion(
        id = inicial.id,
        nombre = nombre.trim().ifEmpty { nombrePorDefecto },
        activa = inicial.activa,
        horario = if (conHorario) Horario(dias, inicio, fin) else null,
        lugar = if (conLugar) centro?.copy(radioMetros = radio) else null,
        apps = if (listaPropia) apps else null,
        secciones = if (listaPropia) secciones else null
    )
    val puedeGuardar = ReglasCondiciones.valida(resultado) && (!conLugar || centro != null)

    AlertDialog(
        onDismissRequest = onCerrar,
        title = {
            Text(stringResource(if (esNueva) R.string.condiciones_nueva else R.string.condiciones_editar))
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it.take(40) },
                    label = { Text(stringResource(R.string.condiciones_nombre)) },
                    placeholder = { Text(stringResource(R.string.condiciones_nombre_ejemplo)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // --- Horario ---------------------------------------------------
                FilaMarcar(stringResource(R.string.condiciones_con_horario), conHorario) { conHorario = it }
                if (conHorario) {
                    SelectorDias(dias) { dia -> dias = if (dia in dias) dias - dia else dias + dia }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.condiciones_desde), color = colores.onSurface)
                        Spacer(Modifier.width(8.dp))
                        BotonHora(inicio) { inicio = it }
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.condiciones_hasta), color = colores.onSurface)
                        Spacer(Modifier.width(8.dp))
                        BotonHora(fin) { fin = it }
                    }
                    if (inicio == fin || inicio > fin) {
                        Text(
                            stringResource(if (inicio == fin) R.string.condiciones_todo_el_dia else R.string.condiciones_cruza_medianoche),
                            style = MaterialTheme.typography.bodySmall,
                            color = colores.onSurface.copy(alpha = 0.7f)
                        )
                    }
                }

                // --- Lugar -----------------------------------------------------
                FilaMarcar(stringResource(R.string.condiciones_con_lugar), conLugar) { conLugar = it }
                if (conLugar) {
                    Text(
                        stringResource(R.string.condiciones_lugar_ayuda),
                        style = MaterialTheme.typography.bodySmall,
                        color = colores.onSurface.copy(alpha = 0.7f)
                    )
                    OutlinedButton(
                        enabled = !buscando,
                        onClick = {
                            if (UbicacionBloqueo.tienePermiso(context)) {
                                usarUbicacionActual()
                            } else {
                                pedirPrecisa.launch(
                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                )
                            }
                        }
                    ) {
                        Text(
                            stringResource(
                                when {
                                    buscando -> R.string.condiciones_buscando
                                    centro == null -> R.string.condiciones_usar_ubicacion
                                    else -> R.string.condiciones_cambiar_ubicacion
                                }
                            )
                        )
                    }
                    val c = centro
                    when {
                        errorUbicacion -> Text(
                            stringResource(R.string.condiciones_error_ubicacion),
                            style = MaterialTheme.typography.bodySmall,
                            color = colores.error
                        )
                        c != null -> Text(
                            stringResource(R.string.condiciones_lugar_guardado, String.format(Locale.US, "%.5f, %.5f", c.latitud, c.longitud)),
                            style = MaterialTheme.typography.bodySmall,
                            color = colores.primary
                        )
                    }
                    Text(
                        stringResource(R.string.condiciones_radio, radio),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.onSurface
                    )
                    // 100 a 500 m de 50 en 50: 7 marcas intermedias.
                    Slider(
                        value = radio.toFloat(),
                        onValueChange = { radio = ((it / 50f).roundToInt() * 50) },
                        valueRange = ReglasCondiciones.RADIO_MINIMO.toFloat()..ReglasCondiciones.RADIO_MAXIMO.toFloat(),
                        steps = 7
                    )
                }

                if (conHorario && conLugar) {
                    Text(
                        stringResource(R.string.condiciones_ambos),
                        style = MaterialTheme.typography.bodySmall,
                        color = colores.tertiary
                    )
                }

                // --- Que bloquea -------------------------------------------------
                FilaMarcar(stringResource(R.string.condiciones_lista_propia), listaPropia) { listaPropia = it }
                if (!listaPropia) {
                    Text(
                        stringResource(R.string.condiciones_lista_general_ayuda),
                        style = MaterialTheme.typography.bodySmall,
                        color = colores.onSurface.copy(alpha = 0.7f)
                    )
                } else {
                    OutlinedButton(onClick = { eligiendoApps = true }) {
                        Text(stringResource(R.string.condiciones_elegir_apps, apps.size))
                    }
                    Subventana.entries.forEach { seccion ->
                        FilaMarcar(stringResource(SeccionesBloqueadas.nombre(seccion)), seccion in secciones) { marcar ->
                            secciones = if (marcar) secciones + seccion else secciones - seccion
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = puedeGuardar, onClick = { onGuardar(resultado) }) {
                Text(stringResource(R.string.condiciones_guardar))
            }
        },
        dismissButton = {
            Row {
                if (!esNueva) {
                    TextButton(onClick = onEliminar) {
                        Text(stringResource(R.string.condiciones_eliminar), color = colores.error)
                    }
                }
                TextButton(onClick = onCerrar) {
                    Text(stringResource(R.string.cancelar))
                }
            }
        }
    )

    // Encima del dialogo de la regla: la lista de apps propia.
    if (eligiendoApps) {
        DialogoElegirApps(
            titulo = stringResource(R.string.condiciones_apps_titulo),
            marcadas = apps,
            onAlternar = { paquete -> apps = if (paquete in apps) apps - paquete else apps + paquete },
            onCerrar = { eligiendoApps = false }
        )
    }
}

@Composable
private fun FilaMarcar(texto: String, marcado: Boolean, onCambiar: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCambiar(!marcado) }
    ) {
        Checkbox(checked = marcado, onCheckedChange = onCambiar)
        Text(texto, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Siete circulos L M X J V S D: tocar uno lo marca o desmarca. */
@Composable
private fun SelectorDias(dias: Set<DayOfWeek>, onAlternar: (DayOfWeek) -> Unit) {
    val colores = MaterialTheme.colorScheme
    val letras = stringResource(R.string.dias_letras)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        DayOfWeek.entries.forEach { dia ->
            val marcado = dia in dias
            Surface(
                shape = CircleShape,
                color = if (marcado) colores.primary else colores.surfaceVariant,
                modifier = Modifier
                    .size(32.dp)
                    .clickable { onAlternar(dia) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        letras.getOrElse(dia.value - 1) { '?' }.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (marcado) colores.onPrimary else colores.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** Boton con la hora ("08:00"); al tocarlo abre el reloj de Android para elegirla. */
@Composable
internal fun BotonHora(minutos: Int, habilitado: Boolean = true, onElegir: (Int) -> Unit) {
    val context = LocalContext.current
    OutlinedButton(enabled = habilitado, onClick = {
        TimePickerDialog(context, { _, h, m -> onElegir(h * 60 + m) }, minutos / 60, minutos % 60, true).show()
    }) {
        Text(textoHora(minutos))
    }
}

internal fun textoHora(minutos: Int): String = String.format(Locale.US, "%02d:%02d", minutos / 60, minutos % 60)

@Composable
private fun textoFranja(h: Horario): String =
    if (h.inicioMinutos == h.finMinutos) stringResource(R.string.condiciones_todo_el_dia_corto)
    else textoHora(h.inicioMinutos) + "–" + textoHora(h.finMinutos)

@Composable
private fun textoDias(dias: Set<DayOfWeek>): String = when (dias) {
    DayOfWeek.entries.toSet() -> stringResource(R.string.dias_todos)
    LUNES_A_VIERNES -> stringResource(R.string.dias_lunes_a_viernes)
    FIN_DE_SEMANA -> stringResource(R.string.dias_fin_de_semana)
    else -> {
        val letras = stringResource(R.string.dias_letras)
        dias.sorted().joinToString(" ") { letras.getOrElse(it.value - 1) { '?' }.toString() }
    }
}

@Composable
private fun textoEstado(estado: EstadoLugar): String = stringResource(
    when (estado) {
        EstadoLugar.DENTRO -> R.string.lugar_dentro
        EstadoLugar.FUERA -> R.string.lugar_fuera
        EstadoLugar.DESCONOCIDO -> R.string.lugar_desconocido
    }
)
