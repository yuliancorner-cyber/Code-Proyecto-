package com.jarvis.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.app.ai.AiEngine
import com.jarvis.app.ai.AiText
import com.jarvis.app.ai.AskSession
import com.jarvis.app.ai.AskTurn
import com.jarvis.app.ai.Assistant
import com.jarvis.app.ai.ClaudeShare
import com.jarvis.app.alarm.Speaker
import com.jarvis.app.alarm.VoiceStyle
import com.jarvis.app.data.AppData
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Note
import com.jarvis.app.data.Settings
import com.jarvis.app.logic.Language
import com.jarvis.app.ui.components.JarvisCard
import com.jarvis.app.ui.components.launchAction
import com.jarvis.app.ui.theme.Black
import com.jarvis.app.ui.theme.Cyan
import com.jarvis.app.ui.theme.CyanContainer
import com.jarvis.app.ui.theme.OnCyan
import com.jarvis.app.ui.theme.SurfaceCard
import com.jarvis.app.ui.theme.TextPrimary
import com.jarvis.app.ui.theme.TextSecondary
import com.jarvis.app.ui.theme.Warning
import kotlinx.coroutines.launch

/** Preguntas de ejemplo para empezar. */
private val SUGGESTIONS = listOf(
    "Plan my day",
    "What should I focus on first?",
    "How are my habits this week?",
    "What's overdue?",
    "How are my projects going?",
    "Connect the ideas in my notes"
)

