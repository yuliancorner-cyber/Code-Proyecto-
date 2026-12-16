package com.jarvis.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jarvis.app.data.AppData
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Project
import com.jarvis.app.logic.Formats
import com.jarvis.app.logic.NoteLists
import com.jarvis.app.logic.ProjectLogic
import com.jarvis.app.logic.ProjectStatus
import com.jarvis.app.ui.components.ConfirmDialog
import com.jarvis.app.ui.components.DateDialog
import com.jarvis.app.ui.components.EditorScaffold
import com.jarvis.app.ui.components.EmptyState
import com.jarvis.app.ui.components.FieldLabel
import com.jarvis.app.ui.components.JarvisCard
import com.jarvis.app.ui.components.Meter
import com.jarvis.app.ui.components.SectionLabel
import com.jarvis.app.ui.components.Tag
import com.jarvis.app.ui.components.ValueRow
import com.jarvis.app.ui.components.launchAction
import com.jarvis.app.ui.theme.Cyan
import com.jarvis.app.ui.theme.Danger
import com.jarvis.app.ui.theme.TextMuted
import com.jarvis.app.ui.theme.TextPrimary
import com.jarvis.app.ui.theme.TextSecondary
import com.jarvis.app.ui.theme.Warning
import java.time.LocalDate

// PROYECTOS (la "P" del metodo PARA): lista, detalle y editor.

