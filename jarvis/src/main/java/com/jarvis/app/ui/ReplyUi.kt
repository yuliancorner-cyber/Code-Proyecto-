package com.jarvis.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.app.ai.AiException
import com.jarvis.app.ai.Assistant
import com.jarvis.app.calendar.PhoneCalendar
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.InboxItem
import com.jarvis.app.data.Settings
import com.jarvis.app.inbox.InboxReply
import com.jarvis.app.inbox.ReplyAssist
import com.jarvis.app.logic.BusyBlock
import com.jarvis.app.logic.CatchUpLogic
import com.jarvis.app.logic.DraftIntent
import com.jarvis.app.logic.Formats
import com.jarvis.app.logic.InboxConversation
import com.jarvis.app.logic.InboxLogic
import com.jarvis.app.logic.QuickReplies
import com.jarvis.app.ui.components.ConfirmDialog
import com.jarvis.app.ui.components.EmptyState
import com.jarvis.app.ui.components.FieldLabel
import com.jarvis.app.ui.components.JarvisCard
import com.jarvis.app.ui.components.Tag
import com.jarvis.app.ui.components.ValueRow
import com.jarvis.app.ui.components.is24Hour
import com.jarvis.app.ui.components.launchAction
import com.jarvis.app.ui.theme.Black
import com.jarvis.app.ui.theme.Cyan
import com.jarvis.app.ui.theme.OnCyan
import com.jarvis.app.ui.theme.TextMuted
import com.jarvis.app.ui.theme.TextPrimary
import com.jarvis.app.ui.theme.TextSecondary
import com.jarvis.app.ui.theme.Warning
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Un aviso corto (Toast) siempre en el hilo principal: despues de enviar o de
 * esperar a la IA, el codigo puede seguir en otro hilo.
 */
internal fun toast(context: android.content.Context, text: String?, long: Boolean = false) {
    val message = text ?: return
    androidx.core.content.ContextCompat.getMainExecutor(context).execute {
        Toast.makeText(context, message, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }
}

/** "3:00 PM": la hora a la que termina un rato ocupado. */
internal fun BusyBlock.endLabel(is24: Boolean): String = Formats.time(end.hour * 60 + end.minute, is24)

/**
 * Las respuestas rapidas encima del campo de respuesta: un toque las pone en
 * el campo (no las envia). Si tu calendario dice que estas ocupado, la
 * primera es "Busy until 3:00 PM".
 */
@Composable
internal fun QuickReplyBar(
    settings: Settings,
    busyNow: BusyBlock?,
    onInsert: (String) -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val is24 = is24Hour()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busyNow != null) {
            val until = busyNow.endLabel(is24)
            AssistChip(
                onClick = { onInsert(QuickReplies.fill(settings.busyReply, until)) },
                label = { Text("Busy until $until") },
                leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(18.dp)) },
                colors = AssistChipDefaults.assistChipColors(labelColor = Cyan, leadingIconContentColor = Cyan)
            )
        }
        for (reply in settings.quickReplies) {
            SuggestionChip(onClick = { onInsert(reply) }, label = { Text(QuickReplies.chipLabel(reply)) })
        }
        AssistChip(
            onClick = onEdit,
            label = { Text(if (settings.quickReplies.isEmpty()) "Add quick replies" else "Edit") },
            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) }
        )
    }
}

/** El boton ✨: un menu con lo que le pides a la IA (responder, decir que si, mejorar tu texto...). */
@Composable
internal fun DraftButton(hasText: Boolean, drafting: Boolean, enabled: Boolean, onDraft: (DraftIntent) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, enabled = enabled && !drafting) {
            if (drafting) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Cyan)
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = "Draft a reply with AI", tint = Cyan)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (intent in DraftIntent.entries.filter { it.inMenu }) {
                if (intent == DraftIntent.IMPROVE && !hasText) continue
                DropdownMenuItem(
                    text = { Text(intent.label) },
                    onClick = {
                        open = false
                        onDraft(intent)
                    }
                )
            }
        }
    }
}

