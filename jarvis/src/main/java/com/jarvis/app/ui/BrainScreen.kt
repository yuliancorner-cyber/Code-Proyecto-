package com.jarvis.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jarvis.app.data.AppData
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.InboxItem
import com.jarvis.app.data.Note
import com.jarvis.app.data.Task
import com.jarvis.app.logic.CatchUpLogic
import com.jarvis.app.logic.InboxConversation
import com.jarvis.app.logic.InboxLogic
import com.jarvis.app.logic.NoteCategory
import com.jarvis.app.logic.NoteLists
import com.jarvis.app.logic.ProjectLogic
import com.jarvis.app.logic.ProjectStatus
import com.jarvis.app.ui.components.ConfirmDialog
import com.jarvis.app.ui.components.EditorScaffold
import com.jarvis.app.ui.components.EmptyState
import com.jarvis.app.ui.components.FieldLabel
import com.jarvis.app.ui.components.JarvisCard
import com.jarvis.app.ui.components.Tag
import com.jarvis.app.ui.components.launchAction
import com.jarvis.app.ui.theme.Cyan
import com.jarvis.app.ui.theme.Danger
import com.jarvis.app.ui.theme.OnCyan
import com.jarvis.app.ui.theme.TextMuted
import com.jarvis.app.ui.theme.TextPrimary
import com.jarvis.app.ui.theme.TextSecondary

/**
 * El "segundo cerebro": notas organizadas con el metodo PARA (Projects, Areas,
 * Resources, Archive) mas una bandeja de entrada para lo recien capturado.
 */
