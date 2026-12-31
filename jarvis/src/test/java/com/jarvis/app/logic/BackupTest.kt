package com.jarvis.app.logic

import com.jarvis.app.data.BackupCodec
import com.jarvis.app.data.BackupData
import com.jarvis.app.data.Habit
import com.jarvis.app.data.HabitCheck
import com.jarvis.app.data.Note
import com.jarvis.app.data.Project
import com.jarvis.app.data.RoutineCheck
import com.jarvis.app.data.RoutineStep
import com.jarvis.app.data.Seed
import com.jarvis.app.data.Settings
import com.jarvis.app.data.Subtask
import com.jarvis.app.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** La copia de seguridad debe volver EXACTAMENTE igual tras exportar e importar. */
class BackupTest {

    private val sample = BackupData(
        settings = Settings(
            setupDone = true, userName = "Julian",
            cityName = "Bogotá", cityRegion = "Bogota D.C.", cityCountry = "Colombia",
            cityLat = 4.60971, cityLon = -74.08175, fahrenheit = false,
            alarmEnabled = true, alarmHour = 5, alarmMinute = 15, alarmDays = Days.WEEKDAYS,
            snoozeMinutes = 5, toneSeconds = 30, voiceEnabled = true, speechRate = 1.15f,
            voicePitch = 0.65f, voiceName = "en-gb-x-rjs-local",
            checkInsEnabled = false,
            quickReplies = listOf("Te llamo luego", "Ya voy 🚗"), busyReply = "En reunión hasta las {time}",
            afterBusyReply = "Ya salí, cuéntame", catchUpEnabled = false
        ),
        tasks = listOf(
            Task(
                id = 1, title = "Call the bank", notes = "Ask about \"fees\"\nand limits",
                dueDate = 20773, dueMinutes = 900, location = "the office", firstStep = "Find the number",
                priority = 3, projectId = 3, repeat = "WEEKLY", repeatDays = 5,
                reminderBefore = 30, done = true, doneAt = 1_794_000_000_000, spawnedId = 2, createdAt = 1_793_000_000_000
            ),
            Task(id = 2, title = "Sin fecha ñ 😀")
        ),
        subtasks = listOf(Subtask(id = 7, taskId = 1, title = "Step one", done = true, position = 0)),
        habits = listOf(
            Habit(
                id = 4, name = "Water", emoji = "💧", behavior = "drink a glass", cue = Habit.CUE_STACK,
                timeMinutes = 480, location = "kitchen", anchor = "I wake up", tinyVersion = "one sip",
                days = Days.ALL, target = 8, unit = "glasses", askTimes = "600,780", position = 3, archived = false,
                askInCheckIns = false, aiPrivate = true
            ),
            Habit(id = 5, name = "Reading")
        ),
        habitChecks = listOf(HabitCheck(4, 20773, 3), HabitCheck(5, 20772, 1)),
        routineSteps = listOf(RoutineStep(1, "Make your bed", 0, askMinutes = 320), RoutineStep(2, "Do your push-ups", 1)),
        routineChecks = listOf(RoutineCheck(1, 20773)),
        notes = listOf(
            Note(
                id = 9, title = "Idea", body = "Line 1\nLine 2", takeaway = "Keep it small",
                category = "PROJECT", pinned = true, createdAt = 11, updatedAt = 22, projectId = 3
            )
        ),
        projects = listOf(
            Project(id = 3, name = "Thesis", emoji = "🎓", outcome = "Submitted", deadline = 20800, status = "ACTIVE", createdAt = 1, position = 0),
            Project(id = 4, name = "Trip", status = "DONE", doneAt = 99, position = 1)
        )
    )

    @Test
    fun `export then import returns the same data`() {
        val json = BackupCodec.encode(sample)
        assertEquals(sample, BackupCodec.decode(json))
    }