/**
 * "Ask JARVIS": charla con la IA sobre tus tareas, habitos, proyectos y notas.
 * Tambien envia tus datos a Claude (gratis, con tu cuenta) desde el boton
 * de compartir.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AskScreen(
    data: AppData,
    settings: Settings,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val turns by AskSession.turns.collectAsStateWithLifecycle()
    val keyVersion by AppGraph.secrets.changes.collectAsStateWithLifecycle()
    val missing = remember(settings, keyVersion) { Assistant.missingSetup(context, settings, AppGraph.secrets) }
    val busy = turns.any { it.pending }
    var input by rememberSaveable { mutableStateOf("") }
    var speakingId by remember { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()

    val speaker = remember { Speaker(context, asAlarm = false) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }

    LaunchedEffect(turns.size, turns.lastOrNull()?.pending) {
        if (turns.isNotEmpty()) listState.animateScrollToItem(turns.size)
    }

    fun send(text: String) {
        if (text.isBlank() || busy || missing != null) return
        AskSession.ask(text)
        input = ""
    }

    fun speak(turn: AskTurn) {
        val answer = turn.answer ?: return
        if (speakingId == turn.id) {
            speaker.stop()
            speakingId = null
            return
        }
        speaker.stop()
        speakingId = turn.id
        scope.launch {
            val spanish = Language.isSpanish(answer, ifUnsure = Language.isSpanish(turn.question))
            speaker.speak(AiText.forSpeech(answer), VoiceStyle.from(settings, spanish))
            if (speakingId == turn.id) speakingId = null
        }
    }

    Scaffold(
        containerColor = Black,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Ask JARVIS")
                        Text(
                            Assistant.sourceLabel(settings),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { sendToClaude(context, data, settings) }) {
                        Icon(Icons.Rounded.IosShare, contentDescription = "Send my data to Claude")
                    }
                    if (turns.isNotEmpty()) {
                        IconButton(onClick = {
                            speaker.stop()
                            AskSession.clear()
                        }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear the chat")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Black)
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (missing != null) {
                    item(key = "setup") {
                        SetupCard(
                            message = missing,
                            aiOff = AiEngine.of(settings.aiEngine) == AiEngine.OFF,
                            onOpenSettings = onOpenSettings,
                            onClaude = { sendToClaude(context, data, settings) }
                        )
                    }
                }
                if (turns.isEmpty()) {
                    item(key = "intro") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Ask about your day, tasks, habits, projects or notes. " +
                                    "Write in Spanish or English: JARVIS answers in the same language.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (s in SUGGESTIONS) {
                                    AssistChip(
                                        onClick = { send(s) },
                                        enabled = missing == null,
                                        label = { Text(s) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                items(turns, key = { it.id }) { turn ->
                    TurnView(
                        turn = turn,
                        speaking = speakingId == turn.id,
                        local = AiEngine.of(settings.aiEngine) == AiEngine.LOCAL,
                        onSpeak = { speak(turn) },
                        onCopy = { copy(context, AiText.forDisplay(turn.answer.orEmpty()).replace("**", "")) },
                        onSave = {
                            val answer = turn.answer ?: return@TurnView
                            launchAction {
                                AppGraph.repo.saveNote(
                                    Note(title = turn.question.take(80), body = AiText.forDisplay(answer).replace("**", ""))
                                )
                            }
                            Toast.makeText(context, "Saved to your Inbox", Toast.LENGTH_SHORT).show()
                        },
                        onRetry = { AskSession.retry(turn) },
                        onUndo = { AskSession.undo(turn) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(if (missing == null) "Ask anything…" else "Set up the AI first") },
                    enabled = missing == null,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(onSend = { send(input) }),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = { send(input) },
                    enabled = input.isNotBlank() && !busy && missing == null,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Cyan, contentColor = OnCyan)
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = OnCyan)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupCard(message: String, aiOff: Boolean, onOpenSettings: () -> Unit, onClaude: () -> Unit) {
    JarvisCard {
        Text(message, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
        if (aiOff) {
            Text(
                "Free options: an AI that runs on this phone (private, no internet), or a free cloud key " +
                    "(Groq, Gemini, OpenRouter). Or send your data to the Claude app and chat there.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            Button(onClick = onOpenSettings, modifier = Modifier.weight(1f)) { Text("Set up AI") }
            OutlinedButton(onClick = onClaude, modifier = Modifier.weight(1f)) { Text("Use Claude") }
        }
    }
}

@Composable
private fun TurnView(
    turn: AskTurn,
    speaking: Boolean,
    local: Boolean,
    onSpeak: () -> Unit,
    onCopy: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onUndo: () -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Tu pregunta, a la derecha.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Text(
                turn.question,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .background(CyanContainer, RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
        // La respuesta de JARVIS, a la izquierda.
        Column(
            Modifier
                .fillMaxWidth()
                .background(SurfaceCard, RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp))
                .padding(14.dp)
        ) {
            when {
                turn.pending -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Cyan)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (local) "Thinking on your phone… the first answer can take a minute." else "Thinking…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
                turn.error != null -> {
                    Text(turn.error, style = MaterialTheme.typography.bodyMedium, color = Warning)
                    OutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 8.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Try again")
                    }
                }
                else -> {
                    Text(rich(turn.answer.orEmpty()), style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                    // Lo que JARVIS creo o marco por ti, con opcion de deshacer.
                    if (turn.done.isNotEmpty()) {
                        Column(
                            Modifier
                                .padding(top = 10.dp)
                                .fillMaxWidth()
                                .background(CyanContainer.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            if (turn.undone) {
                                Text("Undone.", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                            } else {
                                for (line in turn.done) {
                                    Text(line, style = MaterialTheme.typography.bodyMedium, color = Cyan)
                                }
                                if (turn.undo != null) {
                                    TextButton(onClick = onUndo, contentPadding = PaddingValues(0.dp)) { Text("Undo") }
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Text(
                            turn.source,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onSpeak) {
                            Icon(
                                if (speaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = if (speaking) "Stop reading" else "Read aloud",
                                tint = if (speaking) Cyan else TextSecondary
                            )
                        }
                        IconButton(onClick = onSave) {
                            Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = "Save as a note", tint = TextSecondary)
                        }
                        IconButton(onClick = onCopy) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

/** La respuesta con sus **negritas** dibujadas en negrita. */
private fun rich(answer: String): AnnotatedString = buildAnnotatedString {
    val text = AiText.forDisplay(answer)
    var bold = false
    for (part in text.split("**")) {
        if (bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) } else append(part)
        bold = !bold
    }
}

private fun copy(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("JARVIS", text))
    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
}

/** Opcion A: envia tus datos a la app de Claude (o la que elijas). */
internal fun sendToClaude(context: Context, data: AppData, settings: Settings) {
    val text = ClaudeShare.text(data, settings)
    val opened = ClaudeShare.share(context, text)
    Toast.makeText(
        context,
        if (opened) "Opening Claude… (also copied, in case you prefer to paste it)"
        else "Copied. Choose Claude, or paste it in any AI chat.",
        Toast.LENGTH_LONG
    ).show()
}
