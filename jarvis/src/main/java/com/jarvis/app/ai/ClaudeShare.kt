package com.jarvis.app.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.jarvis.app.data.AppData
import com.jarvis.app.data.Settings
import com.jarvis.app.logic.AiContext
import java.time.LocalDateTime

/**
 * Opcion A, gratis y sin configurar nada: arma un mensaje con tus datos y lo
 * envia a la app de Claude (o a la que elijas) con "Compartir". Ahi lo usas
 * con tu propia cuenta. Tambien queda copiado, por si prefieres pegarlo.
 */
object ClaudeShare {

    const val CLAUDE_PACKAGE = "com.anthropic.claude"

    fun text(data: AppData, settings: Settings, now: LocalDateTime = LocalDateTime.now()): String {
        val context = AiContext.build(data, settings.aboutMe, settings.aiScope, now, AiContext.CLAUDE_BUDGET)
        return AiContext.claudeHandoff(
            context, now, settings.userName,
            spanish = settings.voiceLanguage != Settings.VOICE_ENGLISH
        )
    }

    fun isClaudeInstalled(context: Context): Boolean =
        try {
            context.packageManager.getPackageInfo(CLAUDE_PACKAGE, 0)
            true
        } catch (e: Exception) {
            false
        }

    /**
     * Copia el texto y abre "Compartir": directo a Claude si esta instalada,
     * o el selector de apps si no.
     * @return true si se abrio la app de Claude.
     */
    fun share(context: Context, text: String): Boolean {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("JARVIS context", text))

        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
            .putExtra(Intent.EXTRA_SUBJECT, "My JARVIS data")
        if (isClaudeInstalled(context)) {
            try {
                context.startActivity(Intent(send).setPackage(CLAUDE_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (e: Exception) {
                // La app de Claude no acepta "Compartir": se usa el selector.
            }
        }
        context.startActivity(
            Intent.createChooser(send, "Send your JARVIS data to…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return false
    }
}
