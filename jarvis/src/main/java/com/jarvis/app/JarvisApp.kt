package com.jarvis.app

import android.app.Application
import com.jarvis.app.ai.Assistant
import com.jarvis.app.alarm.AlarmScheduler
import com.jarvis.app.capture.VoiceActions
import com.jarvis.app.capture.CaptureWidget
import com.jarvis.app.capture.Shortcuts
import com.jarvis.app.data.AppGraph
import com.jarvis.app.reminders.Notifications
import com.jarvis.app.reminders.ReminderScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * La clase "Application" se crea antes que cualquier pantalla, servicio o
 * receptor. Aqui se prepara lo que todos comparten.
 */
class JarvisApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.init(this)
        Notifications.ensureChannels(this)
        Shortcuts.install(this)
        CaptureWidget.Refresher.startIfPlaced(this)
        // Brain › Inbox: si Xiaomi desconecto el lector de notificaciones, se reconecta.
        com.jarvis.app.inbox.InboxListener.rebind(this)
        // Lo que dices y no es una orden ("¿que deberia hacer primero?",
        // "necesito que me agendes…") lo resuelve la IA, si la activaste.
        VoiceActions.askAi = { question, history ->
            if (Assistant.isOn(AppGraph.settings.value)) Assistant.ask(question, history, spoken = true) else null
        }

        // Por si el sistema borro lo programado (p. ej. tras forzar el cierre).
        startup = AppGraph.scope.launch {
            AlarmScheduler.schedule(this@JarvisApp)
            ReminderScheduler.sync(this@JarvisApp)
        }
    }

    companion object {
        /** El trabajo del arranque. Las pruebas esperan a que termine antes de empezar. */
        @Volatile
        var startup: Job? = null
            private set
    }
}
