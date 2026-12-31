package com.jarvis.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jarvis.app.data.AppGraph
import com.jarvis.app.logic.CatchUpLogic
import com.jarvis.app.logic.NoteCategory
import com.jarvis.app.Routes
import androidx.compose.runtime.LaunchedEffect
import com.jarvis.app.ui.theme.Black
import com.jarvis.app.ui.theme.Cyan
import com.jarvis.app.ui.theme.CyanContainer
import com.jarvis.app.ui.theme.SurfaceCard
import com.jarvis.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.time.LocalDate

/** Las pestanas de la barra inferior. */
enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("Today", Icons.Rounded.WbSunny),
    TASKS("Tasks", Icons.Rounded.TaskAlt),
    HABITS("Habits", Icons.Rounded.GridView),
    BRAIN("Brain", Icons.Rounded.Psychology),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

/** Pantallas que se abren ENCIMA de las pestanas (editores y detalles). */
private sealed interface Overlay {
    data class TaskEdit(val id: Long?, val presetToday: Boolean, val projectId: Long? = null) : Overlay
    data class HabitEdit(val id: Long?) : Overlay
    data class NoteEdit(val id: Long?, val category: NoteCategory, val projectId: Long? = null) : Overlay
    data object Routine : Overlay
    data class ProjectView(val id: Long) : Overlay
    data class ProjectEdit(val id: Long?) : Overlay
    data object Ask : Overlay
    data class InboxThread(val pkg: String, val conversation: String) : Overlay
    data class CatchUp(val since: Long) : Overlay
}

/**
 * Raiz de la interfaz: decide que se ve.
 *  1. Primera vez -> bienvenida.
 *  2. Un editor abierto -> el editor a pantalla completa.
 *  3. Si no -> la pestana elegida, con la barra inferior.
 */
