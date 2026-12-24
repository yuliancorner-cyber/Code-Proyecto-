package com.jarvis.app.data

import android.content.Context
import androidx.room.withTransaction
import com.jarvis.app.logic.CheckInLogic
import com.jarvis.app.logic.HabitStats
import com.jarvis.app.logic.NoteCategory
import com.jarvis.app.logic.ProjectStatus
import com.jarvis.app.logic.Recurrence
import com.jarvis.app.logic.Repeat
import com.jarvis.app.reminders.CheckIns
import com.jarvis.app.reminders.ReminderScheduler
import java.time.LocalDate

/**
 * Todas las ACCIONES sobre los datos (crear una tarea, marcar un habito...).
 * Las pantallas y las notificaciones llaman aqui en vez de tocar las tablas
 * directamente, asi las reglas viven en un solo sitio; por ejemplo, que tras
 * cambiar una tarea haya que reprogramar los recordatorios.
 */
class Repo(private val context: Context, private val db: AppDatabase) {
    val tasks: TaskDao = db.taskDao()
    val habits: HabitDao = db.habitDao()
    val routine: RoutineDao = db.routineDao()
    val notes: NoteDao = db.noteDao()
    val projects: ProjectDao = db.projectDao()

    private fun now() = System.currentTimeMillis()
    private suspend fun syncReminders() = ReminderScheduler.sync(context)

    // ------------------------------------------------------------- Tareas

    /** Crea o actualiza una tarea junto con sus pasos. Devuelve su id. */
    suspend fun saveTask(task: Task, subtasks: List<Subtask>): Long {
        val id = db.withTransaction {
            val id = if (task.id == 0L) {
                tasks.insert(task.copy(createdAt = now()))
            } else {
                tasks.update(task)
                task.id
            }
            tasks.deleteSubtasksOf(id)
            tasks.insertSubtasks(
                subtasks.filter { it.title.isNotBlank() }
                    .mapIndexed { i, s -> s.copy(id = 0, taskId = id, position = i) }
            )
            id
        }
        syncReminders()
        return id
    }

    /** Captura rapida: una tarea solo con titulo (para hoy o sin fecha). */
    suspend fun quickTask(title: String, forToday: Boolean): Long =
        saveTask(
            Task(
                title = title.trim(),
                dueDate = if (forToday) LocalDate.now().toEpochDay() else null
            ),
            emptyList()
        )

    /**
     * Marca o desmarca una tarea. Si se repite, al completarla se crea la
     * siguiente repeticion; al desmarcarla, esa repeticion se borra.
     */
    suspend fun setTaskDone(id: Long, done: Boolean) {
        db.withTransaction {
            val task = tasks.byId(id) ?: return@withTransaction
            if (task.done == done) return@withTransaction
            if (done) {
                var spawned: Long? = null
                val repeat = Repeat.of(task.repeat)
                if (repeat != Repeat.NONE && task.dueDate != null) {
                    val next = Recurrence.next(
                        LocalDate.ofEpochDay(task.dueDate), repeat, task.repeatDays, LocalDate.now()
                    )
                    if (next != null) {
                        val newId = tasks.insert(
                            task.copy(
                                id = 0, dueDate = next.toEpochDay(),
                                done = false, doneAt = null, spawnedId = null, createdAt = now()
                            )
                        )
                        tasks.insertSubtasks(
                            tasks.subtasksOf(task.id).map { it.copy(id = 0, taskId = newId, done = false) }
                        )
                        spawned = newId
                    }
                }
                tasks.update(task.copy(done = true, doneAt = now(), spawnedId = spawned))
            } else {
                val spawnedId = task.spawnedId
                if (spawnedId != null && tasks.byId(spawnedId)?.done == false) {
                    tasks.delete(spawnedId)
                }
                tasks.update(task.copy(done = false, doneAt = null, spawnedId = null))
            }
        }
        syncReminders()
    }

    suspend fun setSubtaskDone(id: Long, done: Boolean) = tasks.setSubtaskDone(id, done)

    suspend fun deleteTask(id: Long) {
        tasks.delete(id)
        syncReminders()
    }

    // ------------------------------------------------------------ Habitos

