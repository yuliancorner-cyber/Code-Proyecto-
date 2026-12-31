package com.jarvis.app.data

import android.content.Context
import android.content.SharedPreferences
import com.jarvis.app.logic.City
import com.jarvis.app.logic.Days
import com.jarvis.app.logic.QuickReplies
import com.jarvis.app.logic.VoicePicker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Los ajustes de la app. Los valores por defecto son los de la primera vez. */
data class Settings(
    /** false hasta completar la pantalla de bienvenida. */
    val setupDone: Boolean = false,
    val userName: String = "Julian",

    // Ciudad para el clima: se elige a mano, sin GPS.
    val cityName: String = "",
    val cityRegion: String = "",
    val cityCountry: String = "",
    val cityLat: Double? = null,
    val cityLon: Double? = null,
    val fahrenheit: Boolean = false,

    // Alarma de la manana.
    val alarmEnabled: Boolean = true,
    val alarmHour: Int = 5,
    val alarmMinute: Int = 15,
    val alarmDays: Int = Days.ALL,
    val snoozeMinutes: Int = 10,
    /** Segundos de tono antes de que JARVIS empiece a hablar. */
    val toneSeconds: Int = 20,
    val voiceEnabled: Boolean = true,
    /** Velocidad de la voz (1.0 = normal). */
    val speechRate: Float = 1.0f,
    /** Tono de la voz: por debajo de 1.0 suena mas grave. */
    val voicePitch: Float = VoicePicker.PITCH_DEEP,
    /** Voz elegida a mano en Ajustes; "" = automatica (la mas grave y masculina). */
    val voiceName: String = "",

    // Check-ins: JARVIS pregunta por cada habito y paso de la rutina a SU hora
    // (las horas viven en cada habito y cada paso, no aqui).
    val checkInsEnabled: Boolean = true,

    /** Idioma en que le hablas a JARVIS (dictado y ordenes de voz). */
    val voiceLanguage: String = VOICE_SPANISH,

    /** "Hey Jarvis": escuchar la palabra de activacion (apagado por defecto). */
    val wakeWordEnabled: Boolean = false,
    /** Probabilidad minima para activarse (mas baja = mas sensible). */
    val wakeWordThreshold: Float = 0.5f,

    // IA gratuita (ver el paquete ai). Apagada hasta que la configures.
    /** OFF, LOCAL (dentro del celular) o CLOUD (servicio gratis con clave). */
    val aiEngine: String = "OFF",
    /** Servicio en la nube: GROQ, GEMINI, OPENROUTER o CUSTOM. */
    val aiProvider: String = "GROQ",
    /** Modelo en la nube ("" = el recomendado de la lista del servicio). */
    val aiModel: String = "",
    /** Direccion del servicio propio (solo CUSTOM). */
    val aiBaseUrl: String = "",
    /** Modelo dentro del celular: id de LocalModels o "file:nombre.litertlm". */
    val aiLocalModel: String = "",
    /** "Sobre mi": lo que JARVIS debe saber de ti (metas, trabajo, gustos). */
    val aboutMe: String = "",
    /** Que datos puede ver la IA. */
    val aiShareTasks: Boolean = true,
    val aiShareProjects: Boolean = true,
    val aiShareHabits: Boolean = true,
    val aiShareNotes: Boolean = true,
    /** Si el servicio de IA falla, probar otros modelos y tus otras claves. */
    val aiFallback: Boolean = true,

    // Conectores (v0.8): el calendario y la bandeja de notificaciones.
    /** Mostrar el calendario del celular en Today, el resumen y la IA. */
    val calendarEnabled: Boolean = false,
    /** Calendarios que NO se muestran (ids). Vacio = todos. */
    val calendarHidden: Set<Long> = emptySet(),
    /** Calendario donde se crean los eventos nuevos (-1 = el principal). */
    val calendarTarget: Long = -1,
    val aiShareCalendar: Boolean = true,
    /** Guardar las notificaciones de tus apps en Brain › Inbox. */
    val inboxEnabled: Boolean = false,
    /** Apps que activaste a mano (ademas de las de mensajes y correo). */
    val inboxOn: Set<String> = emptySet(),
    /** Apps de mensajes y correo que apagaste. */
    val inboxOff: Set<String> = emptySet(),
    /** Dias que se guardan los mensajes. */
    val inboxKeepDays: Int = 30,
    /** La IA puede leer los mensajes (apagado: son mensajes de otras personas). */
    val aiShareInbox: Boolean = false,

    // Respuestas (v0.9): frases que se ponen en la respuesta con un toque.
    val quickReplies: List<String> = QuickReplies.DEFAULTS,
    /** Mientras estas en un evento del calendario ({time} = cuando termina). */
    val busyReply: String = QuickReplies.DEFAULT_BUSY,
    /** Lista en "Catch up" para quien te escribio mientras estabas ocupado. */
    val afterBusyReply: String = QuickReplies.DEFAULT_AFTER,
    /** Al terminar un evento del calendario, avisar quien te escribio. */
    val catchUpEnabled: Boolean = true
) {
    companion object {
        const val VOICE_SPANISH = "es-CO"
        const val VOICE_ENGLISH = "en-US"
    }

    val city: City?
        get() = if (cityLat != null && cityLon != null && cityName.isNotBlank()) {
            City(cityName, cityRegion, cityCountry, cityLat, cityLon)
        } else null

    val alarmMinutes: Int get() = alarmHour * 60 + alarmMinute

    val aiScope: com.jarvis.app.logic.AiScope
        get() = com.jarvis.app.logic.AiScope(aiShareTasks, aiShareProjects, aiShareHabits, aiShareNotes)
}