@Composable
fun JarvisRoot() {
    val settings by AppGraph.settings.flow.collectAsStateWithLifecycle()

    Surface(modifier = Modifier.fillMaxSize(), color = Black) {
        if (!settings.setupDone) {
            SetupScreen(settings)
            return@Surface
        }

        // null mientras la base de datos se lee por primera vez (un instante).
        val data = AppGraph.data.collectAsStateWithLifecycle().value ?: return@Surface
        val today = rememberToday()

        var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
        // Categoria de Brain (aqui para poder abrir el Inbox desde Today).
        var brainCategory by rememberSaveable { mutableStateOf<String?>(null) }
        // Mensajes de otras apps (Brain › Inbox), de su propia base de datos.
        val inbox by remember { AppGraph.inbox.observeRecent() }.collectAsStateWithLifecycle(initialValue = emptyList())
        val openInbox = {
            brainCategory = NoteCategory.INBOX.name
            tab = Tab.BRAIN
        }
        // Pila de pantallas abiertas encima de las pestanas: "atras" cierra la
        // de arriba (p. ej. tarea abierta desde un proyecto -> vuelve al proyecto).
        var stack by remember { mutableStateOf(listOf<Overlay>()) }
        val open: (Overlay) -> Unit = { stack = stack + it }
        val close = { stack = stack.dropLast(1) }

        // Al tocar el aviso de "Catch up" (con la app cerrada o abierta).
        val route by Routes.pending.collectAsStateWithLifecycle()
        LaunchedEffect(route) {
            val r = route as? Routes.Route.CatchUp ?: return@LaunchedEffect
            stack = stack.filterNot { it is Overlay.CatchUp } + Overlay.CatchUp(r.since)
            Routes.consume()
        }

        when (val current = stack.lastOrNull()) {
            is Overlay.TaskEdit -> TaskEditorScreen(
                taskId = current.id,
                presetToday = current.presetToday,
                today = today,
                projects = data.projects,
                onClose = close,
                presetProjectId = current.projectId
            )
            is Overlay.HabitEdit -> HabitEditorScreen(habitId = current.id, onClose = close)
            is Overlay.NoteEdit -> NoteEditorScreen(
                noteId = current.id,
                initialCategory = current.category,
                onClose = close,
                presetProjectId = current.projectId,
                projects = data.projects
            )
            Overlay.Routine -> RoutineEditorScreen(steps = data.routineSteps, onClose = close)
            is Overlay.ProjectView -> ProjectScreen(
                projectId = current.id,
                data = data,
                today = today,
                onBack = close,
                onEdit = { open(Overlay.ProjectEdit(current.id)) },
                onOpenTask = { open(Overlay.TaskEdit(it, presetToday = false)) },
                onNewTask = { open(Overlay.TaskEdit(null, presetToday = false, projectId = current.id)) },
                onOpenNote = { open(Overlay.NoteEdit(it, NoteCategory.PROJECT)) },
                onNewNote = { open(Overlay.NoteEdit(null, NoteCategory.PROJECT, projectId = current.id)) }
            )
            is Overlay.ProjectEdit -> ProjectEditorScreen(
                projectId = current.id,
                today = today,
                onClose = close,
                // Al borrarlo se cierran el editor y el detalle.
                onDeleted = { stack = stack.filterNot { it is Overlay.ProjectView && it.id == current.id }.dropLast(1) }
            )
            Overlay.Ask -> AskScreen(
                data = data,
                settings = settings,
                onBack = close,
                onOpenSettings = {
                    stack = emptyList()
                    tab = Tab.SETTINGS
                }
            )
            is Overlay.InboxThread -> InboxThreadScreen(
                pkg = current.pkg,
                conversation = current.conversation,
                settings = settings,
                onClose = close
            )
            is Overlay.CatchUp -> CatchUpScreen(
                since = current.since,
                settings = settings,
                onClose = close,
                onOpenThread = { pkg, chat -> open(Overlay.InboxThread(pkg, chat)) }
            )
            null -> {
                // En cualquier pestana que no sea la primera, "atras" vuelve a Today.
                BackHandler(enabled = tab != Tab.TODAY) { tab = Tab.TODAY }
                Scaffold(
                    containerColor = Black,
                    bottomBar = {
                        NavigationBar(containerColor = SurfaceCard) {
                            for (item in Tab.entries) {
                                NavigationBarItem(
                                    selected = tab == item,
                                    onClick = { tab = item },
                                    icon = { Icon(item.icon, contentDescription = null) },
                                    label = { Text(item.label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Cyan,
                                        selectedTextColor = Cyan,
                                        indicatorColor = CyanContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }
                ) { padding ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        when (tab) {
                            Tab.TODAY -> TodayScreen(
                                data = data,
                                settings = settings,
                                today = today,
                                onOpenTask = { open(Overlay.TaskEdit(it, presetToday = false)) },
                                onNewTask = { open(Overlay.TaskEdit(null, presetToday = true)) },
                                onOpenHabit = { open(Overlay.HabitEdit(it)) },
                                onEditRoutine = { open(Overlay.Routine) },
                                onOpenSettings = { tab = Tab.SETTINGS },
                                onOpenProject = { open(Overlay.ProjectView(it)) },
                                onAsk = { open(Overlay.Ask) },
                                inbox = if (settings.inboxEnabled) inbox else emptyList(),
                                onOpenInbox = openInbox
                            )
                            Tab.TASKS -> TasksScreen(
                                data = data,
                                today = today,
                                onOpenTask = { open(Overlay.TaskEdit(it, presetToday = false)) },
                                onNewTask = { open(Overlay.TaskEdit(null, presetToday = false)) }
                            )
                            Tab.HABITS -> HabitsScreen(
                                data = data,
                                today = today,
                                onOpenHabit = { open(Overlay.HabitEdit(it)) },
                                onNewHabit = { open(Overlay.HabitEdit(null)) }
                            )
                            Tab.BRAIN -> BrainScreen(
                                data = data,
                                today = today,
                                onOpenNote = { open(Overlay.NoteEdit(it, NoteCategory.INBOX)) },
                                onNewNote = { open(Overlay.NoteEdit(null, it)) },
                                onOpenProject = { open(Overlay.ProjectView(it)) },
                                onNewProject = { open(Overlay.ProjectEdit(null)) },
                                categoryName = brainCategory,
                                onCategory = { brainCategory = it },
                                inbox = inbox,
                                inboxEnabled = settings.inboxEnabled,
                                onOpenThread = { pkg, chat -> open(Overlay.InboxThread(pkg, chat)) },
                                onSetupInbox = { tab = Tab.SETTINGS },
                                onCatchUp = { open(Overlay.CatchUp(System.currentTimeMillis() - CatchUpLogic.RECENT_MS)) }
                            )
                            Tab.SETTINGS -> SettingsScreen(
                                data = data,
                                settings = settings,
                                onEditRoutine = { open(Overlay.Routine) },
                                onAsk = { open(Overlay.Ask) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** La fecha de hoy, que se actualiza sola al pasar la medianoche. */
@Composable
fun rememberToday(): LocalDate {
    val today by produceState(initialValue = LocalDate.now()) {
        while (true) {
            delay(20_000)
            value = LocalDate.now()
        }
    }
    return today
}
