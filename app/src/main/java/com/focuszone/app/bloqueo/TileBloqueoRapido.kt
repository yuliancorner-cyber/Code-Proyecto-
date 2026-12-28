package com.focuszone.app.bloqueo

import android.app.AlertDialog
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.focuszone.app.R
import com.focuszone.app.logica.ReglasBloqueoRapido
import java.time.Instant
import java.time.ZoneId

/**
 * Boton "Bloqueo rápido" del panel de ajustes rapidos. Al tocarlo eliges
 * 30, 60 o 120 minutos y todo lo marcado queda bloqueado ese rato, como en
 * una sesion de estudio pero sin dar saldo. NO se puede cancelar; si ya esta
 * en marcha, el menu solo deja alargarlo. Ver ReglasBloqueoRapido.
 */
class TileBloqueoRapido : TileService() {

    private companion object {
        /** Tema de dialogo del sistema (claro u oscuro segun el telefono). */
        val TEMA = android.R.style.Theme_DeviceDefault_Dialog_Alert
    }

    override fun onStartListening() = actualizar()

    override fun onClick() {
        if (isLocked) unlockAndRun { elegir() } else elegir()
    }

    private fun elegir() {
        if (!BloqueoActual.hayAlgoMarcado(this)) {
            showDialog(
                AlertDialog.Builder(this, TEMA)
                    .setTitle(R.string.tile_rapido)
                    .setMessage(R.string.rapido_sin_nada)
                    .setPositiveButton(R.string.listo, null)
                    .create()
            )
            return
        }
        val activo = BloqueoRapido.activo(this)
        val opciones = ReglasBloqueoRapido.DURACIONES_MINUTOS
        val etiquetas = opciones.map {
            getString(if (activo) R.string.rapido_opcion_mas else R.string.rapido_opcion, it)
        }.toTypedArray()
        val titulo = if (activo) getString(R.string.rapido_titulo_activo, horaFin()) else getString(R.string.rapido_titulo)
        showDialog(
            AlertDialog.Builder(this, TEMA)
                .setTitle(titulo)
                .setItems(etiquetas) { _, i ->
                    BloqueoRapido.alargar(this, opciones[i])
                    actualizar()
                }
                .setNegativeButton(R.string.cancelar, null)
                .create()
        )
    }

    private fun actualizar() {
        val tile = qsTile ?: return
        val activo = BloqueoRapido.activo(this)
        tile.state = if (activo) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_rapido)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (activo) getString(R.string.tile_hasta, horaFin()) else null
        }
        tile.updateTile()
    }

    private fun horaFin(): String = RevisorDormir.hora(
        Instant.ofEpochMilli(BloqueoRapido.hasta(this)).atZone(ZoneId.systemDefault()).toLocalDateTime()
    )
}
