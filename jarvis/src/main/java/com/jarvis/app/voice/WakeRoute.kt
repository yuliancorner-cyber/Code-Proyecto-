package com.jarvis.app.voice

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings as AndroidSettings

/** Como se muestra JARVIS al oir "Hey Jarvis". */
enum class WakeRoute {
    /** Abre la ventana de voz directamente (celular desbloqueado). */
    WINDOW,

    /** Con el celular bloqueado: una notificacion de pantalla completa la abre encima del bloqueo. */
    OVER_LOCK_SCREEN,

    /** Sin ventana: escucha y responde solo con la voz (y una notificacion). */
    VOICE_ONLY;

    companion object {
        /**
         * @param overlay permiso de Android "mostrar sobre otras apps".
         * @param xiaomiPopups permiso de Xiaomi "ventanas emergentes en segundo
         *        plano": true / false, o null si no es Xiaomi o no se pudo leer.
         * @param fullScreen permiso de "notificaciones de pantalla completa".
         * @param recentFailures veces seguidas que la ventana no llego a abrirse.
         */
        fun choose(locked: Boolean, overlay: Boolean, xiaomiPopups: Boolean?, fullScreen: Boolean, recentFailures: Int): WakeRoute = when {
            recentFailures >= MAX_FAILURES -> VOICE_ONLY
            xiaomiPopups == false -> VOICE_ONLY
            locked -> if (fullScreen) OVER_LOCK_SCREEN else VOICE_ONLY
            overlay -> WINDOW
            else -> VOICE_ONLY
        }

        /** Tras 2 fallos seguidos ya no se intenta hasta que abras la app (y lo arregles). */
        const val MAX_FAILURES = 2
    }
}

/**
 * Permisos propios de Xiaomi (MIUI / HyperOS). Sin ellos el sistema bloquea
 * EN SILENCIO que JARVIS abra su ventana desde segundo plano o sobre el
 * bloqueo, aunque Android diga que tiene permiso. No hay forma oficial de
 * leerlos: se usa el codigo que usan otras apps, y si falla se responde null.
 */
object XiaomiPermissions {

    // Codigos de Xiaomi conocidos por la comunidad (no documentados oficialmente).
    private const val OP_BACKGROUND_START_ACTIVITY = 10021
    private const val OP_SHOW_WHEN_LOCKED = 10020

    fun isXiaomi(): Boolean =
        listOf(Build.MANUFACTURER, Build.BRAND).any { it.equals("Xiaomi", true) || it.equals("Redmi", true) || it.equals("POCO", true) }

    /** "Display pop-up windows while running in the background". */
    fun backgroundPopups(context: Context): Boolean? = check(context, OP_BACKGROUND_START_ACTIVITY)

    /** "Show on Lock screen". */
    fun lockScreen(context: Context): Boolean? = check(context, OP_SHOW_WHEN_LOCKED)

    private fun check(context: Context, op: Int): Boolean? {
        if (!isXiaomi()) return null
        return try {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java
            )
            (method.invoke(ops, op, Process.myUid(), context.packageName) as Int) == AppOpsManager.MODE_ALLOWED
        } catch (e: Throwable) {
            null
        }
    }

    /** La pantalla de Xiaomi "Other permissions" de JARVIS, o la de la app si no existe. */
    fun settingsIntent(context: Context): Intent {
        val miui = Intent("miui.intent.action.APP_PERM_EDITOR")
            .setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            .putExtra("extra_pkgname", context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val app = Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (isXiaomi() && miui.resolveActivity(context.packageManager) != null) miui else app
    }
}
