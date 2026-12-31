package com.jarvis.app.calendar

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import androidx.core.content.ContextCompat
import com.jarvis.app.data.Settings
import com.jarvis.app.logic.CalEvent
import com.jarvis.app.logic.CalInfo
import com.jarvis.app.logic.CalendarLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * Conector de calendario: lee y escribe en los calendarios que el celular ya
 * sincroniza (Google Calendar incluido), con el permiso de calendario de
 * Android. Sin iniciar sesion, sin claves y sin internet: todo pasa dentro
 * del celular, y Google Calendar sube los cambios a tu cuenta como siempre.
 */
object PhoneCalendar {

    private const val TAG = "JarvisCalendar"

    private val version = MutableStateFlow(0)
    /** Cambia cuando JARVIS agrega o borra un evento (para refrescar Today). */
    val changes: StateFlow<Int> = version

    fun canRead(context: Context): Boolean = granted(context, Manifest.permission.READ_CALENDAR)
    fun canWrite(context: Context): Boolean = granted(context, Manifest.permission.WRITE_CALENDAR)

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /** Activado en Ajustes y con permiso para leer. */
    fun isOn(context: Context, settings: Settings): Boolean = settings.calendarEnabled && canRead(context)

    /** Los calendarios del celular. Lista vacia si no hay permiso. */
    suspend fun calendars(context: Context): List<CalInfo> = withContext(Dispatchers.IO) {
        if (!canRead(context)) return@withContext emptyList()
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.ACCOUNT_TYPE,
            CalendarContract.Calendars.CALENDAR_COLOR,
            CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL,
            CalendarContract.Calendars.IS_PRIMARY,
            CalendarContract.Calendars.VISIBLE
        )
        val out = mutableListOf<CalInfo>()
        try {
            context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, projection, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    if (!c.isNull(7) && c.getInt(7) == 0) continue // oculto en el propio Google Calendar
                    val access = if (c.isNull(5)) 0 else c.getInt(5)
                    out += CalInfo(
                        id = c.getLong(0),
                        name = c.getString(1).orEmpty().ifBlank { c.getString(2).orEmpty() },
                        account = c.getString(2).orEmpty(),
                        color = if (c.isNull(4)) 0 else c.getInt(4),
                        writable = access >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR,
                        primary = !c.isNull(6) && c.getInt(6) == 1,
                        google = c.getString(3) == "com.google"
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the calendars", e)
        }
        out.sortedWith(compareByDescending<CalInfo> { it.primary }.thenBy { it.name.lowercase() })
    }

