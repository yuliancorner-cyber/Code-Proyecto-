package com.jarvis.app.inbox

import android.content.Context
import android.text.format.DateFormat
import com.jarvis.app.ai.AiEngine
import com.jarvis.app.ai.Assistant
import com.jarvis.app.calendar.PhoneCalendar
import com.jarvis.app.data.InboxItem
import com.jarvis.app.data.Settings
import com.jarvis.app.logic.BusyBlock
import com.jarvis.app.logic.BusyLogic
import com.jarvis.app.logic.DraftIntent
import com.jarvis.app.logic.ReplyDrafts
import java.time.LocalDateTime

/**
 * Ayuda para responder: si estas ocupado segun el calendario y la respuesta
 * que redacta la IA. La IA solo ve el chat y cuando estas libre (nunca tus
 * tareas, notas ni los nombres de tus eventos), y nunca envia nada: el texto
 * queda en el campo para que lo revises y toques Send.
 */
object ReplyAssist {

    /** El rato ocupado de ahora segun tu calendario, o null (libre o sin calendario). */
    suspend fun busyNow(context: Context, settings: Settings, now: LocalDateTime = LocalDateTime.now()): BusyBlock? {
        if (!PhoneCalendar.isOn(context, settings)) return null
        return BusyLogic.blockAt(PhoneCalendar.events(context, settings, now.toLocalDate(), 1), now)
    }

    /**
     * Antes de mandar un chat a una IA en la nube se pregunta, salvo que
     * activaras "Let the AI read these messages". La del celular no sale de el.
     */
    fun needsConfirm(settings: Settings): Boolean =
        AiEngine.of(settings.aiEngine) == AiEngine.CLOUD && !settings.aiShareInbox

    /**
     * Redacta una respuesta para el chat [items] segun [intent].
     * @throws com.jarvis.app.ai.AiException con un mensaje listo para mostrar.
     */
    suspend fun draft(
        context: Context,
        settings: Settings,
        app: String,
        conversation: String,
        items: List<InboxItem>,
        intent: DraftIntent,
        myText: String = "",
        now: LocalDateTime = LocalDateTime.now()
    ): String {
        val availability = if (settings.aiShareCalendar && PhoneCalendar.isOn(context, settings)) {
            BusyLogic.availability(
                PhoneCalendar.events(context, settings, now.toLocalDate(), 1), now, DateFormat.is24HourFormat(context)
            )
        } else null
        val prompt = ReplyDrafts.prompt(app, conversation, ReplyDrafts.chat(items), intent, myText, availability)
        val reply = Assistant.write(ReplyDrafts.system(settings.userName), prompt)
        return ReplyDrafts.clean(reply.text)
    }
}
