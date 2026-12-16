package com.jarvis.app.capture

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.jarvis.app.R

/**
 * Atajos del icono: manten pulsado el icono de JARVIS y aparecen
 * "New task", "New note" y "Talk to JARVIS". Tambien se pueden arrastrar a
 * la pantalla de inicio como iconos sueltos.
 */
object Shortcuts {
    fun install(context: Context) {
        val list = listOf(
            shortcut(context, "task", "New task", R.drawable.ic_shortcut_task, CaptureActivity.MODE_TASK),
            shortcut(context, "note", "New note", R.drawable.ic_shortcut_note, CaptureActivity.MODE_NOTE),
            shortcut(context, "voice", "Talk to JARVIS", R.drawable.ic_shortcut_mic, CaptureActivity.MODE_VOICE)
        )
        try {
            ShortcutManagerCompat.setDynamicShortcuts(context, list)
        } catch (e: Exception) {
            // Algunos launchers no admiten atajos: no pasa nada.
        }
    }

    private fun shortcut(context: Context, id: String, label: String, icon: Int, mode: String) =
        ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(IconCompat.createWithResource(context, icon))
            .setIntent(CaptureActivity.intent(context, mode))
            .build()
}