    suspend fun saveHabit(habit: Habit): Long {
        val id = if (habit.id == 0L) {
            habits.insert(habit.copy(position = habits.nextPosition()))
        } else {
            // El orden se cambia aparte (moveHabit): se conserva el guardado.
            val position = habits.byId(habit.id)?.position ?: habit.position
            habits.update(habit.copy(position = position))
            habit.id
        }
        syncReminders()
        CheckIns.refreshIfShowing(context)
        return id
    }

    suspend fun deleteHabit(id: Long) {
        habits.delete(id)
        syncReminders()
        CheckIns.refreshIfShowing(context)
    }

    /** Sube ([delta] = -1) o baja (+1) un habito en la lista. */
    suspend fun moveHabit(id: Long, delta: Int) {
        val list = habits.all().toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to !in list.indices) return
        list.add(to, list.removeAt(from))
        habits.updateAll(list.mapIndexed { i, h -> h.copy(position = i) })
    }

    /**
     * Fija cuantas veces se hizo el habito ese dia (0 = casilla vacia).
     * @param refreshCheckIn si hay una pregunta de check-in en pantalla, ponerla al dia.
     */
    suspend fun setHabitCount(habitId: Long, date: Long, count: Int, refreshCheckIn: Boolean = true) {
        if (count <= 0) habits.deleteCheck(habitId, date) else habits.putCheck(HabitCheck(habitId, date, count))
        syncReminders()
        if (refreshCheckIn) CheckIns.refreshIfShowing(context)
    }

    /** Casilla: si estaba hecho lo vacia; si no, lo da por hecho (llega a la meta). */
    suspend fun toggleHabit(habit: Habit, date: Long) {
        val count = habits.check(habit.id, date)?.count ?: 0
        setHabitCount(habit.id, date, if (HabitStats.isDone(count, habit.target)) 0 else maxOf(1, habit.target))
    }

    /** Contador (+1 vaso de agua), sin pasar de la meta. */
    suspend fun incrementHabit(habit: Habit, date: Long, delta: Int = 1) {
        val count = habits.check(habit.id, date)?.count ?: 0
        setHabitCount(habit.id, date, (count + delta).coerceIn(0, maxOf(1, habit.target)))
    }

    // ------------------------------------------------- Rutina de la manana

    /**
     * Marca (o desmarca) un paso de la rutina ese dia.
     * @param refreshCheckIn si su pregunta esta en pantalla, quitarla.
     */
    suspend fun setRoutineDone(stepId: Long, date: Long, done: Boolean, refreshCheckIn: Boolean = true) {
        if (done) routine.putCheck(RoutineCheck(stepId, date)) else routine.deleteCheck(stepId, date)
        syncReminders()
        if (refreshCheckIn) CheckIns.refreshIfShowing(context)
    }

    suspend fun addRoutineStep(title: String, askMinutes: Int? = null) {
        if (title.isBlank()) return
        routine.insertStep(RoutineStep(title = title.trim(), position = routine.nextPosition(), askMinutes = askMinutes))
        if (askMinutes != null) syncReminders()
    }

    /** La hora a la que JARVIS pregunta por este paso (null = no pregunta). */
    suspend fun setRoutineAskTime(stepId: Long, minutes: Int?) {
        val step = routine.stepById(stepId) ?: return
        routine.updateSteps(listOf(step.copy(askMinutes = minutes)))
        syncReminders()
        CheckIns.refreshIfShowing(context)
    }

    /** Las horas a las que JARVIS pregunta por este habito (vacio = no pregunta). */
    suspend fun setHabitAskTimes(habitId: Long, times: List<Int>) {
        val habit = habits.byId(habitId) ?: return
        val normalized = CheckInLogic.normalize(times)
        habits.update(habit.copy(askTimes = CheckInLogic.format(normalized), askInCheckIns = normalized.isNotEmpty()))
        syncReminders()
        CheckIns.refreshIfShowing(context)
    }

    suspend fun renameRoutineStep(step: RoutineStep, title: String) {
        if (title.isBlank()) return
        // Se relee: la hora pudo cambiar mientras escribias.
        val current = routine.stepById(step.id) ?: return
        routine.updateSteps(listOf(current.copy(title = title.trim())))
    }

    suspend fun deleteRoutineStep(id: Long) {
        routine.deleteStep(id)
        syncReminders()
        CheckIns.refreshIfShowing(context)
    }

    suspend fun moveRoutineStep(id: Long, delta: Int) {
        val list = routine.steps().toMutableList()
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to !in list.indices) return
        list.add(to, list.removeAt(from))
        routine.updateSteps(list.mapIndexed { i, s -> s.copy(position = i) })
    }

    // -------------------------------------------------------------- Notas

    suspend fun saveNote(note: Note): Long =
        if (note.id == 0L) {
            notes.insert(note.copy(createdAt = now(), updatedAt = now()))
        } else {
            notes.update(note.copy(updatedAt = now()))
            note.id
        }

    /** Captura rapida: una nota a la bandeja de entrada. */
    suspend fun quickNote(text: String): Long = saveNote(Note(body = text.trim()))

    /** Todos los datos ahora mismo (para la voz y la IA, fuera de las pantallas). */
    suspend fun snapshot(): AppData = AppData(
        tasks = tasks.all(),
        subtasks = tasks.allSubtasks(),
        habits = habits.all(),
        habitChecks = habits.allChecks(),
        routineSteps = routine.steps(),
        routineChecks = routine.allChecks(),
        notes = notes.all(),
        projects = projects.all()
    )

    suspend fun deleteNote(id: Long) = notes.delete(id)

    // ---------------------------------------------------------- Proyectos

    /** Crea o actualiza un proyecto. Devuelve su id. */
    suspend fun saveProject(project: Project): Long {
        val clean = project.copy(name = project.name.trim(), emoji = project.emoji.trim(), outcome = project.outcome.trim())
        return if (clean.id == 0L) {
            projects.insert(clean.copy(createdAt = now(), position = projects.nextPosition()))
        } else {
            val stored = projects.byId(clean.id)
            projects.update(clean.copy(position = stored?.position ?: clean.position))
            clean.id
        }
    }

    /**
     * Cambia el estado. Al terminarlo, sus notas pasan al Archivo (metodo
     * PARA); si se reactiva, vuelven a Projects.
     */
    suspend fun setProjectStatus(id: Long, status: ProjectStatus) {
        db.withTransaction {
            val project = projects.byId(id) ?: return@withTransaction
            val wasDone = ProjectStatus.of(project.status) == ProjectStatus.DONE
            projects.update(
                project.copy(
                    status = status.name,
                    doneAt = if (status == ProjectStatus.DONE) (project.doneAt ?: now()) else null
                )
            )
            if (status == ProjectStatus.DONE && !wasDone) {
                notes.moveProjectNotes(id, NoteCategory.PROJECT.name, NoteCategory.ARCHIVE.name)
            } else if (status != ProjectStatus.DONE && wasDone) {
                notes.moveProjectNotes(id, NoteCategory.ARCHIVE.name, NoteCategory.PROJECT.name)
            }
        }
    }

    /** Borra el proyecto. Sus tareas y notas NO se borran: quedan sin proyecto. */
    suspend fun deleteProject(id: Long) {
        db.withTransaction {
            tasks.unlinkProject(id)
            notes.unlinkProject(id)
            projects.delete(id)
        }
        syncReminders()
    }

    // --------------------------------------------------- Copia de seguridad

    suspend fun exportData(settings: Settings): BackupData = db.withTransaction {
        BackupData(
            settings = settings,
            tasks = tasks.all(),
            subtasks = tasks.allSubtasks(),
            habits = habits.all(),
            habitChecks = habits.allChecks(),
            routineSteps = routine.steps(),
            routineChecks = routine.allChecks(),
            notes = notes.all(),
            projects = projects.all()
        )
    }

    /** Sustituye TODOS los datos por los de la copia. */
    suspend fun importData(data: BackupData) {
        db.withTransaction {
            // Borrar tareas/habitos/pasos borra en cascada sus pasos y casillas.
            tasks.deleteAll()
            habits.deleteAll()
            routine.deleteAllSteps()
            notes.deleteAll()
            projects.deleteAll()

            tasks.insertAll(data.tasks)
            tasks.insertSubtasks(data.subtasks)
            habits.insertAll(data.habits)
            habits.putChecks(data.habitChecks)
            routine.insertSteps(data.routineSteps)
            routine.putChecks(data.routineChecks)
            notes.insertAll(data.notes)
            projects.insertAll(data.projects)
        }
        syncReminders()
    }
}
