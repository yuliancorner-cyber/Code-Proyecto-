package com.jarvis.app.ui

import android.Manifest
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.app.calendar.PhoneCalendar
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Settings
import com.jarvis.app.logic.CalEvent
import com.jarvis.app.logic.CalInfo
import com.jarvis.app.logic.CalendarLogic
import com.jarvis.app.ui.components.ChoiceRow
import com.jarvis.app.ui.components.JarvisCard
import com.jarvis.app.ui.components.is24Hour
import com.jarvis.app.ui.theme.Cyan
import com.jarvis.app.ui.theme.TextMuted
import com.jarvis.app.ui.theme.TextPrimary
import com.jarvis.app.ui.theme.TextSecondary
import com.jarvis.app.ui.theme.Warning
import java.time.LocalDate
import java.time.LocalDateTime

private val CALENDAR_PERMISSIONS = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)

/** Sube cada vez que vuelves a la pantalla (por si cambiaste un permiso o un evento). */
@Composable
internal fun rememberResumeCount(): Int {
    var count by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        count++
        onPauseOrDispose { }
    }
    return count
}

/**
 * Los eventos del calendario desde [from] durante [days] dias. null mientras
 * se leen; vacio si el calendario esta apagado o sin permiso.
 */
@Composable
internal fun rememberCalendarEvents(settings: Settings, from: LocalDate, days: Int = 1): State<List<CalEvent>?> {
    val context = LocalContext.current
    val resumed = rememberResumeCount()
    val changes by PhoneCalendar.changes.collectAsStateWithLifecycle()
    return produceState<List<CalEvent>?>(
        initialValue = null,
        settings.calendarEnabled, settings.calendarHidden, from, days, resumed, changes
    ) {
        value = if (settings.calendarEnabled) PhoneCalendar.events(context, settings, from, days) else emptyList()
    }
}

/** Pide los permisos de calendario y, si se dan, lo activa. */
@Composable
private fun rememberCalendarEnabler(context: Context, onDone: () -> Unit = {}): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.READ_CALENDAR] == true) {
            AppGraph.settings.update { it.copy(calendarEnabled = true) }
        } else {
            Toast.makeText(context, "JARVIS needs calendar access to show your events.", Toast.LENGTH_LONG).show()
        }
        onDone()
    }
    return {
        if (PhoneCalendar.canRead(context) && PhoneCalendar.canWrite(context)) {
            AppGraph.settings.update { it.copy(calendarEnabled = true) }
            onDone()
        } else {
            launcher.launch(CALENDAR_PERMISSIONS)
        }
    }
}

