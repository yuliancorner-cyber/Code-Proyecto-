package com.jarvis.app.capture

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.app.alarm.Speaker
import com.jarvis.app.alarm.VoiceStyle
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Task
import com.jarvis.app.logic.DateParser
import com.jarvis.app.logic.Formats
import com.jarvis.app.logic.VoiceCommands
import com.jarvis.app.ui.theme.Black
import com.jarvis.app.ui.theme.Cyan
import com.jarvis.app.ui.theme.CyanContainer
import com.jarvis.app.ui.theme.JarvisTheme
import com.jarvis.app.ui.theme.OnCyan
import com.jarvis.app.ui.theme.SurfaceCard
import com.jarvis.app.ui.theme.TextMuted
import com.jarvis.app.ui.theme.TextPrimary
import com.jarvis.app.ui.theme.TextSecondary
import com.jarvis.app.ui.theme.Warning
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Ventana de captura rapida: se abre ENCIMA de lo que estes haciendo (desde
 * el widget, la cortina, los atajos del icono o "Compartir"), sin abrir la
 * app completa.
 *
 * Modos:
 *  - Tarea / Nota: escribes (o dictas con el microfono) y guardas.
 *  - Voz: le hablas a JARVIS ("agrega a tareas...", "anota...", "¿que tengo hoy?").
 *  - Compartir: llega con el texto o el link que compartiste desde otra app.
 */
class CaptureActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val transparent = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(transparent),
            navigationBarStyle = SystemBarStyle.dark(transparent)
        )

        // La ventana puede usar el microfono: "Hey Jarvis" lo suelta mientras tanto.
        com.jarvis.app.voice.WakeWordService.pause(this)

        val shared = sharedText(intent)
        val mode = when {
            shared != null -> MODE_NOTE
            else -> intent.getStringExtra(EXTRA_MODE) ?: MODE_TASK
        }

        setContent {
            JarvisTheme {
                CaptureScreen(
                    initialMode = mode,
                    initialText = shared.orEmpty(),
                    onClose = { finish() }
                )
            }
        }
    }

    override fun onDestroy() {
        com.jarvis.app.voice.WakeWordService.resume(this)
        super.onDestroy()
    }

    private fun sharedText(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND) return null
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        return listOf(subject, text).filter { it.isNotEmpty() }.distinct().joinToString("\n").ifEmpty { null }
    }

    companion object {
        const val ACTION_CAPTURE = "com.jarvis.app.action.CAPTURE"
        const val EXTRA_MODE = "mode"
        const val MODE_TASK = "task"
        const val MODE_NOTE = "note"
        const val MODE_VOICE = "voice"

        fun intent(context: Context, mode: String): Intent =
            Intent(context, CaptureActivity::class.java)
                .setAction(ACTION_CAPTURE)
                .putExtra(EXTRA_MODE, mode)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }
}

private enum class VoicePhase { IDLE, LISTENING, WORKING, DONE, ERROR }

@Composable
private fun CaptureScreen(initialMode: String, initialText: String, onClose: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    val noRipple = remember { MutableInteractionSource() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(interactionSource = noRipple, indication = null, onClick = onClose)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(SurfaceCard, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                // Tocar dentro de la tarjeta no la cierra.
                .clickable(interactionSource = noRipple, indication = null, onClick = {})
                .navigationBarsPadding()
                .imePadding()
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("JARVIS", style = MaterialTheme.typography.labelMedium, color = Cyan, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary) }
            }
            if (mode == CaptureActivity.MODE_VOICE) {
                VoicePanel(onClose = onClose, onType = { mode = CaptureActivity.MODE_TASK })
            } else {
                TypePanel(
                    initialKind = mode,
                    initialText = initialText,
                    onSaved = onClose
                )
            }
        }
    }
}

