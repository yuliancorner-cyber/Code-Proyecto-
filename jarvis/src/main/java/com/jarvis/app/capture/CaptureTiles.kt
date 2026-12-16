package com.jarvis.app.capture

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Botones de JARVIS en la cortina (ajustes rapidos), junto a WiFi y linterna.
 * Se agregan editando los ajustes rapidos, o desde Settings › Quick capture.
 */
abstract class CaptureTileBase(private val mode: String) : TileService() {

    override fun onStartListening() {
        qsTile?.let {
            it.state = Tile.STATE_INACTIVE
            it.updateTile()
        }
    }

    override fun onClick() {
        // Con el celular bloqueado hay que desbloquear para escribir o dictar.
        if (isLocked) unlockAndRun { open() } else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open() {
        val intent = CaptureActivity.intent(this, mode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this, mode.hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

/** "JARVIS capture": escribir una tarea o nota. */
class CaptureTileService : CaptureTileBase(CaptureActivity.MODE_TASK)

/** "Talk to JARVIS": hablarle. */
class VoiceTileService : CaptureTileBase(CaptureActivity.MODE_VOICE)