    @Test
    fun `null values survive the round trip`() {
        val empty = sample.copy(settings = Settings(setupDone = true), tasks = listOf(Task(id = 3, title = "x")))
        val restored = BackupCodec.decode(BackupCodec.encode(empty))
        assertEquals(null, restored.settings.cityLat)
        assertEquals(null, restored.tasks[0].dueDate)
        assertEquals(null, restored.tasks[0].reminderBefore)
        assertEquals(empty, restored)
    }

    @Test
    fun `connector choices are backed up, but not this phone's calendar ids`() {
        val settings = Settings(
            setupDone = true, calendarEnabled = true, calendarHidden = setOf(4L, 9L), calendarTarget = 12,
            aiShareCalendar = false, inboxEnabled = true, inboxOn = setOf("com.bancolombia.app"),
            inboxOff = setOf("com.instagram.android"), inboxKeepDays = 7, aiShareInbox = true
        )
        val restored = BackupCodec.decode(BackupCodec.encode(sample.copy(settings = settings))).settings
        assertEquals(settings.copy(calendarHidden = emptySet(), calendarTarget = -1), restored)
    }

    @Test
    fun `old backups get check-in times like the database update`() {
        val json = org.json.JSONObject(BackupCodec.encode(sample))
        val habits = json.getJSONArray("habits")
        for (i in 0 until habits.length()) habits.getJSONObject(i).remove("askTimes")
        // La v0.8 guardaba el recordatorio aparte.
        habits.getJSONObject(0).put("reminderMinutes", 480)
        val restored = BackupCodec.decode(json.toString()).habits
        assertEquals(listOf("480", "1260"), restored.map { it.askTimes })
        assertTrue(restored.all { it.reminderMinutes == null && it.askInCheckIns })
    }

    @Test
    fun `old backups get the default quick replies`() {
        val json = org.json.JSONObject(BackupCodec.encode(sample))
        val settings = json.getJSONObject("settings")
        for (key in listOf("quickReplies", "busyReply", "afterBusyReply", "catchUpEnabled")) settings.remove(key)
        val restored = BackupCodec.decode(json.toString()).settings
        assertEquals(QuickReplies.DEFAULTS, restored.quickReplies)
        assertEquals(QuickReplies.DEFAULT_BUSY, restored.busyReply)
        assertEquals(QuickReplies.DEFAULT_AFTER, restored.afterBusyReply)
        assertTrue(restored.catchUpEnabled)
    }

    @Test
    fun `imported settings always skip the welcome screen`() {
        val json = BackupCodec.encode(sample.copy(settings = Settings(setupDone = false)))
        assertTrue(BackupCodec.decode(json).settings.setupDone)
    }

    @Test
    fun `old backups without projects convert task project texts`() {
        val v1 = """
            {"format":"jarvis-backup","version":1,"settings":{},
             "tasks":[{"id":1,"title":"Pay rent","project":"Home"},{"id":2,"title":"Fix door","project":"home"},
                      {"id":3,"title":"Free"}],
             "subtasks":[],"habits":[],"habitChecks":[],"routineSteps":[],"routineChecks":[],"notes":[]}
        """.trimIndent()
        val data = BackupCodec.decode(v1)
        assertEquals(listOf("Home"), data.projects.map { it.name })
        assertEquals(listOf(1L, 1L, null), data.tasks.map { it.projectId })
        assertTrue(data.tasks.all { it.project.isEmpty() })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `random text is rejected`() {
        BackupCodec.decode("hello world")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `other json files are rejected`() {
        BackupCodec.decode("""{"format":"something-else","version":1}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun `backups from a newer version are rejected`() {
        BackupCodec.decode("""{"format":"jarvis-backup","version":99}""")
    }

    @Test
    fun `seed data matches the spreadsheet`() {
        assertEquals(
            listOf(
                "Reading", "Go to Sleep early", "Diary", "Water", "Skincare",
                "Stop Watching Porn", "Social Media Limit", "Clean my Room", "Good Diet", "Night gratitude"
            ),
            Seed.HABITS.map { it.name }
        )
        assertEquals(4, Seed.ROUTINE.size)
    }
}
