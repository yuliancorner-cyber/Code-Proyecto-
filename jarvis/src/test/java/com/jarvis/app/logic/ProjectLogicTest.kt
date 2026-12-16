package com.jarvis.app.logic

import com.jarvis.app.data.Project
import com.jarvis.app.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

/** Avance, fechas limite, orden y resumen de los proyectos. */
class ProjectLogicTest {

    private val today = LocalDate.of(2026, 12, 16)
    private val day = today.toEpochDay()

    private val thesis = Project(id = 1, name = "Thesis", emoji = "🎓", deadline = day + 2)
    private val tasks = listOf(
        Task(id = 1, title = "Outline", projectId = 1, done = true),
        Task(id = 2, title = "Write chapter 1", projectId = 1, dueDate = day + 1),
        Task(id = 3, title = "Read papers", projectId = 1, dueDate = day, priority = 3),
        Task(id = 4, title = "Weekly meeting", projectId = 1, repeat = "WEEKLY", done = true),
        Task(id = 5, title = "Other", projectId = 2)
    )

    @Test
    fun `progress ignores repeating tasks and other projects`() {
        val p = ProjectLogic.progress(tasks, 1)
        assertEquals(1, p.done)
        assertEquals(3, p.total)
        assertEquals(33, p.percent)
        assertEquals(ProjectProgress(0, 0), ProjectLogic.progress(tasks, 99))
        assertEquals(0, ProjectProgress(0, 0).percent)
        assertEquals(0f, ProjectProgress(0, 0).fraction)
    }

    @Test
    fun `next action is the earliest pending task`() {
        assertEquals("Read papers", ProjectLogic.nextAction(tasks, 1)?.title)
        assertNull(ProjectLogic.nextAction(tasks.map { it.copy(done = true) }, 1))
    }

    @Test
    fun `deadline labels`() {
        fun label(offset: Long?) = ProjectLogic.deadlineLabel(thesis.copy(deadline = offset?.let { day + it }), today)
        assertNull(label(null))
        assertEquals("Due today", label(0))
        assertEquals("Due tomorrow", label(1))
        assertEquals("Due in 5 days", label(5))
        assertEquals("Due in 14 days", label(14))
        assertEquals("Due Mon, Jan 4", label(19))
        assertEquals("Overdue by 1 day", label(-1))
        assertEquals("Overdue by 3 days", label(-3))
    }

    @Test
    fun `overdue only while not done`() {
        val late = thesis.copy(deadline = day - 1)
        assertTrue(ProjectLogic.isOverdue(late, today))
        assertFalse(ProjectLogic.isOverdue(late.copy(status = "DONE"), today))
        assertFalse(ProjectLogic.isOverdue(thesis, today))
        assertFalse(ProjectLogic.isOverdue(thesis.copy(deadline = null), today))
    }

    @Test
    fun `projects sort active by deadline, then paused, then done`() {
        val list = listOf(
            Project(id = 1, name = "No date", position = 0),
            Project(id = 2, name = "Soon", deadline = day + 1, position = 1),
            Project(id = 3, name = "Later", deadline = day + 9, position = 2),
            Project(id = 4, name = "Paused", status = "PAUSED"),
            Project(id = 5, name = "Old done", status = "DONE", doneAt = 10),
            Project(id = 6, name = "New done", status = "DONE", doneAt = 20)
        )
        assertEquals(
            listOf("Soon", "Later", "No date", "Paused", "New done", "Old done"),
            ProjectLogic.sorted(list).map { it.name }
        )
    }

    @Test
    fun `briefing mentions active projects due within three days`() {
        val list = listOf(
            thesis,
            Project(id = 2, name = "Trip", deadline = day + 4),
            Project(id = 3, name = "Late", deadline = day - 1),
            Project(id = 4, name = "Paused", deadline = day, status = "PAUSED"),
            Project(id = 5, name = "No date")
        )
        val result = ProjectLogic.forBriefing(list, tasks, today)
        assertEquals(listOf("Late", "Thesis"), result.map { it.name })
        assertEquals(BriefingProject("Thesis", 2, 33), result[1])
    }

    @Test
    fun `briefing sentences for projects`() {
        val input = BriefingInput(
            name = "Julian", now = LocalDateTime.of(2026, 12, 16, 5, 15), city = null, weather = null,
            fahrenheit = false, routine = emptyList(), tasks = emptyList(), overdue = 0, habits = 0,
            projects = listOf(
                BriefingProject("Thesis", 2, 60),
                BriefingProject("Trip", 0, 100),
                BriefingProject("Move", -2, 10)
            )
        )
        val lines = BriefingBuilder.build(input).lines
        assertTrue(lines.contains("Your project Thesis is due in 2 days, and it's 60 percent done."))
        assertTrue(lines.contains("Your project Trip is due today, and it's 100 percent done."))
        assertFalse("only two projects are spoken", lines.any { it.contains("Move") })
    }

    @Test
    fun `status names and titles`() {
        assertEquals(ProjectStatus.PAUSED, ProjectStatus.of("PAUSED"))
        assertEquals(ProjectStatus.ACTIVE, ProjectStatus.of("???"))
        assertEquals("🎓 Thesis", ProjectLogic.title(thesis))
        assertEquals("Trip", ProjectLogic.title(Project(name = " Trip ")))
    }

    @Test
    fun `legacy text projects become real projects`() {
        val old = listOf(
            Task(id = 7, title = "a", project = "Finances"),
            Task(id = 3, title = "b", project = " finances "),
            Task(id = 9, title = "c", project = "University"),
            Task(id = 10, title = "d")
        )
        val (projects, linked) = ProjectLogic.fromLegacy(old, nextId = 1, createdAt = 5)
        // El primero (por id) decide como se escribe el nombre.
        assertEquals(listOf("finances", "University"), projects.map { it.name })
        assertEquals(listOf(1L, 2L), projects.map { it.id })
        assertEquals(listOf(1L, 1L, 2L, null), linked.map { it.projectId })
        assertTrue(linked.all { it.project.isEmpty() })
    }
}