/** Pide permiso de microfono si hace falta y luego ejecuta [then]. */
@Composable
private fun rememberMicPermission(onDenied: () -> Unit, then: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) then() else onDenied()
    }
    return {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            then()
        } else {
            launcher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

/** Escribir (o dictar) una tarea o una nota. */
@Composable
private fun TypePanel(initialKind: String, initialText: String, onSaved: () -> Unit) {
    val context = LocalContext.current
    val settings by AppGraph.settings.flow.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    var text by rememberSaveable { mutableStateOf(initialText) }
    // 0 = hoy, 1 = manana, null = sin fecha (si el texto no dice otra cosa).
    var dayOffset by rememberSaveable { mutableStateOf<Int?>(0) }
    var listening by remember { mutableStateOf(false) }
    var micError by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val today = LocalDate.now()

    val dictation = remember {
        Dictation(
            context,
            onListening = { listening = it },
            onPartial = { },
            onResult = { heard -> text = if (text.isBlank()) heard else text.trimEnd() + " " + heard },
            onError = { micError = it }
        )
    }
    DisposableEffect(Unit) { onDispose { dictation.destroy() } }
    val startMic = rememberMicPermission(onDenied = { micError = "Microphone permission was denied." }) {
        micError = null
        dictation.start(settings.voiceLanguage)
    }

    // Fecha y hora dichas dentro del texto ("manana a las 3").
    val parsed = remember(text) { DateParser.parse(text, LocalDateTime.now()) }
    val detected = parsed.date != null || parsed.minutes != null

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = kind == CaptureActivity.MODE_TASK, onClick = { kind = CaptureActivity.MODE_TASK }, label = { Text("Task") })
        FilterChip(selected = kind == CaptureActivity.MODE_NOTE, onClick = { kind = CaptureActivity.MODE_NOTE }, label = { Text("Note") })
    }
    Spacer(Modifier.height(10.dp))
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus),
        placeholder = {
            Text(if (kind == CaptureActivity.MODE_TASK) "What do you need to do? e.g. Call the bank tomorrow at 3" else "What's on your mind?")
        },
        trailingIcon = {
            IconButton(onClick = { if (listening) dictation.stop() else startMic() }) {
                Icon(
                    Icons.Rounded.Mic,
                    contentDescription = if (listening) "Stop dictation" else "Dictate",
                    tint = if (listening) Cyan else TextSecondary
                )
            }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        minLines = 2,
        maxLines = 6
    )
    if (listening) Text("Listening…", style = MaterialTheme.typography.bodySmall, color = Cyan)
    micError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Warning) }

    if (kind == CaptureActivity.MODE_TASK) {
        Spacer(Modifier.height(8.dp))
        if (detected) {
            val whenText = listOfNotNull(
                parsed.date?.let { Formats.relativeDate(it, today) },
                parsed.minutes?.let { Formats.time(it) }
            ).joinToString(" · ")
            Text("📅 $whenText", style = MaterialTheme.typography.bodyMedium, color = Cyan)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = dayOffset == 0, onClick = { dayOffset = 0 }, label = { Text("Today") })
                FilterChip(selected = dayOffset == 1, onClick = { dayOffset = 1 }, label = { Text("Tomorrow") })
                FilterChip(selected = dayOffset == null, onClick = { dayOffset = null }, label = { Text("No date") })
            }
        }
    }

    Spacer(Modifier.height(14.dp))
    Button(
        onClick = {
            val content = text.trim()
            if (kind == CaptureActivity.MODE_TASK) {
                val title = if (detected) VoiceCommands.cleanTitle(parsed.text) else VoiceCommands.cleanTitle(content)
                val task = Task(
                    title = title.ifBlank { content },
                    dueDate = if (detected) parsed.date?.toEpochDay() else dayOffset?.let { today.plusDays(it.toLong()).toEpochDay() },
                    dueMinutes = if (detected) parsed.minutes else null,
                    reminderBefore = if (detected && parsed.minutes != null) 0 else null
                )
                com.jarvis.app.ui.components.launchAction { AppGraph.repo.saveTask(task, emptyList()) }
                Toast.makeText(context, "Task added", Toast.LENGTH_SHORT).show()
            } else {
                com.jarvis.app.ui.components.launchAction { AppGraph.repo.quickNote(content) }
                Toast.makeText(context, "Saved to your Inbox", Toast.LENGTH_SHORT).show()
            }
            onSaved()
        },
        enabled = text.isNotBlank(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            if (kind == CaptureActivity.MODE_TASK) "Add task" else "Save note",
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(vertical = 4.dp)
        )
    }

    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (e: IllegalStateException) {
            // El campo aun no estaba listo.
        }
    }
}

