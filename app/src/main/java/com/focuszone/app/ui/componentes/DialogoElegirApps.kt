package com.focuszone.app.ui.componentes

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.focuszone.app.R
import com.focuszone.app.bloqueo.AppInstalada
import com.focuszone.app.bloqueo.AppsInstaladas
import com.focuszone.app.logica.ReglasAjustes

/**
 * Lista de apps instaladas con casillas, para elegir cuales bloquea una
 * regla. No salen las que nunca se bloquean (FocusZone, Ajustes, telefono...).
 * Las marcadas aparecen arriba.
 */
@Composable
fun DialogoElegirApps(titulo: String, marcadas: Set<String>, onAlternar: (String) -> Unit, onCerrar: () -> Unit) {
    val context = LocalContext.current
    val colores = MaterialTheme.colorScheme
    // produceState: carga la lista una vez, en segundo plano (puede tardar un poco).
    val apps by produceState<List<AppInstalada>?>(initialValue = null) {
        val todas = AppsInstaladas.cargar(context).filter {
            !AppsInstaladas.protegida(it.paquete) && !ReglasAjustes.vigila(it.paquete)
        }
        // Las ya marcadas primero (el orden se fija al abrir, para que no salten al tocarlas).
        value = todas.sortedByDescending { it.paquete in marcadas }
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text(titulo) },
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
                            Checkbox(checked = app.paquete in marcadas, onCheckedChange = { onAlternar(app.paquete) })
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