/**
 * Claves de los servicios de IA, en un archivo aparte ("secrets") que NO entra
 * en las copias de seguridad (ver res/xml/backup_rules.xml) ni en el archivo
 * que exporta la app. Una clave por servicio.
 */
class SecretStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("secrets", Context.MODE_PRIVATE)

    private val version = MutableStateFlow(0)
    /** Cambia cada vez que se guarda o borra una clave (para refrescar Ajustes). */
    val changes: StateFlow<Int> = version

    fun apiKey(provider: String): String = prefs.getString("key_$provider", "").orEmpty()

    fun setApiKey(provider: String, key: String) {
        prefs.edit().putString("key_$provider", key.trim()).apply()
        version.value++
    }

    fun hasKey(provider: String): Boolean = apiKey(provider).isNotBlank()
}

/**
 * Guarda los ajustes en SharedPreferences (un archivo pequeno clave-valor) y
 * los expone como StateFlow para que las pantallas se actualicen solas.
 */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val state = MutableStateFlow(read())
    val flow: StateFlow<Settings> = state

    val value: Settings get() = state.value

    /** Cambia los ajustes: update { it.copy(userName = "Julian") } */
    @Synchronized
    fun update(change: (Settings) -> Settings) {
        val next = change(state.value)
        write(next)
        state.value = next
    }

    /** Reemplaza todo (al importar una copia de seguridad). */
    fun replace(settings: Settings) = update { settings }

    private fun read(): Settings {
        val d = Settings()
        return Settings(
            setupDone = prefs.getBoolean("setupDone", d.setupDone),
            userName = prefs.getString("userName", d.userName) ?: d.userName,
            cityName = prefs.getString("cityName", "") ?: "",
            cityRegion = prefs.getString("cityRegion", "") ?: "",
            cityCountry = prefs.getString("cityCountry", "") ?: "",
            // Las coordenadas se guardan como texto para no perder decimales.
            cityLat = prefs.getString("cityLat", null)?.toDoubleOrNull(),
            cityLon = prefs.getString("cityLon", null)?.toDoubleOrNull(),
            fahrenheit = prefs.getBoolean("fahrenheit", d.fahrenheit),
            alarmEnabled = prefs.getBoolean("alarmEnabled", d.alarmEnabled),
            alarmHour = prefs.getInt("alarmHour", d.alarmHour),
            alarmMinute = prefs.getInt("alarmMinute", d.alarmMinute),
            alarmDays = prefs.getInt("alarmDays", d.alarmDays),
            snoozeMinutes = prefs.getInt("snoozeMinutes", d.snoozeMinutes),
            toneSeconds = prefs.getInt("toneSeconds", d.toneSeconds),
            voiceEnabled = prefs.getBoolean("voiceEnabled", d.voiceEnabled),
            speechRate = prefs.getFloat("speechRate", d.speechRate),
            voicePitch = prefs.getFloat("voicePitch", d.voicePitch),
            voiceName = prefs.getString("voiceName", "") ?: "",
            checkInsEnabled = prefs.getBoolean("checkInsEnabled", d.checkInsEnabled),
            voiceLanguage = prefs.getString("voiceLanguage", d.voiceLanguage) ?: d.voiceLanguage,
            wakeWordEnabled = prefs.getBoolean("wakeWordEnabled", d.wakeWordEnabled),
            wakeWordThreshold = prefs.getFloat("wakeWordThreshold", d.wakeWordThreshold),
            aiEngine = prefs.getString("aiEngine", d.aiEngine) ?: d.aiEngine,
            aiProvider = prefs.getString("aiProvider", d.aiProvider) ?: d.aiProvider,
            aiModel = prefs.getString("aiModel", d.aiModel) ?: d.aiModel,
            aiBaseUrl = prefs.getString("aiBaseUrl", d.aiBaseUrl) ?: d.aiBaseUrl,
            aiLocalModel = prefs.getString("aiLocalModel", d.aiLocalModel) ?: d.aiLocalModel,
            aboutMe = prefs.getString("aboutMe", d.aboutMe) ?: d.aboutMe,
            aiShareTasks = prefs.getBoolean("aiShareTasks", d.aiShareTasks),
            aiShareProjects = prefs.getBoolean("aiShareProjects", d.aiShareProjects),
            aiShareHabits = prefs.getBoolean("aiShareHabits", d.aiShareHabits),
            aiShareNotes = prefs.getBoolean("aiShareNotes", d.aiShareNotes),
            aiFallback = prefs.getBoolean("aiFallback", d.aiFallback),
            calendarEnabled = prefs.getBoolean("calendarEnabled", d.calendarEnabled),
            calendarHidden = longs(prefs.getString("calendarHidden", "")),
            calendarTarget = prefs.getLong("calendarTarget", d.calendarTarget),
            aiShareCalendar = prefs.getBoolean("aiShareCalendar", d.aiShareCalendar),
            inboxEnabled = prefs.getBoolean("inboxEnabled", d.inboxEnabled),
            inboxOn = words(prefs.getString("inboxOn", "")),
            inboxOff = words(prefs.getString("inboxOff", "")),
            inboxKeepDays = prefs.getInt("inboxKeepDays", d.inboxKeepDays),
            aiShareInbox = prefs.getBoolean("aiShareInbox", d.aiShareInbox),
            quickReplies = QuickReplies.decode(prefs.getString("quickReplies", null)) ?: d.quickReplies,
            busyReply = prefs.getString("busyReply", d.busyReply) ?: d.busyReply,
            afterBusyReply = prefs.getString("afterBusyReply", d.afterBusyReply) ?: d.afterBusyReply,
            catchUpEnabled = prefs.getBoolean("catchUpEnabled", d.catchUpEnabled)
        )
    }

    private fun write(s: Settings) {
        prefs.edit()
            .putBoolean("setupDone", s.setupDone)
            .putString("userName", s.userName)
            .putString("cityName", s.cityName)
            .putString("cityRegion", s.cityRegion)
            .putString("cityCountry", s.cityCountry)
            .putString("cityLat", s.cityLat?.toString())
            .putString("cityLon", s.cityLon?.toString())
            .putBoolean("fahrenheit", s.fahrenheit)
            .putBoolean("alarmEnabled", s.alarmEnabled)
            .putInt("alarmHour", s.alarmHour)
            .putInt("alarmMinute", s.alarmMinute)
            .putInt("alarmDays", s.alarmDays)
            .putInt("snoozeMinutes", s.snoozeMinutes)
            .putInt("toneSeconds", s.toneSeconds)
            .putBoolean("voiceEnabled", s.voiceEnabled)
            .putFloat("speechRate", s.speechRate)
            .putFloat("voicePitch", s.voicePitch)
            .putString("voiceName", s.voiceName)
            .putBoolean("checkInsEnabled", s.checkInsEnabled)
            // Las rondas fijas de la v0.8 ya no existen.
            .remove("checkInTimes")
            .putString("voiceLanguage", s.voiceLanguage)
            .putBoolean("wakeWordEnabled", s.wakeWordEnabled)
            .putFloat("wakeWordThreshold", s.wakeWordThreshold)
            .putString("aiEngine", s.aiEngine)
            .putString("aiProvider", s.aiProvider)
            .putString("aiModel", s.aiModel)
            .putString("aiBaseUrl", s.aiBaseUrl)
            .putString("aiLocalModel", s.aiLocalModel)
            .putString("aboutMe", s.aboutMe)
            .putBoolean("aiShareTasks", s.aiShareTasks)
            .putBoolean("aiShareProjects", s.aiShareProjects)
            .putBoolean("aiShareHabits", s.aiShareHabits)
            .putBoolean("aiShareNotes", s.aiShareNotes)
            .putBoolean("aiFallback", s.aiFallback)
            .putBoolean("calendarEnabled", s.calendarEnabled)
            .putString("calendarHidden", s.calendarHidden.sorted().joinToString(","))
            .putLong("calendarTarget", s.calendarTarget)
            .putBoolean("aiShareCalendar", s.aiShareCalendar)
            .putBoolean("inboxEnabled", s.inboxEnabled)
            .putString("inboxOn", s.inboxOn.sorted().joinToString(","))
            .putString("inboxOff", s.inboxOff.sorted().joinToString(","))
            .putInt("inboxKeepDays", s.inboxKeepDays)
            .putBoolean("aiShareInbox", s.aiShareInbox)
            .putString("quickReplies", QuickReplies.encode(s.quickReplies))
            .putString("busyReply", s.busyReply)
            .putString("afterBusyReply", s.afterBusyReply)
            .putBoolean("catchUpEnabled", s.catchUpEnabled)
            .apply()
    }

    companion object {
        /** "12,40" -> {12, 40} */
        fun longs(text: String?): Set<Long> =
            text.orEmpty().split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

        /** "com.whatsapp,com.google.android.gm" -> el conjunto. */
        fun words(text: String?): Set<String> =
            text.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }
}