/** Hablarle a JARVIS: escucha, entiende la orden, la ejecuta y responde. */
@Composable
private fun VoicePanel(onClose: () -> Unit, onType: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by AppGraph.settings.flow.collectAsStateWithLifecycle()
    var phase by remember { mutableStateOf(VoicePhase.IDLE) }
    var heard by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<VoiceResult?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var undone by remember { mutableStateOf(false) }
    var touched by remember { mutableStateOf(false) }
    val speaker = remember { Speaker(context, asAlarm = false) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    val dictation = remember {
        Dictation(
            context,
            onListening = { if (it) phase = VoicePhase.LISTENING },
            onPartial = { heard = it },
            onResult = { text ->
                heard = text
                phase = VoicePhase.WORKING
                scope.launch {
                    val r = VoiceActions.run(text)
                    result = r
                    phase = VoicePhase.DONE
                    speaker.speak(r.spoken, VoiceStyle.from(AppGraph.settings.value, r.spanish))
                    // Manos libres: se cierra solo al terminar de hablar (las
                    // respuestas de la IA se quedan un poco mas para leerlas).
                    delay(if (r.aiSource != null) 8_000 else 2_500)
                    if (!touched) onClose()
                }
            },
            onError = {
                error = it
                phase = VoicePhase.ERROR
            }
        )
    }
    DisposableEffect(Unit) { onDispose { dictation.destroy() } }
    val listen = rememberMicPermission(onDenied = {
        error = "JARVIS needs microphone permission to hear you."
        phase = VoicePhase.ERROR
    }) {
        error = null
        result = null
        heard = ""
        undone = false
        phase = VoicePhase.LISTENING
        dictation.start(settings.voiceLanguage)
    }
    LaunchedEffect(Unit) { listen() }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val pulse = rememberInfiniteTransition(label = "pulse")
        val scale by pulse.animateFloat(
            initialValue = 1f,
            targetValue = if (phase == VoicePhase.LISTENING) 1.15f else 1f,
            animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
            label = "scale"
        )
        Box(
            modifier = Modifier
                .padding(vertical = 8.dp)
                .size(84.dp)
                .scale(scale)
                .background(if (phase == VoicePhase.LISTENING) Cyan else CyanContainer, CircleShape)
                .clickable {
                    touched = true
                    if (phase == VoicePhase.LISTENING) dictation.stop() else listen()
                }
                .semantics { contentDescription = if (phase == VoicePhase.LISTENING) "Stop listening" else "Talk to JARVIS" },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Mic,
                contentDescription = null,
                tint = if (phase == VoicePhase.LISTENING) OnCyan else Cyan,
                modifier = Modifier.size(40.dp)
            )
        }
        Text(
            when (phase) {
                VoicePhase.IDLE, VoicePhase.LISTENING -> "Listening…"
                VoicePhase.WORKING -> if (com.jarvis.app.ai.Assistant.isOn(settings)) "Thinking…" else "On it…"
                VoicePhase.DONE -> ""
                VoicePhase.ERROR -> ""
            },
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
        if (heard.isNotBlank()) {
            Text(
                "“$heard”",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        result?.let { r ->
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Black, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (undone) {
                    Text("Undone.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                } else {
                    for (line in r.spoken) Text(line, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                    r.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Cyan) }
                    r.aiSource?.let { Text("AI · $it", style = MaterialTheme.typography.labelSmall, color = TextSecondary) }
                }
            }
        }
        error?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = Warning, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val r = result
            if (r?.undo != null && !undone) {
                OutlinedButton(onClick = {
                    touched = true
                    speaker.stop()
                    scope.launch {
                        r.undo.invoke()
                        undone = true
                    }
                }) { Text("Undo") }
            }
            if (phase == VoicePhase.DONE || phase == VoicePhase.ERROR) {
                OutlinedButton(onClick = {
                    touched = true
                    speaker.stop()
                    listen()
                }) { Text("Talk again") }
            }
            TextButton(onClick = {
                touched = true
                dictation.destroy()
                onType()
            }) { Text("Type instead") }
        }
        if (phase == VoicePhase.LISTENING && heard.isBlank()) {
            Text(
                "Try: “agrega a tareas llamar al banco mañana a las 3”, “anota que…”, “marca lectura”, “¿qué tengo hoy?”",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
