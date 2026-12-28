package com.focuszone.app

import android.app.Application
import android.util.Log
import com.focuszone.app.bloqueo.ReactivadorAccesibilidad
import com.focuszone.app.bloqueo.RegistroCaidas

/**
 * Lo primero que se ejecuta cada vez que FocusZone arranca, sea por lo que sea:
 * la abriste, se encendio el celular, un boton del panel, un aviso de lugar...
 *
 * Es el mejor momento para apuntar por que se habia cerrado y, si el sistema
 * apago el servicio de accesibilidad, volver a encenderlo.
 */
class FocusZoneApp : Application() {

    override fun onCreate() {
        super.onCreate()
        RegistroCaidas.vigilarFallos(this)
        try {
            RegistroCaidas.anotarCierres(this)
            ReactivadorAccesibilidad.alArrancar(this)
        } catch (e: Exception) {
            // Nada de esto debe impedir que FocusZone se abra.
            Log.e("FocusZoneApp", "Error al arrancar", e)
        }
    }
}