/** La tarjeta "Calendar" de Today: los eventos de hoy, en orden. */
@Composable
internal fun TodayCalendarCard(settings: Settings, today: LocalDate) {
    val context = LocalContext.current
    val is24 = is24Hour()
    val events by rememberCalendarEvents(settings, today, 1)
    val enable = rememberCalendarEnabler(context)
    val resumed = rememberResumeCount()
    val canRead = remember(resumed) { PhoneCalendar.canRead(context) }

    JarvisCard(padding = 12.dp) {
        if (!canRead) {
            Text(
                "Allow calendar access so JARVIS can show today's events.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(4.dp)
            )
            Button(onClick = enable, modifier = Modifier.fillMaxWidth()) { Text("Allow calendar access") }
            return@JarvisCard
        }
        val list = events?.let { CalendarLogic.forDay(it, today) }
        when {
            list == null -> Text("Loading…", color = TextMuted, modifier = Modifier.padding(4.dp))
            list.isEmpty() -> Text(
                "No events today.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(4.dp)
            )
            else -> {
                val now = LocalDateTime.now()
                for (event in list) {
                    EventRow(event, today, is24, past = CalendarLogic.isPast(event, now)) {
                        try {
                            context.startActivity(PhoneCalendar.openIntent(event))
                        } catch (e: Exception) {
                            Toast.makeText(context, "No calendar app to open it", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventRow(event: CalEvent, day: LocalDate, is24: Boolean, past: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(36.dp)
                .background(calendarColor(event.color).copy(alpha = if (past) 0.4f else 1f), RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                CalendarLogic.title(event),
                style = MaterialTheme.typography.bodyLarge,
                color = if (past) TextMuted else TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val where = event.location.trim()
            Text(
                CalendarLogic.timeLabel(event, day, is24) + if (where.isNotEmpty()) " · $where" else "",
                style = MaterialTheme.typography.bodySmall,
                color = if (past) TextMuted else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** El color del calendario (Google lo da sin transparencia: se le pone). */
internal fun calendarColor(argb: Int): Color = if (argb == 0) Cyan else Color(argb or (0xFF shl 24))

/**
 * Ajustes › Connectors › Calendar: encenderlo, que calendarios se ven, donde
 * se crean los eventos y si la IA puede verlos.
 */
@Composable
internal fun CalendarSettingsCard(settings: Settings, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val resumed = rememberResumeCount()
    var refresh by remember { mutableIntStateOf(0) }
    val enable = rememberCalendarEnabler(context) { refresh++ }
    val canRead = remember(resumed, refresh) { PhoneCalendar.canRead(context) }
    val canWrite = remember(resumed, refresh) { PhoneCalendar.canWrite(context) }
    val calendars by produceState(initialValue = emptyList<CalInfo>(), settings.calendarEnabled, canRead, resumed) {
        value = if (settings.calendarEnabled && canRead) PhoneCalendar.calendars(context) else emptyList()
    }

    JarvisCard(modifier = modifier, padding = 12.dp) {
        SwitchRow("Show my calendar", settings.calendarEnabled) { on ->
            if (on) enable() else AppGraph.settings.update { it.copy(calendarEnabled = false) }
        }
        Text(
            "Today's events in Today, the morning briefing and the AI, and “add it to my calendar” by voice. " +
                "JARVIS uses the calendars your phone already syncs (Google Calendar included): no sign-in, nothing leaves the phone.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        if (!settings.calendarEnabled) return@JarvisCard

        WakeCheck("Read your events", canRead)
        WakeCheck("Add events", canWrite)
        if (!canRead || !canWrite) {
            OutlinedButton(onClick = enable, modifier = Modifier.fillMaxWidth()) { Text("Allow calendar access") }
        }

        if (calendars.isNotEmpty()) {
            Text(
                "Calendars to show",
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp)
            )
            for (cal in calendars) {
                val shown = cal.id !in settings.calendarHidden
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { toggleCalendar(cal.id, !shown) }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .background(calendarColor(cal.color), CircleShape)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(cal.name, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                        if (cal.account.isNotBlank() && cal.account != cal.name) {
                            Text(cal.account, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }
                    Switch(checked = shown, onCheckedChange = { toggleCalendar(cal.id, it) })
                }
            }
            val writable = calendars.filter { it.writable }
            val target = CalendarLogic.target(calendars, settings.calendarTarget, settings.calendarHidden)
            if (writable.isNotEmpty()) {
                ChoiceRow(
                    label = "New events go to",
                    value = target?.name ?: "None",
                    options = writable.map { it.id to it.name },
                    onSelect = { id -> AppGraph.settings.update { it.copy(calendarTarget = id) } },
                    icon = Icons.Rounded.Event
                )
            }
        } else if (canRead) {
            Text(
                "No calendars on this phone yet. Add your Google account in the phone's Settings › Accounts.",
                style = MaterialTheme.typography.bodySmall,
                color = Warning,
                modifier = Modifier.padding(4.dp)
            )
        }
        SwitchRow("Let the AI see my calendar", settings.aiShareCalendar) { on ->
            AppGraph.settings.update { it.copy(aiShareCalendar = on) }
        }
    }
}

private fun toggleCalendar(id: Long, show: Boolean) {
    AppGraph.settings.update {
        it.copy(calendarHidden = if (show) it.calendarHidden - id else it.calendarHidden + id)
    }
}
