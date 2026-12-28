package com.focuszone.app.sesion

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.focuszone.app.MainActivity
import com.focuszone.app.R

/**
 * Boton "Sesión de estudio" del panel de ajustes rapidos (la cortina de
 * arriba del telefono, junto a Wi-Fi y linterna). Abre FocusZone y empieza
 * una sesion con la ultima meta que usaste.
 *
 * Un "TileService" es un servicio pequeño que Android usa para dibujar el
 * boton y avisar cuando lo tocas. Para añadirlo: abre el panel, toca el
 * lapiz (editar) y arrastra "Sesión de estudio" a la zona de botones.
 */
class TileSesion : TileService() {

    override fun onStartListening() {
        val tile = qsTile ?: return
        val enCurso = SesionActual.bloqueoActivo
        tile.state = if (enCurso) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_sesion)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (enCurso) getString(R.string.tile_sesion_en_curso) else null
        }
        tile.updateTile()
    }

    override fun onClick() {
        // Con el telefono bloqueado, primero hay que desbloquearlo.
        if (isLocked) unlockAndRun { abrir() } else abrir()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun abrir() {
        // Si ya hay una sesion en marcha, solo se abre FocusZone.
        if (!SesionActual.bloqueoActivo) AccesoRapido.pedirSesion()
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+: hay que pasar un PendingIntent ("intencion para mas tarde").
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
