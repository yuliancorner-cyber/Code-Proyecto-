package com.jarvis.app.logic

import com.jarvis.app.data.AppData
import com.jarvis.app.data.Habit
import com.jarvis.app.data.Task
import java.time.LocalDate
import java.time.ZoneId

/**
 * El dia de hoy en numeros, a partir de todos los datos: lo usan la pantalla
 * de inicio, el widget y la voz ("¿como voy con mis habitos?").
 */
object DaySummary {

    fun pendingTasks(data: AppData, today: LocalDate): List<Task> = TaskLists.pendingToday(data.tasks, today)

    /** Habitos que tocan hoy (o que se marcaron aunque no tocaran). */
    fun habitsToday(data: AppData, today: LocalDate): List<Habit> {
        val index = CheckIndex(data.habitChecks)
        val day = today.toEpochDay()
        return data.habits.filter {
            !it.archived && (HabitStats.isScheduled(it.days, today) || index.count(it.id, day) > 0)
        }
    }

    fun progress(data: AppData, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): DayProgress {
        val day = today.toEpochDay()
        val index = CheckIndex(data.habitChecks)
        val habits = habitsToday(data, today)
        val stepIds = data.routineSteps.map { it.id }.toSet()
        val routineDone = data.routineChecks.count { it.date == day && it.stepId in stepIds }
        val pending = pendingTasks(data, today)
        val doneToday = TaskLists.doneToday(data.tasks, today, zone)
        return DayProgress(
            routineDone = routineDone,
            routineTotal = data.routineSteps.size,
            tasksDone = doneToday.size,
            tasksTotal = pending.size + doneToday.size,
            habitsDone = habits.count { index.isDone(it, day) },
            habitsTotal = habits.size
        )
    }

    /**
     * "You've done 4 of 10 habits today. Still to do: Diary, Water and Skincare."
     * (en ingles, que es el idioma de la app).
     */
    fun habitsSentence(data: AppData, today: LocalDate): String {
        val day = today.toEpochDay()
        val index = CheckIndex(data.habitChecks)
        val habits = habitsToday(data, today)
        if (habits.isEmpty()) return "You have no habits scheduled for today."
        val done = habits.count { index.isDone(it, day) }
        if (done == habits.size) return "All ${habits.size} habits are done today. Great work."
        val left = habits.filter { !index.isDone(it, day) }.map { it.name.trim() }
        val list = BriefingBuilder.joinList(left.take(5)) + if (left.size > 5) ", and ${left.size - 5} more" else ""
        return "You've done $done of ${habits.size} habits today. Still to do: $list."
    }
}