    /**
     * Los eventos desde [from] durante [days] dias (repeticiones incluidas),
     * sin los calendarios ocultos en Ajustes, los cancelados ni los rechazados.
     */
    suspend fun events(
        context: Context,
        settings: Settings,
        from: LocalDate,
        days: Int,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<CalEvent> = withContext(Dispatchers.IO) {
        if (!canRead(context)) return@withContext emptyList()
        // Un dia de margen a cada lado: los de "todo el dia" se guardan en UTC.
        val begin = from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = from.plusDays(days.toLong() + 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, begin)
            ContentUris.appendId(it, end)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances._ID,
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.DISPLAY_COLOR,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS,
            CalendarContract.Instances.STATUS,
            CalendarContract.Instances.VISIBLE,
            CalendarContract.Instances.AVAILABILITY
        )
        val out = mutableListOf<CalEvent>()
        try {
            context.contentResolver.query(uri, projection, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                while (c.moveToNext()) {
                    if (c.getLong(7) in settings.calendarHidden) continue
                    if (!c.isNull(12) && c.getInt(12) == 0) continue
                    if (!c.isNull(11) && c.getInt(11) == CalendarContract.Events.STATUS_CANCELED) continue
                    if (!c.isNull(10) && c.getInt(10) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue
                    val allDay = !c.isNull(6) && c.getInt(6) == 1
                    out += CalEvent(
                        id = c.getLong(0),
                        eventId = c.getLong(1),
                        title = c.getString(4).orEmpty(),
                        start = CalendarLogic.toLocal(c.getLong(2), allDay, zone),
                        end = CalendarLogic.toLocal(c.getLong(3), allDay, zone),
                        allDay = allDay,
                        location = c.getString(5).orEmpty(),
                        calendar = c.getString(8).orEmpty(),
                        color = if (c.isNull(9)) 0 else c.getInt(9),
                        busy = c.isNull(13) || c.getInt(13) != CalendarContract.Events.AVAILABILITY_FREE
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the events", e)
        }
        val last = from.plusDays(days.toLong())
        out.filter { e -> e.end.toLocalDate() >= from && e.start.toLocalDate() < last }
            .distinctBy { it.id }
    }

    /** Lo que paso al intentar guardar un evento. */
    sealed interface AddResult {
        data class Added(val eventId: Long, val calendar: String) : AddResult
        data object NoPermission : AddResult
        data object NoCalendar : AddResult
        data object Failed : AddResult
    }

    /**
     * Crea un evento en el calendario elegido en Ajustes (o el principal).
     * [minutes] null = de todo el dia. Los eventos con hora llevan un aviso
     * 10 minutos antes (lo da la app de calendario).
     */
    suspend fun add(
        context: Context,
        settings: Settings,
        title: String,
        date: LocalDate,
        minutes: Int?,
        durationMinutes: Int?,
        location: String = "",
        zone: ZoneId = ZoneId.systemDefault()
    ): AddResult = withContext(Dispatchers.IO) {
        if (!canRead(context) || !canWrite(context)) return@withContext AddResult.NoPermission
        val target = CalendarLogic.target(calendars(context), settings.calendarTarget, settings.calendarHidden)
            ?: return@withContext AddResult.NoCalendar
        val window = CalendarLogic.newEvent(date, minutes, durationMinutes, zone)
        val values = ContentValues().apply {
            put(CalendarContract.Events.CALENDAR_ID, target.id)
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, window.startMillis)
            put(CalendarContract.Events.DTEND, window.endMillis)
            put(CalendarContract.Events.ALL_DAY, if (window.allDay) 1 else 0)
            put(CalendarContract.Events.EVENT_TIMEZONE, window.timeZone)
            if (location.isNotBlank()) put(CalendarContract.Events.EVENT_LOCATION, location.trim())
            put(CalendarContract.Events.HAS_ALARM, if (window.allDay) 0 else 1)
        }
        try {
            val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                ?: return@withContext AddResult.Failed
            val id = ContentUris.parseId(uri)
            if (!window.allDay) {
                try {
                    context.contentResolver.insert(
                        CalendarContract.Reminders.CONTENT_URI,
                        ContentValues().apply {
                            put(CalendarContract.Reminders.EVENT_ID, id)
                            put(CalendarContract.Reminders.MINUTES, 10)
                            put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                        }
                    )
                } catch (e: Exception) {
                    Log.w(TAG, "Event saved without a reminder", e)
                }
            }
            version.value++
            AddResult.Added(id, target.name)
        } catch (e: Exception) {
            Log.w(TAG, "Could not add the event", e)
            AddResult.Failed
        }
    }

    /** Borra un evento que creo JARVIS (para "Undo"). */
    suspend fun delete(context: Context, eventId: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val rows = context.contentResolver.delete(
                ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId), null, null
            )
            version.value++
            rows > 0
        } catch (e: Exception) {
            Log.w(TAG, "Could not delete the event", e)
            false
        }
    }

    /** Abre el evento en la app de calendario. */
    fun openIntent(event: CalEvent, zone: ZoneId = ZoneId.systemDefault()): Intent =
        Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId))
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.start.atZone(zone).toInstant().toEpochMilli())
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.end.atZone(zone).toInstant().toEpochMilli())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