@Composable
fun BrainScreen(
    data: AppData,
    today: java.time.LocalDate,
    onOpenNote: (Long) -> Unit,
    onNewNote: (NoteCategory) -> Unit,
    onOpenProject: (Long) -> Unit,
    onNewProject: () -> Unit,
    /** Categoria elegida (null = todas). La guarda JarvisRoot para poder abrir el Inbox desde Today. */
    categoryName: String? = null,
    onCategory: (String?) -> Unit = {},
    /** Mensajes de otras apps (Brain › Inbox) y si la bandeja esta activada. */
    inbox: List<InboxItem> = emptyList(),
    inboxEnabled: Boolean = false,
    onOpenThread: (pkg: String, conversation: String) -> Unit = { _, _ -> },
    onSetupInbox: () -> Unit = {},
    /** "Catch up": responder uno por uno a los chats que esperan. */
    onCatchUp: () -> Unit = {}
) {
    // Dos vistas: notas (bandeja + PARA) o proyectos.
    var showProjects by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val category = categoryName?.let { NoteCategory.of(it) }
    val inInbox = category == NoteCategory.INBOX
    // Dentro del Inbox: todo, solo notas o una app ("com.whatsapp").
    var source by rememberSaveable { mutableStateOf<String?>(null) }

    val notes = remember(data.notes, category, query) { NoteLists.filter(data.notes, category, query) }
    val counts = remember(data.notes) { data.notes.groupingBy { it.category }.eachCount() }
    val conversations = remember(inbox) { InboxLogic.conversations(inbox) }
    val apps = remember(conversations) {
        conversations.groupBy { it.pkg }.map { (pkg, list) -> Triple(pkg, list.first().app, list.sumOf { it.unread }) }
            .sortedWith(compareByDescending<Triple<String, String, Int>> { it.third }.thenBy { it.second.lowercase() })
    }
    val unreadMessages = remember(conversations) { conversations.sumOf { it.unread } }
    // El Inbox mezcla tus notas recien capturadas y los chats de tus apps, del mas nuevo al mas viejo.
    val entries = remember(notes, conversations, inInbox, source, query) {
        if (!inInbox) notes.map { BrainEntry.NoteEntry(it) }
        else {
            val noteEntries = if (source == null || source == SOURCE_NOTES) notes.map { BrainEntry.NoteEntry(it) } else emptyList()
            val chats = if (source == SOURCE_NOTES) emptyList()
            else InboxLogic.search(conversations, query).filter { source == null || it.pkg == source }
            (noteEntries + chats.map { BrainEntry.ChatEntry(it) })
                .sortedWith(compareByDescending<BrainEntry> { it.pinned }.thenByDescending { it.time })
        }
    }
    val nowMillis = remember(inbox) { System.currentTimeMillis() }
    // Chats que esperan tu respuesta (ultimo dia).
    val waitingChats = remember(inbox, inboxEnabled) {
        if (!inboxEnabled) 0 else CatchUpLogic.waiting(inbox, nowMillis - CatchUpLogic.RECENT_MS).size
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "header") {
                Column {
                    Text(
                        "Brain",
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Text(
                        "Capture now. Organize later.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showProjects,
                            onClick = { showProjects = false },
                            label = { Text("Notes") }
                        )
                        val openProjects = data.projects.count { ProjectStatus.of(it.status) != ProjectStatus.DONE }
                        FilterChip(
                            selected = showProjects,
                            onClick = { showProjects = true },
                            label = { Text(if (openProjects > 0) "Projects $openProjects" else "Projects") }
                        )
                    }
                    if (showProjects) return@Column
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search your notes") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = category == null,
                            onClick = { onCategory(null) },
                            label = { Text("All") }
                        )
                        for (option in NoteCategory.entries) {
                            val count = (counts[option.name] ?: 0) + if (option == NoteCategory.INBOX) unreadMessages else 0
                            FilterChip(
                                selected = category == option,
                                onClick = { onCategory(option.name) },
                                label = { Text(if (count > 0) "${option.label} $count" else option.label) }
                            )
                        }
                    }
                    if (category != null) {
                        Text(
                            if (inInbox && inboxEnabled) "Captured notes and messages from your apps. Sort them later."
                            else category.hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    // De donde viene: todo, tus notas o cada app.
                    if (inInbox && conversations.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(selected = source == null, onClick = { source = null }, label = { Text("Everything") })
                            FilterChip(
                                selected = source == SOURCE_NOTES,
                                onClick = { source = SOURCE_NOTES },
                                label = { Text("Notes") }
                            )
                            for ((pkg, app, unread) in apps) {
                                FilterChip(
                                    selected = source == pkg,
                                    onClick = { source = pkg },
                                    label = { Text(if (unread > 0) "$app $unread" else app) },
                                    leadingIcon = {
                                        Box(
                                            Modifier
                                                .size(8.dp)
                                                .background(appColor(pkg), CircleShape)
                                        )
                                    }
                                )
                            }
                        }
                        if (unreadMessages > 0) {
                            TextButton(onClick = { launchAction { AppGraph.inbox.markAllRead() } }) {
                                Text("Mark all messages as read")
                            }
                        }
                    }
                }
            }

            if (showProjects) {
                item(key = "projects") {
                    ProjectsList(data = data, today = today, onOpenProject = onOpenProject)
                }
            }

            if (!showProjects && inInbox && waitingChats > 0 && query.isBlank() && source != SOURCE_NOTES) {
                item(key = "catch-up") { CatchUpBanner(waitingChats, onCatchUp) }
            }

            if (!showProjects && inInbox && !inboxEnabled && conversations.isEmpty()) {
                item(key = "inbox-setup") { InboxSetupCard(onSetupInbox) }
            }

            if (!showProjects && entries.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Rounded.Psychology,
                        title = if (query.isNotBlank()) "Nothing matches" else "Nothing here yet",
                        text = if (query.isNotBlank()) {
                            "Try a different search."
                        } else {
                            "Ideas, references, plans: write them down so your mind doesn't have to hold them."
                        }
                    )
                }
            }

            items(if (showProjects) emptyList() else entries, key = { it.key }) { entry ->
                if (entry is BrainEntry.ChatEntry) {
                    ConversationCard(entry.conversation, nowMillis) {
                        onOpenThread(entry.conversation.pkg, entry.conversation.title)
                    }
                    return@items
                }
                val note = (entry as BrainEntry.NoteEntry).note
                JarvisCard(onClick = { onOpenNote(note.id) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            NoteLists.displayTitle(note),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (note.pinned) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = Cyan,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    // La idea clave, si la tiene; si no, el comienzo del texto.
                    val preview = note.takeaway.ifBlank {
                        if (note.title.isBlank()) "" else note.body
                    }.trim()
                    if (preview.isNotEmpty()) {
                        Text(
                            preview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    val projectName = data.projectsById[note.projectId]?.let { ProjectLogic.title(it) }
                    if (category == null || projectName != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 8.dp)
                        ) {
                            if (category == null) Tag(NoteCategory.of(note.category).label)
                            if (projectName != null) Tag(projectName)
                        }
                    } else if (inInbox && conversations.isNotEmpty()) {
                        // Junto a los mensajes, las notas tambien dicen de donde vienen.
                        Tag("Note", dot = Cyan, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { if (showProjects) onNewProject() else onNewNote(category ?: NoteCategory.INBOX) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            containerColor = Cyan,
            contentColor = OnCyan
        ) {
            Icon(Icons.Rounded.Add, contentDescription = if (showProjects) "New project" else "New note")
        }
    }
}

private const val SOURCE_NOTES = "notes"

/** Lo que se ve en la lista de Brain: una nota o un chat de otra app. */
private sealed interface BrainEntry {
    val key: String
    val time: Long
    val pinned: Boolean

    data class NoteEntry(val note: Note) : BrainEntry {
        override val key get() = "note-${note.id}"
        override val time get() = note.updatedAt
        override val pinned get() = note.pinned
    }

    data class ChatEntry(val conversation: InboxConversation) : BrainEntry {
        override val key get() = "chat-${conversation.key}"
        override val time get() = conversation.lastAt
        override val pinned get() = false
    }
}

/**
 * Editor de una nota. Se guarda sola al salir (como Google Keep): no hay
 * boton "Save". Una nota nueva que se deja vacia no se guarda.
 */
@Composable
fun NoteEditorScreen(
    noteId: Long?,
    initialCategory: NoteCategory,
    onClose: () -> Unit,
    presetProjectId: Long? = null,
    projects: List<com.jarvis.app.data.Project> = emptyList()
) {
    var loaded by remember { mutableStateOf(noteId == null) }
    var note by remember {
        mutableStateOf(
            Note(
                category = if (presetProjectId != null) NoteCategory.PROJECT.name else initialCategory.name,
                projectId = presetProjectId
            )
        )
    }
    var original by remember { mutableStateOf(note) }

    LaunchedEffect(noteId) {
        if (noteId != null) {
            val stored = AppGraph.repo.notes.byId(noteId)
            if (stored == null) onClose() else {
                note = stored
                original = stored
                loaded = true
            }
        }
    }
    if (!loaded) return

    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }

    fun saveAndClose() {
        val current = note.copy(title = note.title.trim(), takeaway = note.takeaway.trim())
        val empty = current.title.isBlank() && current.body.isBlank() && current.takeaway.isBlank()
        if (current != original && !(noteId == null && empty)) {
            launchAction { AppGraph.repo.saveNote(current) }
        }
        onClose()
    }

    EditorScaffold(
        title = if (noteId == null) "New note" else "Note",
        onBack = { saveAndClose() },
        actions = {
            IconButton(onClick = { note = note.copy(pinned = !note.pinned) }) {
                Icon(
                    Icons.Rounded.PushPin,
                    contentDescription = if (note.pinned) "Unpin note" else "Pin note",
                    tint = if (note.pinned) Cyan else TextMuted
                )
            }
            // "Express": convertir la idea en una accion.
            IconButton(
                onClick = {
                    val title = NoteLists.displayTitle(note)
                    val body = note.body
                    launchAction { AppGraph.repo.saveTask(Task(title = title, notes = body), emptyList()) }
                    android.widget.Toast.makeText(context, "Task created", android.widget.Toast.LENGTH_SHORT).show()
                },
                enabled = note.title.isNotBlank() || note.body.isNotBlank()
            ) {
                Icon(Icons.Rounded.TaskAlt, contentDescription = "Turn into a task")
            }
            if (noteId != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete note", tint = Danger)
                }
            }
        }
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (option in NoteCategory.entries) {
                FilterChip(
                    selected = note.category == option.name,
                    onClick = { note = note.copy(category = option.name) },
                    label = { Text(option.label) }
                )
            }
        }
        Text(
            NoteCategory.of(note.category).hint,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        // En la categoria Projects (o si ya tiene uno), se elige a que proyecto pertenece.
        if (note.category == NoteCategory.PROJECT.name || note.projectId != null) {
            val choices = projects.filter {
                ProjectStatus.of(it.status) != ProjectStatus.DONE || it.id == note.projectId
            }
            com.jarvis.app.ui.components.ChoiceRow(
                label = "Project",
                value = note.projectId?.let { id -> projects.firstOrNull { it.id == id } }
                    ?.let { ProjectLogic.title(it) } ?: "None",
                options = listOf<Pair<Long?, String>>(null to "None") + choices.map { it.id to ProjectLogic.title(it) },
                onSelect = { id ->
                    note = note.copy(
                        projectId = id,
                        category = if (id != null && note.category != NoteCategory.ARCHIVE.name) {
                            NoteCategory.PROJECT.name
                        } else note.category
                    )
                }
            )
        }

        OutlinedTextField(
            value = note.title,
            onValueChange = { note = note.copy(title = it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Title") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 2
        )
        OutlinedTextField(
            value = note.body,
            onValueChange = { note = note.copy(body = it) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Note") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            minLines = 8
        )

        FieldLabel("Key takeaway")
        OutlinedTextField(
            value = note.takeaway,
            onValueChange = { note = note.copy(takeaway = it) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            placeholder = { Text("The one line future you needs to read") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 3
        )
    }

    if (confirmDelete && noteId != null) {
        ConfirmDialog(
            title = "Delete this note?",
            text = "It will be removed for good.",
            confirmLabel = "Delete",
            onConfirm = {
                launchAction { AppGraph.repo.deleteNote(noteId) }
                onClose()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}
