package com.jarvis.app.logic

import com.jarvis.app.data.Project
import com.jarvis.app.data.Task
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Estado de un proyecto. Se guarda por nombre ("ACTIVE"). */
enum class ProjectStatus(val label: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    DONE("Done");

    companion object {
        fun of(name: String): ProjectStatus = entries.firstOrNull { it.name == name } ?: ACTIVE
    }
}

/** Avance de un proyecto: tareas hechas de las que tiene. */
data class ProjectProgress(val done: Int, val total: Int) {
    val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
    val percent: Int get() = if (total == 0) 0 else done * 100 / total
}

/** Lo que dice el resumen de la manana sobre un proyecto con fecha cercana. */
data class BriefingProject(val name: String, val daysLeft: Long, val percent: Int)

/** Reglas de los proyectos. Logica pura, probada con tests. */
object ProjectLogic {

    /** Los proyectos que vencen en estos dias (o ya vencieron) salen en el resumen. */
    const val BRIEFING_DAYS = 3

    fun tasksOf(tasks: List<Task>, projectId: Long): List<Task> = tasks.filter { it.projectId == projectId }

    /**
     * Avance = tareas hechas / tareas totales del proyecto. Las tareas que se
     * repiten no cuentan: cada vez que completas una nace otra, y la barra no
     * llegaria nunca al 100 %.
     */
    fun progress(tasks: List<Task>, projectId: Long): ProjectProgress {
        val own = tasksOf(tasks, projectId).filter { Repeat.of(it.repeat) == Repeat.NONE }
        return ProjectProgress(own.count { it.done }, own.size)
    }

    /** La proxima accion: la primera tarea pendiente (por fecha, hora y prioridad). */
    fun nextAction(tasks: List<Task>, projectId: Long): Task? =
        tasksOf(tasks, projectId).filter { !it.done }.sortedWith(TaskLists.ORDER).firstOrNull()

    /** Dias que faltan hasta la fecha limite (negativo si ya paso), o null sin fecha. */
    fun daysLeft(project: Project, today: LocalDate): Long? =
        project.deadline?.let { ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(it)) }

    /** "Due today", "Due in 5 days", "Overdue by 2 days"... o null sin fecha. */
    fun deadlineLabel(project: Project, today: LocalDate): String? {
        val days = daysLeft(project, today) ?: return null
        return when {
            days < -1 -> "Overdue by ${-days} days"
            days == -1L -> "Overdue by 1 day"
            days == 0L -> "Due today"
            days == 1L -> "Due tomorrow"
            days <= 14 -> "Due in $days days"
            else -> "Due ${Formats.relativeDate(LocalDate.ofEpochDay(project.deadline!!), today)}"
        }
    }

    fun isOverdue(project: Project, today: LocalDate): Boolean {
        val days = daysLeft(project, today) ?: return false
        return days < 0 && ProjectStatus.of(project.status) != ProjectStatus.DONE
    }

    /**
     * Orden de la lista: activos (los de fecha mas cercana primero, sin fecha
     * al final), luego en pausa, y al final los terminados (el mas reciente primero).
     */
    fun sorted(projects: List<Project>): List<Project> {
        val active = projects.filter { ProjectStatus.of(it.status) == ProjectStatus.ACTIVE }
            .sortedWith(compareBy<Project>({ it.deadline ?: Long.MAX_VALUE }, { it.position }, { it.id }))
        val paused = projects.filter { ProjectStatus.of(it.status) == ProjectStatus.PAUSED }
            .sortedWith(compareBy<Project>({ it.position }, { it.id }))
        val done = projects.filter { ProjectStatus.of(it.status) == ProjectStatus.DONE }
            .sortedByDescending { it.doneAt ?: 0 }
        return active + paused + done
    }

    /** Proyectos activos que vencen en [BRIEFING_DAYS] dias o ya vencieron, para el resumen. */
    fun forBriefing(projects: List<Project>, tasks: List<Task>, today: LocalDate): List<BriefingProject> =
        projects
            .filter { ProjectStatus.of(it.status) == ProjectStatus.ACTIVE }
            .mapNotNull { p ->
                val days = daysLeft(p, today) ?: return@mapNotNull null
                if (days > BRIEFING_DAYS) return@mapNotNull null
                BriefingProject(p.name.trim(), days, progress(tasks, p.id).percent)
            }
            .sortedBy { it.daysLeft }

    /** "🎓 Thesis" */
    fun title(project: Project): String =
        listOf(project.emoji.trim(), project.name.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    /**
     * Convierte los proyectos escritos como texto en las tareas (version 0.1/0.2)
     * en proyectos de verdad. Se usa al importar copias de seguridad antiguas
     * (la base de datos lo hace con su propia migracion).
     *
     * @param nextId primer id libre para los proyectos nuevos.
     * @return los proyectos creados y las tareas ya enlazadas (con el texto vacio).
     */
    fun fromLegacy(tasks: List<Task>, nextId: Long, createdAt: Long): Pair<List<Project>, List<Task>> {
        val byKey = linkedMapOf<String, Project>()
        var id = nextId
        for (task in tasks.sortedBy { it.id }) {
            val name = task.project.trim()
            if (name.isEmpty()) continue
            byKey.getOrPut(name.lowercase()) {
                Project(id = id, name = name, createdAt = createdAt, position = id.toInt()).also { id++ }
            }
        }
        val linked = tasks.map { task ->
            val name = task.project.trim()
            if (name.isEmpty()) task else task.copy(project = "", projectId = byKey.getValue(name.lowercase()).id)
        }
        return byKey.values.toList() to linked
    }
}
