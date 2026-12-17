package com.focuszone.app.bloqueo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Arranca el guardian (y registra las geocercas de las reglas de lugar) al
 * encender el celular y despues de instalar una version nueva de FocusZone,
 * sin tener que abrir la app.
 */
class ReceptorArranque : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, "android.intent.action.QUICKBOOT_POWERON" -> {
                // Android borra las geocercas al apagarse: hasta que vuelvan a
                // avisar, no se sabe si estas en tus lugares (y eso bloquea).
                CondicionesBloqueo.olvidarEstados(context)
                UbicacionBloqueo.registrar(context)
                ServicioGuardian.iniciar(context)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                UbicacionBloqueo.registrar(context)
                ServicioGuardian.iniciar(context)
            }
        }
    }
}
