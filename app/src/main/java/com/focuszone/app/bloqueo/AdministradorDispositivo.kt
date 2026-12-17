package com.focuszone.app.bloqueo

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.focuszone.app.R

/**
 * "Administrador del dispositivo": un permiso de Android que, mientras esta
 * activo, impide desinstalar FocusZone (ni desde el menu, ni desde Ajustes, ni
 * con adb desde el PC). Para desinstalarla primero hay que quitarlo, y eso
 * solo se puede desde ⚙ de FocusZone (con tu PIN), porque la pantalla de
 * Ajustes donde se quita queda bloqueada por la proteccion.
 *
 * No pide ningun poder sobre el telefono (ver res/xml/administrador.xml): solo
 * lo usamos por ese efecto de "no se puede desinstalar".
 */
class AdministradorDispositivo : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.admin_aviso_desactivar)

    companion object {
        private fun componente(context: Context) = ComponentName(context, AdministradorDispositivo::class.java)

        private fun gestor(context: Context) = context.getSystemService(DevicePolicyManager::class.java)

        fun activo(context: Context): Boolean = gestor(context).isAdminActive(componente(context))

        /** Abre la pantalla de Android "¿Activar administrador del dispositivo?". */
        fun pedirActivacion(context: Context) {
            ProteccionTelefono.permitirAjustesUnRato(context)
            context.startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componente(context))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, context.getString(R.string.admin_explicacion))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }

        /** Quita el permiso: FocusZone vuelve a poder desinstalarse. */
        fun desactivar(context: Context) {
            gestor(context).removeActiveAdmin(componente(context))
        }
    }
}