/** Texto del dialogo que pide permiso antes de mandar un chat a la IA en la nube. */
internal fun draftConsentText(settings: Settings, chats: Int = 1): String {
    val what = if (chats == 1) "the last messages of this chat" else "the last messages of these $chats chats"
    return "JARVIS will send $what to ${Assistant.sourceLabel(settings)} to write a draft. " +
        "Only the chat and when you're free, never your tasks or notes. You'll review it before sending."
}

/**
 * Tus respuestas rapidas: quitar, agregar y volver a las de siempre. Tambien
 * las dos frases especiales: mientras estas ocupado y despues.
 */
@Composable
internal fun QuickRepliesDialog(settings: Settings, onDismiss: () -> Unit) {
    var replies by remember { mutableStateOf(settings.quickReplies) }
    var adding by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(settings.busyReply) }
    var after by remember { mutableStateOf(settings.afterBusyReply) }

    fun save() {
        val extra = QuickReplies.tidy(adding)
        val list = QuickReplies.normalize(if (extra.isEmpty()) replies else replies + extra)
        AppGraph.settings.update {
            it.copy(
                quickReplies = list,
                busyReply = QuickReplies.tidy(busy).ifEmpty { QuickReplies.DEFAULT_BUSY },
                afterBusyReply = QuickReplies.tidy(after).ifEmpty { QuickReplies.DEFAULT_AFTER }
            )
        }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick replies") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Tap one while replying to add it to your message. Nothing is sent until you tap Send.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.size(8.dp))
                if (replies.isEmpty()) {
                    Text("No quick replies yet.", style = MaterialTheme.typography.bodyMedium, color = TextMuted)
                }
                for (reply in replies) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(reply, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
                        IconButton(onClick = { replies = replies - reply }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove $reply", tint = TextSecondary)
                        }
                    }
                }
                if (replies.size < QuickReplies.MAX) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = adding,
                            onValueChange = { adding = it },
                            placeholder = { Text("New quick reply") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                replies = QuickReplies.normalize(replies + adding)
                                adding = ""
                            },
                            enabled = adding.isNotBlank()
                        ) { Text("Add") }
                    }
                }
                TextButton(onClick = { replies = QuickReplies.DEFAULTS }) { Text("Use the default ones") }

                FieldLabel("While you're busy", Modifier.padding(top = 8.dp))
                OutlinedTextField(
                    value = busy,
                    onValueChange = { busy = it },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Shown as “Busy until …” while your calendar says you're in an event. {time} becomes the time it ends.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
                FieldLabel("After being busy", Modifier.padding(top = 8.dp))
                OutlinedTextField(
                    value = after,
                    onValueChange = { after = it },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Ready in Catch up for each person who wrote while you were busy.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            }
        },
        confirmButton = { TextButton(onClick = { save() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

/** Ajustes › Connectors › App inbox: respuestas rapidas y "Catch up". */
@Composable
internal fun ReplySettings(settings: Settings) {
    val context = LocalContext.current
    var editing by remember { mutableStateOf(false) }
    val resumed = rememberResumeCount()
    val calendarOn = remember(resumed, settings.calendarEnabled) { PhoneCalendar.isOn(context, settings) }
    ValueRow(
        label = "Quick replies",
        value = if (settings.quickReplies.isEmpty()) "None" else "${settings.quickReplies.size}",
        onClick = { editing = true }
    )
    SwitchRow("Catch me up after calendar events", settings.catchUpEnabled) { on ->
        AppGraph.settings.update { it.copy(catchUpEnabled = on) }
    }
    Text(
        "If someone writes while your calendar says you're busy, JARVIS tells you who wrote when it ends, " +
            "with a reply ready for each chat. You still tap Send for each one.",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    )
    if (settings.catchUpEnabled && !calendarOn) {
        Text(
            "Turn on “Show my calendar” above so JARVIS knows when you're busy.",
            style = MaterialTheme.typography.bodySmall,
            color = Warning,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
    if (editing) QuickRepliesDialog(settings, onDismiss = { editing = false })
}

/** En Brain › Inbox: cuantos chats esperan tu respuesta. */
@Composable
internal fun CatchUpBanner(count: Int, onClick: () -> Unit) {
    JarvisCard(onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.DoneAll, contentDescription = null, tint = Cyan)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (count == 1) "Catch up · 1 chat is waiting" else "Catch up · $count chats are waiting",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Text(
                    "Reply to each one from here, with a quick reply or your AI.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }
    }
}

/**
 * "Catch up": los chats que te escribieron desde [since] y esperan tu
 * respuesta. Cada uno con una respuesta lista (la tuya de "despues de estar
 * ocupado" o la de la IA) y su boton Send. Nada se envia solo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatchUpScreen(since: Long, settings: Settings, onClose: () -> Unit, onOpenThread: (pkg: String, conversation: String) -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val is24 = is24Hour()
    val items by remember { AppGraph.inbox.observeRecent() }.collectAsStateWithLifecycle(initialValue = null)
    val waiting = remember(items, since) { items?.let { CatchUpLogic.waiting(it, since) } }
    // Lo que escribiste en cada chat (clave = app/chat). Sin tocar: la respuesta lista.
    val drafts = remember { mutableStateMapOf<String, String>() }
    val drafting = remember { mutableStateListOf<String>() }
    val sending = remember { mutableStateListOf<String>() }
    var consent by remember { mutableStateOf<(() -> Unit)?>(null) }
    var consentChats by remember { mutableIntStateOf(1) }
    var consented by remember { mutableStateOf(false) }
    val resumed = rememberResumeCount()

    fun textOf(c: InboxConversation) = drafts[c.key] ?: CatchUpLogic.prefill(c, settings.afterBusyReply)

    suspend fun draftOne(c: InboxConversation) {
        if (c.key in drafting) return
        drafting += c.key
        try {
            val prefill = CatchUpLogic.prefill(c, settings.afterBusyReply)
            val mine = textOf(c).takeIf { it != prefill }.orEmpty()
            val chat = AppGraph.inbox.conversation(c.pkg, c.title)
            drafts[c.key] = ReplyAssist.draft(context, settings, c.app, c.title, chat, DraftIntent.CATCH_UP, mine)
        } finally {
            drafting -= c.key
        }
    }

    fun withConsent(chats: Int, action: () -> Unit) {
        if (ReplyAssist.needsConfirm(settings) && !consented) {
            consentChats = chats
            consent = action
        } else action()
    }

    fun draft(list: List<InboxConversation>) = withConsent(list.size) {
        scope.launch {
            try {
                for (c in list) draftOne(c)
            } catch (e: AiException) {
                toast(context, e.message, long = true)
            } catch (e: Exception) {
                toast(context, "The AI failed.", long = true)
            }
        }
    }

    fun send(c: InboxConversation, lastKey: String) {
        val text = textOf(c).trim()
        if (text.isEmpty() || c.key in sending) return
        sending += c.key
        scope.launch {
            val ok = InboxReply.send(context, c.pkg, c.title, lastKey, c.app, text)
            sending -= c.key
            if (ok) {
                drafts.remove(c.key)
                toast(context, "Sent to ${c.title} on ${c.app}")
            } else {
                toast(context, "Couldn't send it. Open ${c.app} to reply.", long = true)
            }
        }
    }

    Scaffold(
        containerColor = Black,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Catch up")
                        val recent = System.currentTimeMillis() - since >= CatchUpLogic.RECENT_MS - 60_000L
                        val at = LocalDateTime.ofInstant(Instant.ofEpochMilli(since), ZoneId.systemDefault())
                        Text(
                            if (recent) "Waiting for your reply · last 24 hours"
                            else "Waiting for your reply · since ${Formats.time(at.hour * 60 + at.minute, is24)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Black)
            )
        }
    ) { padding ->
        val list = waiting ?: return@Scaffold
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (list.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.DoneAll,
                        title = "All caught up",
                        text = "Nobody is waiting for your reply."
                    )
                }
                return@LazyColumn
            }
            item(key = "intro") {
                Column {
                    Text(
                        "Each chat has a reply ready. Change it if you want, then tap Send. Nothing is sent on its own.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (Assistant.isOn(settings)) {
                        OutlinedButton(
                            onClick = { draft(list) },
                            enabled = drafting.isEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Cyan, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (drafting.isEmpty()) "Draft all with AI" else "Drafting…")
                        }
                    }
                }
            }
            items(list, key = { it.key }) { c ->
                val lastKey = c.items.firstOrNull { it.sender != InboxItem.SELF }?.notificationKey.orEmpty()
                val canReply = remember(c.items.size, resumed, sending.size) { InboxReply.canReply(context, c.pkg, c.title, lastKey) }
                CatchUpCard(
                    conversation = c,
                    text = textOf(c),
                    onText = { drafts[c.key] = it },
                    canReply = canReply,
                    aiOn = Assistant.isOn(settings),
                    drafting = c.key in drafting,
                    sending = c.key in sending,
                    quickReplies = settings.quickReplies,
                    onDraft = { draft(listOf(c)) },
                    onSend = { send(c, lastKey) },
                    onOpen = { onOpenThread(c.pkg, c.title) },
                    onOpenApp = {
                        if (!InboxReply.open(context, c.pkg, c.title, lastKey)) {
                            Toast.makeText(context, "Could not open ${c.app}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onMarkRead = { launchAction { AppGraph.inbox.markConversationRead(c.pkg, c.title) } }
                )
            }
        }
    }

    consent?.let { action ->
        ConfirmDialog(
            title = "Draft with your AI?",
            text = draftConsentText(settings, consentChats),
            confirmLabel = "Draft",
            destructive = false,
            onConfirm = {
                consent = null
                consented = true
                action()
            },
            onDismiss = { consent = null }
        )
    }
}

@Composable
private fun CatchUpCard(
    conversation: InboxConversation,
    text: String,
    onText: (String) -> Unit,
    canReply: Boolean,
    aiOn: Boolean,
    drafting: Boolean,
    sending: Boolean,
    quickReplies: List<String>,
    onDraft: () -> Unit,
    onSend: () -> Unit,
    onOpen: () -> Unit,
    onOpenApp: () -> Unit,
    onMarkRead: () -> Unit
) {
    val is24 = is24Hour()
    val now = System.currentTimeMillis()
    JarvisCard(padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(conversation.app, dot = appColor(conversation.pkg))
            Spacer(Modifier.weight(1f))
            Text(
                InboxLogic.timeLabel(conversation.lastAt, now, is24Hour = is24),
                style = MaterialTheme.typography.labelSmall,
                color = Cyan
            )
        }
        Text(
            conversation.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
        for (item in CatchUpLogic.unreadLines(conversation)) {
            Text(
                if (item.sender == conversation.title) item.text else InboxLogic.line(item),
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        if (canReply) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (reply in quickReplies) {
                    SuggestionChip(onClick = { onText(reply) }, label = { Text(QuickReplies.chipLabel(reply)) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                if (aiOn) {
                    IconButton(onClick = onDraft, enabled = !drafting && !sending) {
                        if (drafting) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Cyan)
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = "Draft a reply to ${conversation.title} with AI", tint = Cyan)
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = onText,
                    placeholder = { Text("Reply to ${conversation.title}") },
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    onClick = onSend,
                    enabled = text.isNotBlank() && !sending && !drafting,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Cyan, contentColor = OnCyan)
                ) {
                    if (sending) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = OnCyan)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send to ${conversation.title}")
                    }
                }
            }
        } else {
            Text(
                "Its notification is gone, so reply in ${conversation.app}.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        Row(Modifier.padding(top = 2.dp)) {
            if (!canReply) TextButton(onClick = onOpenApp) { Text("Open ${conversation.app}") }
            TextButton(onClick = onOpen) { Text("Open chat") }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onMarkRead) { Text("Mark as read", color = TextSecondary) }
        }
    }
}