/** Tarjeta de un proyecto en una lista: nombre, fecha limite, avance y proxima accion. */
@Composable
internal fun ProjectCard(project: Project, data: AppData, today: LocalDate, onClick: () -> Unit) {
    val progress = ProjectLogic.progress(data.tasks, project.id)
    val status = ProjectStatus.of(project.status)
    val deadline = ProjectLogic.deadlineLabel(project, today)
    val overdue = ProjectLogic.isOverdue(project, today)
    val next = ProjectLogic.nextAction(data.tasks, project.id)

    JarvisCard(onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                ProjectLogic.title(project),
                style = MaterialTheme.typography.titleMedium,
                color = if (status == ProjectStatus.DONE) TextMuted else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (status != ProjectStatus.ACTIVE) Tag(status.label)
        }
        if (deadline != null && status != ProjectStatus.DONE) {
            Text(
                deadline,
                style = MaterialTheme.typography.bodyMedium,
                color = if (overdue) Danger else TextSecondary
            )
        }
        if (progress.total > 0) {
            Spacer(Modifier.height(8.dp))
            Meter(
                fraction = progress.fraction,
                height = 6.dp,
                description = "${project.name} ${progress.percent} percent done"
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${progress.done} of ${progress.total} tasks · ${progress.percent}%",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        if (next != null && status == ProjectStatus.ACTIVE) {
            Text(
                "Next: ${next.title}",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else if (status == ProjectStatus.ACTIVE && progress.total == 0) {
            Text(
                "No tasks yet. Add the first step.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}

/** La lista de proyectos dentro de la pestana Brain. */
@Composable
internal fun ProjectsList(
    data: AppData,
    today: LocalDate,
    onOpenProject: (Long) -> Unit
) {
    val sorted = remember(data.projects) { ProjectLogic.sorted(data.projects) }
    val open = sorted.filter { ProjectStatus.of(it.status) != ProjectStatus.DONE }
    val done = sorted.filter { ProjectStatus.of(it.status) == ProjectStatus.DONE }
    var showDone by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (sorted.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Folder,
                title = "No projects yet",
                text = "A project is a goal with a clear finish: a thesis, a trip, a move. " +
                    "Give it a deadline and tasks, and JARVIS tracks the progress."
            )
        }
        for (project in open) {
            ProjectCard(project, data, today) { onOpenProject(project.id) }
        }
        if (done.isNotEmpty()) {
            TextButton(onClick = { showDone = !showDone }) {
                Text(if (showDone) "Hide completed (${done.size})" else "Show completed (${done.size})")
            }
            if (showDone) {
                for (project in done) {
                    ProjectCard(project, data, today) { onOpenProject(project.id) }
                }
            }
        }
    }
}

/**
 * Detalle de un proyecto: su resultado, fecha limite, avance, la proxima
 * accion, todas sus tareas y sus notas.
 */
@Composable
fun ProjectScreen(
    projectId: Long,
    data: AppData,
    today: LocalDate,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onOpenTask: (Long) -> Unit,
    onNewTask: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onNewNote: () -> Unit
) {
    val project = data.projectsById[projectId]
    // Si se borro (desde el editor), se vuelve atras.
    LaunchedEffect(project == null) { if (project == null) onBack() }
    if (project == null) return

    val status = ProjectStatus.of(project.status)
    val progress = ProjectLogic.progress(data.tasks, projectId)
    val tasks = ProjectLogic.tasksOf(data.tasks, projectId)
    val pending = tasks.filter { !it.done }.sortedWith(com.jarvis.app.logic.TaskLists.ORDER)
    val completed = tasks.filter { it.done }.sortedByDescending { it.doneAt ?: 0 }
    val notes = NoteLists.filter(data.notes.filter { it.projectId == projectId }, null, "")
    val subtasksByTask = remember(data.subtasks) { data.subtasks.groupBy { it.taskId } }
    var menu by remember { mutableStateOf(false) }
    var confirmDone by remember { mutableStateOf(false) }
    var showCompleted by rememberSaveable { mutableStateOf(false) }

    EditorScaffold(
        title = ProjectLogic.title(project),
        onBack = onBack,
        actions = {
            IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit project") }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (status != ProjectStatus.DONE) {
                        DropdownMenuItem(
                            text = { Text("Mark as done") },
                            onClick = {
                                menu = false
                                confirmDone = true
                            }
                        )
                    }
                    if (status == ProjectStatus.ACTIVE) {
                        DropdownMenuItem(
                            text = { Text("Pause") },
                            onClick = {
                                menu = false
                                launchAction { AppGraph.repo.setProjectStatus(projectId, ProjectStatus.PAUSED) }
                            }
                        )
                    }
                    if (status != ProjectStatus.ACTIVE) {
                        DropdownMenuItem(
                            text = { Text(if (status == ProjectStatus.DONE) "Reopen" else "Resume") },
                            onClick = {
                                menu = false
                                launchAction { AppGraph.repo.setProjectStatus(projectId, ProjectStatus.ACTIVE) }
                            }
                        )
                    }
                }
            }
        }
    ) {
        JarvisCard {
            if (status != ProjectStatus.ACTIVE) {
                Tag(status.label, modifier = Modifier.padding(bottom = 6.dp))
            }
            if (project.outcome.isNotBlank()) {
                Text("DONE WHEN", style = MaterialTheme.typography.labelMedium, color = Cyan)
                Text(
                    project.outcome,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                )
            }
            ProjectLogic.deadlineLabel(project, today)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (ProjectLogic.isOverdue(project, today)) Danger else TextSecondary
                )
            }
            Spacer(Modifier.height(8.dp))
            Meter(
                fraction = progress.fraction,
                height = 8.dp,
                description = "${progress.percent} percent done"
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (progress.total == 0) "No tasks yet" else "${progress.done} of ${progress.total} tasks · ${progress.percent}%",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        SectionLabel("Tasks") {
            TextButton(onClick = onNewTask) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
        }
        if (pending.isEmpty()) {
            Text(
                if (completed.isEmpty()) "What's the very first step? Add it as a task."
                else "Nothing pending. Add the next step, or mark the project as done.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }
        pending.forEachIndexed { i, task ->
            if (i == 0 && status == ProjectStatus.ACTIVE) {
                Text("NEXT ACTION", style = MaterialTheme.typography.labelMedium, color = Cyan)
            }
            TaskRow(
                task = task,
                subtasks = subtasksByTask[task.id].orEmpty(),
                today = today,
                onToggle = { launchAction { AppGraph.repo.setTaskDone(task.id, it) } },
                onClick = { onOpenTask(task.id) }
            )
        }
        if (completed.isNotEmpty()) {
            TextButton(onClick = { showCompleted = !showCompleted }) {
                Text(if (showCompleted) "Hide completed (${completed.size})" else "Show completed (${completed.size})")
            }
            if (showCompleted) {
                for (task in completed) {
                    TaskRow(
                        task = task,
                        subtasks = emptyList(),
                        today = today,
                        onToggle = { launchAction { AppGraph.repo.setTaskDone(task.id, it) } },
                        onClick = { onOpenTask(task.id) }
                    )
                }
            }
        }

        SectionLabel("Notes") {
            TextButton(onClick = onNewNote) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
        }
        if (notes.isEmpty()) {
            Text(
                "Ideas, research and references for this project go here.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(bottom = 24.dp)
            )
        }
        for (note in notes) {
            JarvisCard(onClick = { onOpenNote(note.id) }, padding = 14.dp) {
                Text(
                    NoteLists.displayTitle(note),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val preview = note.takeaway.ifBlank { if (note.title.isBlank()) "" else note.body }.trim()
                if (preview.isNotEmpty()) {
                    Text(
                        preview,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDone) {
        ConfirmDialog(
            title = "Mark project as done?",
            text = "Great work. Its notes move to the Archive. You can reopen it later.",
            confirmLabel = "Mark as done",
            destructive = false,
            onConfirm = {
                confirmDone = false
                launchAction { AppGraph.repo.setProjectStatus(projectId, ProjectStatus.DONE) }
            },
            onDismiss = { confirmDone = false }
        )
    }
}

/** Crear o editar un proyecto: nombre, icono, resultado esperado y fecha limite. */
@Composable
fun ProjectEditorScreen(projectId: Long?, today: LocalDate, onClose: () -> Unit, onDeleted: () -> Unit) {
    var loaded by remember { mutableStateOf(projectId == null) }
    var project by remember { mutableStateOf(Project(name = "")) }
    var original by remember { mutableStateOf<Project?>(null) }

    LaunchedEffect(projectId) {
        if (projectId != null) {
            val stored = AppGraph.repo.projects.byId(projectId)
            if (stored == null) onClose() else {
                project = stored
                original = stored
                loaded = true
            }
        }
    }
    if (!loaded) return

    var showDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    fun save() {
        val toSave = project
        val before = original
        launchAction {
            val id = AppGraph.repo.saveProject(toSave.copy(status = before?.status ?: toSave.status))
            // El estado se cambia aparte para mover las notas al Archivo (o de vuelta).
            if (before != null && before.status != toSave.status) {
                AppGraph.repo.setProjectStatus(id, ProjectStatus.of(toSave.status))
            }
        }
        onClose()
    }

    EditorScaffold(
        title = if (projectId == null) "New project" else "Edit project",
        onBack = onClose,
        actions = {
            if (projectId != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete project", tint = Danger)
                }
            }
            TextButton(onClick = { save() }, enabled = project.name.isNotBlank()) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = project.emoji,
                onValueChange = { if (it.length <= 8) project = project.copy(emoji = it) },
                modifier = Modifier.width(84.dp),
                label = { Text("Icon") },
                singleLine = true
            )
            OutlinedTextField(
                value = project.name,
                onValueChange = { project = project.copy(name = it) },
                modifier = Modifier.weight(1f),
                label = { Text("Project name") },
                placeholder = { Text("Thesis") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                singleLine = true
            )
        }

        FieldLabel("Done when")
        OutlinedTextField(
            value = project.outcome,
            onValueChange = { project = project.copy(outcome = it) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("How will you know it's finished? e.g. Thesis submitted") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            maxLines = 3
        )
        Text(
            "A clear finish line turns a vague wish into a project you can complete.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        FieldLabel("Deadline")
        ValueRow(
            label = "Date",
            value = project.deadline?.let { Formats.relativeDate(LocalDate.ofEpochDay(it), today) } ?: "None",
            icon = Icons.Rounded.Event,
            onClick = { showDate = true }
        )

        if (projectId != null) {
            FieldLabel("Status")
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 24.dp)
            ) {
                for (s in ProjectStatus.entries) {
                    FilterChip(
                        selected = project.status == s.name,
                        onClick = { project = project.copy(status = s.name) },
                        label = { Text(s.label) }
                    )
                }
            }
            if (project.status == ProjectStatus.DONE.name && original?.status != ProjectStatus.DONE.name) {
                Text(
                    "When you save, this project's notes move to the Archive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Warning
                )
            }
        }
    }

    if (showDate) {
        DateDialog(
            initialEpochDay = project.deadline,
            onConfirm = {
                project = project.copy(deadline = it)
                showDate = false
            },
            onDismiss = { showDate = false },
            onClear = {
                project = project.copy(deadline = null)
                showDate = false
            }
        )
    }
    if (confirmDelete && projectId != null) {
        ConfirmDialog(
            title = "Delete this project?",
            text = "Its tasks and notes are kept, they just won't belong to a project anymore.",
            confirmLabel = "Delete",
            onConfirm = {
                launchAction { AppGraph.repo.deleteProject(projectId) }
                onDeleted()
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

/** Fila pequena "📁 Thesis · Due in 3 days" para la pantalla de inicio. */
@Composable
internal fun ProjectDueRow(project: Project, data: AppData, today: LocalDate, onClick: () -> Unit) {
    val progress = ProjectLogic.progress(data.tasks, project.id)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(ProjectLogic.title(project), style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(
                ProjectLogic.deadlineLabel(project, today).orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = if (ProjectLogic.isOverdue(project, today)) Danger else TextSecondary
            )
        }
        Text("${progress.percent}%", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
    }
}
