package com.jarvis.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Habit
import com.jarvis.app.data.RoutineStep
import com.jarvis.app.data.Settings
import com.jarvis.app.logic.CheckInLogic
import com.jarvis.app.logic.Formats
import com.jarvis.app.reminders.CheckIns
import com.jarvis.app.reminders.Notifications
import com.jarvis.app.ui.components.FieldLabel
import com.jarvis.app.ui.components.JarvisCard
import com.jarvis.app.ui.components.SectionLabel
import com.jarvis.app.ui.components.TimeDialog
import com.jarvis.app.ui.components.ValueRow
import com.jarvis.app.ui.components.is24Hour
import com.jarvis.app.ui.components.launchAction
import com.jarvis.app.ui.components.rememberFlowState
import com.jarvis.app.ui.theme.TextSecondary
import com.jarvis.app.ui.theme.Warning
import kotlinx.coroutines.launch

/**
 * Las horas a las que JARVIS pregunta por un habito: una fila por hora (tocar
 * para cambiarla, ✕ para quitarla) y "Add another time" (el agua, varias).
 */
@Composable
fun AskTimesEditor(
    times: List<Int>,
    onChange: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
    suggested: Int = CheckInLogic.DEFAULT_MINUTES
) {
    val is24 = is24Hour()
    // La hora que se esta cambiando; -1 = una nueva.
    var editing by remember { mutableStateOf<Int?>(null) }
    Column(modifier) {
        for (minutes in times) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ValueRow(
                    label = "Ask at",
                    value = Formats.time(minutes, is24),
                    icon = Icons.Rounded.Schedule,
                    onClick = { editing = minutes },
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onChange(times - minutes) }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Remove ${Formats.time(minutes, is24)}", tint = TextSecondary)
                }
            }
        }
        if (times.isEmpty()) {
            Text(
                "No time yet, so JARVIS won't ask about it. Add one below.",
                style = MaterialTheme.typography.bodyMedium,
                color = Warning,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
            )
        }
        TextButton(onClick = { editing = -1 }, enabled = times.size < CheckInLogic.MAX_TIMES) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(if (times.isEmpty()) "Add a time" else "Add another time")
        }
    }
    editing?.let { old ->
        TimeDialog(
            initialMinutes = if (old >= 0) old else (times.lastOrNull()?.let { it + 3 * 60 }?.takeIf { it < 24 * 60 } ?: suggested),
            title = if (old >= 0) "Ask at" else "New time",
            onConfirm = { minutes ->
                onChange(CheckInLogic.normalize(times.filter { it != old } + minutes))
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
}

/** Dialogo con las horas de un habito (desde Ajustes): cada cambio se guarda al momento. */
@Composable
private fun HabitTimesDialog(habit: Habit, onDismiss: () -> Unit) {
    var times by remember { mutableStateOf(CheckInLogic.times(habit)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(CheckInLogic.title(habit)) },
        text = {
            AskTimesEditor(
                times = times,
                onChange = { new ->
                    times = new
                    launchAction { AppGraph.repo.setHabitAskTimes(habit.id, new) }
                },
                suggested = habit.timeMinutes ?: CheckInLogic.DEFAULT_MINUTES
            )
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}

/**
 * Ajustes › Check-ins: el interruptor general y TODAS las horas de un
 * vistazo (rutina y habitos). Tocar una fila cambia su hora.
 */
@Composable
fun CheckInSettingsCard(settings: Settings, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val is24 = is24Hour()
    val habits by rememberFlowState(emptyList<Habit>()) { AppGraph.repo.habits.observeAll() }
    val steps by rememberFlowState(emptyList<RoutineStep>()) { AppGraph.repo.routine.observeSteps() }
    var habitDialog by remember { mutableStateOf<Habit?>(null) }
    var stepDialog by remember { mutableStateOf<RoutineStep?>(null) }

    Column(modifier) {
        SectionLabel("Check-ins")
        JarvisCard(padding = 12.dp, modifier = Modifier.padding(top = 8.dp)) {
            SwitchRow("Ask me about my habits and routine", settings.checkInsEnabled) { on ->
                updateCheckIns(context) { it.copy(checkInsEnabled = on) }
            }
            Text(
                "Each habit and each routine step has its own time. At that time a notification asks " +
                    "only about it: Yes, Not today or Later (asks again in 1 hour). No need to open the app.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            if (settings.checkInsEnabled) {
                if (steps.isNotEmpty()) {
                    FieldLabel("Morning routine")
                    for (step in steps) {
                        ValueRow(
                            label = step.title,
                            value = CheckInLogic.label(CheckInLogic.times(step), is24),
                            valueColor = if (step.askMinutes == null) TextSecondary else com.jarvis.app.ui.theme.Cyan,
                            onClick = { stepDialog = step }
                        )
                    }
                }
                val active = habits.filter { !it.archived }
                if (active.isNotEmpty()) {
                    FieldLabel("Habits")
                    for (habit in active) {
                        val times = CheckInLogic.times(habit)
                        ValueRow(
                            label = CheckInLogic.title(habit),
                            value = CheckInLogic.label(times, is24),
                            valueColor = if (times.isEmpty()) TextSecondary else com.jarvis.app.ui.theme.Cyan,
                            onClick = { habitDialog = habit }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val asked = CheckIns.askNow(context)
                            if (asked == 0) {
                                val message = if (!Notifications.enabled(context)) {
                                    "Turn on notifications for JARVIS first."
                                } else {
                                    val next = CheckIns.next(context)
                                    if (next != null) {
                                        "Nothing to ask right now. Next: ${next.first} at ${Formats.time(next.second, is24)}."
                                    } else {
                                        "Nothing to ask: everything is done or has no time for today."
                                    }
                                }
                                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) { Text("Check in now") }
                Text(
                    "Asks now about everything whose time has passed and isn't checked yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                )
            }
        }
    }

    habitDialog?.let { habit -> HabitTimesDialog(habit) { habitDialog = null } }
    stepDialog?.let { step -> StepTimeDialog(step) { stepDialog = null } }
}

/** Elegir (o quitar) la hora de un paso de la rutina; se guarda al momento. */
@Composable
fun StepTimeDialog(step: RoutineStep, onDismiss: () -> Unit) {
    TimeDialog(
        initialMinutes = step.askMinutes ?: suggestedStepTime(),
        title = step.title.trim().ifEmpty { "Ask at" },
        onConfirm = { minutes ->
            launchAction { AppGraph.repo.setRoutineAskTime(step.id, minutes) }
            onDismiss()
        },
        onDismiss = onDismiss,
        onClear = {
            launchAction { AppGraph.repo.setRoutineAskTime(step.id, null) }
            onDismiss()
        }
    )
}

/** Para un paso sin hora se propone 10 minutos despues de la alarma. */
private fun suggestedStepTime(): Int = (AppGraph.settings.value.alarmMinutes + 10) % (24 * 60)
