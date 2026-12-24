package com.jarvis.app.reminders

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.jarvis.app.R
import com.jarvis.app.data.AppGraph
import com.jarvis.app.data.Habit
import com.jarvis.app.data.RoutineStep
import com.jarvis.app.logic.CheckInLogic
import com.jarvis.app.logic.CheckInLogic.Item
import com.jarvis.app.logic.CheckIndex
import com.jarvis.app.logic.HabitStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

/**
 * Los check-ins: cada habito y cada paso de la rutina tiene SU hora (o varias,
 * el agua). A esa hora llega una notificacion que pregunta solo por el, y
 * respondes con los botones sin abrir la app:
 *
 *  - Casilla normal:  "Yes" (hecho) · "Not today" (no se vuelve a preguntar hoy)
 *                     · "Later" (se pregunta otra vez en una hora).
 *  - Contador (agua): "+1" · "All 8" · "Later".
 *
 * Cada pregunta es una notificacion aparte (con su "tag"), asi que una no
 * borra a otra: si no respondes, se queda en la cortina hasta que lo hagas.
 * Las horas las programa ReminderScheduler; "Check in now" (Ajustes)
 * pregunta por todo lo que ya paso su hora y sigue pendiente.
 */
object CheckIns {
    const val ACTION_YES = "com.jarvis.app.action.CHECKIN_YES"
    const val ACTION_NO = "com.jarvis.app.action.CHECKIN_NO"
    const val ACTION_LATER = "com.jarvis.app.action.CHECKIN_LATER"
    const val ACTION_PLUS = "com.jarvis.app.action.CHECKIN_PLUS"
    const val ACTION_FILL = "com.jarvis.app.action.CHECKIN_FILL"

    private const val PREFS = "checkins"
    private const val KEY_SKIPPED = "skipped"
    private const val KEY_SKIPPED_DAY = "skippedDay"
    private const val SUMMARY_TIMEOUT_MS = 15_000L

    // Evita que dos respuestas seguidas se pisen.
    private val mutex = Mutex()

    /**
     * Llego la hora de un habito o de un paso (o el "Later"): pregunta por el
     * si sigue pendiente y los check-ins estan encendidos.
     * @return true si se mostro la pregunta.
     */
    suspend fun ask(context: Context, kind: String, id: Long): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val settings = AppGraph.settings.value
            if (!settings.checkInsEnabled || !settings.setupDone) return@withLock false
            val today = LocalDate.now()
            val state = load(context, today)
            val item = state.item(kind, id) ?: return@withLock false
            if (!state.canAsk(item)) return@withLock false
            // Se quita la anterior (si quedo sin responder) para que esta vuelva a sonar.
            cancel(context, item.key)
            post(context, state, item, silent = false)
        }
    }

    /**
     * "Check in now": pregunta por todo lo pendiente cuya hora ya llego hoy.
     * Funciona aunque los check-ins esten apagados (lo pediste tu).
     * @return cuantas preguntas se mostraron.
     */
    suspend fun askNow(context: Context): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val today = LocalDate.now()
            val state = load(context, today)
            val pending = CheckInLogic.pending(
                state.habits, state.steps, state.index, state.doneSteps, today, nowMinutes(), state.skipped
            )
            var shown = 0
            pending.forEachIndexed { i, item ->
                cancel(context, item.key)
                // Solo suena la primera; las demas llegan en silencio.
                if (post(context, state, item, silent = i > 0)) shown++
            }
            shown
        }
    }

    /** Lo siguiente que se preguntara hoy: su nombre y su hora (minutos), o null. */
    suspend fun next(context: Context): Pair<String, Int>? = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        val state = load(context, today)
        CheckInLogic.upcoming(state.habits, state.steps, state.index, state.doneSteps, today, nowMinutes(), state.skipped)
            ?.let { (item, minutes) -> name(item) to minutes }
    }

    /** Lo que respondiste con "Not today" hoy ("habit:4", "routine:2"). */
    fun skippedToday(context: Context): Set<String> = skipped(context, LocalDate.now().toEpochDay())

    /** Responde a un boton de la notificacion. */
    suspend fun handle(context: Context, intent: Intent) = withContext(Dispatchers.IO) {
        mutex.withLock {
            // La direccion tiene la forma jarvis://checkin/<habit|routine>/<id>/<dia>
            val segments = intent.data?.pathSegments ?: return@withLock
            val kind = segments.getOrNull(0) ?: return@withLock
            val id = segments.getOrNull(1)?.toLongOrNull() ?: return@withLock
            val epochDay = segments.getOrNull(2)?.toLongOrNull() ?: return@withLock
            val day = LocalDate.ofEpochDay(epochDay)
            val repo = AppGraph.repo
            val key = if (kind == CheckInLogic.KIND_ROUTINE) CheckInLogic.stepKey(id) else CheckInLogic.habitKey(id)

            when (intent.action) {
                ACTION_NO -> {
                    addSkipped(context, epochDay, key)
                    cancel(context, key)
                    ReminderScheduler.sync(context)
                    return@withLock
                }
                ACTION_LATER -> {
                    cancel(context, key)
                    ReminderScheduler.later(context, kind, id, CheckInLogic.LATER_MINUTES)
                    return@withLock
                }
            }

            when (kind) {
                CheckInLogic.KIND_HABIT -> {
                    val habit = repo.habits.byId(id) ?: return@withLock cancel(context, key)
                    val count = repo.habits.check(id, epochDay)?.count ?: 0
                    val target = maxOf(1, habit.target)
                    val newCount = if (intent.action == ACTION_PLUS) (count + 1).coerceAtMost(target) else target
                    repo.setHabitCount(id, epochDay, newCount, refreshCheckIn = false)
                    val state = load(context, day)
                    if (newCount < target) {
                        // Contador a medias: la misma pregunta, con la cuenta nueva y sin sonar.
                        post(context, state, Item.OfHabit(habit), silent = true)
                    } else {
                        val scheduled = state.habits.filter { !it.archived && HabitStats.isScheduled(it.days, day) }
                        val done = scheduled.count { state.index.isDone(it, epochDay) }
                        summary(context, key, CheckInLogic.habitSummary(habit, done, scheduled.size), routine = false)
                    }
                }
                CheckInLogic.KIND_ROUTINE -> {
                    if (repo.routine.stepById(id) == null) return@withLock cancel(context, key)
                    repo.setRoutineDone(id, epochDay, true, refreshCheckIn = false)
                    val state = load(context, day)
                    summary(context, key, CheckInLogic.routineSummary(state.doneSteps.size, state.steps.size), routine = true)
                }
            }
        }
    }

    /**
     * Pone al dia las preguntas en pantalla (p. ej. marcaste ese habito desde
     * la app, o le quitaste la hora): las que ya no tocan se quitan.
     */
    suspend fun refreshIfShowing(context: Context) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val showing = showing(context)
            if (showing.isEmpty()) return@withLock
            val state = load(context, LocalDate.now())
            for (key in showing) {
                val kind = key.substringBefore(':')
                val id = key.substringAfter(':').toLongOrNull() ?: continue
                val item = state.item(kind, id)
                if (item == null || !state.canAsk(item)) {
                    cancel(context, key)
                } else {
                    post(context, state, item, silent = true)
                }
            }
        }
    }

    // ------------------------------------------------------------ Estado

    /** Todo lo que hace falta para decidir y redactar, leido una vez. */
    private class State(
        val day: LocalDate,
        val habits: List<Habit>,
        val steps: List<RoutineStep>,
        val index: CheckIndex,
        val doneSteps: Set<Long>,
        val skipped: Set<String>
    ) {
        fun item(kind: String, id: Long): Item? = when (kind) {
            CheckInLogic.KIND_HABIT -> habits.firstOrNull { it.id == id }?.let { Item.OfHabit(it) }
            CheckInLogic.KIND_ROUTINE -> steps.firstOrNull { it.id == id }?.let { Item.OfStep(it) }
            else -> null
        }

        fun canAsk(item: Item): Boolean = when (item) {
            is Item.OfHabit -> CheckInLogic.canAsk(item.habit, index, day, skipped)
            is Item.OfStep -> CheckInLogic.canAsk(item.step, doneSteps, skipped)
        }
    }

    private suspend fun load(context: Context, day: LocalDate): State {
        val repo = AppGraph.repo
        val epochDay = day.toEpochDay()
        return State(
            day = day,
            habits = repo.habits.all(),
            steps = repo.routine.steps(),
            index = CheckIndex(repo.habits.allChecks()),
            doneSteps = repo.routine.allChecks().filter { it.date == epochDay }.map { it.stepId }.toSet(),
            skipped = skipped(context, epochDay)
        )
    }

    private fun nowMinutes(): Int = LocalTime.now().let { it.hour * 60 + it.minute }

    private fun name(item: Item): String = when (item) {
        is Item.OfHabit -> CheckInLogic.title(item.habit)
        is Item.OfStep -> item.step.title.trim()
    }

    // ------------------------------------------------------------ Mostrar

    /** Muestra (o actualiza) la pregunta de [item]. */
    private fun post(context: Context, state: State, item: Item, silent: Boolean): Boolean {
        if (!Notifications.enabled(context)) return false
        val is24 = DateFormat.is24HourFormat(context)
        val epochDay = state.day.toEpochDay()
        val builder = when (item) {
            is Item.OfHabit -> {
                val habit = item.habit
                val count = state.index.count(habit.id, epochDay)
                val missed = HabitStats.missedLastTime(habit.days, state.index.doneDays(habit), state.day)
                val question = CheckInLogic.question(habit, count)
                val hint = CheckInLogic.hint(habit, missed, is24)
                val b = baseBuilder(context, routine = false)
                    .setContentTitle(CheckInLogic.title(habit))
                    .setContentText(question)
                    .setSubText("Habit check-in")
                    .setStyle(NotificationCompat.BigTextStyle().bigText(if (hint != null) "$question\n$hint" else question))
                if (CheckInLogic.isCounter(habit)) {
                    b.addAction(0, "+1", action(context, ACTION_PLUS, CheckInLogic.KIND_HABIT, habit.id, epochDay))
                    b.addAction(0, "All ${habit.target}", action(context, ACTION_FILL, CheckInLogic.KIND_HABIT, habit.id, epochDay))
                } else {
                    b.addAction(0, "Yes", action(context, ACTION_YES, CheckInLogic.KIND_HABIT, habit.id, epochDay))
                    b.addAction(0, "Not today", action(context, ACTION_NO, CheckInLogic.KIND_HABIT, habit.id, epochDay))
                }
                b.addAction(0, "Later", action(context, ACTION_LATER, CheckInLogic.KIND_HABIT, habit.id, epochDay))
            }
            is Item.OfStep -> {
                val step = item.step
                baseBuilder(context, routine = true)
                    .setContentTitle(step.title.trim())
                    .setContentText(CheckInLogic.question(step))
                    .setSubText("Morning routine · ${state.doneSteps.size} of ${state.steps.size} done")
                    .addAction(0, "Yes", action(context, ACTION_YES, CheckInLogic.KIND_ROUTINE, step.id, epochDay))
                    .addAction(0, "Not today", action(context, ACTION_NO, CheckInLogic.KIND_ROUTINE, step.id, epochDay))
                    .addAction(0, "Later", action(context, ACTION_LATER, CheckInLogic.KIND_ROUTINE, step.id, epochDay))
            }
        }
        if (silent) builder.setSilent(true)
        return notify(context, item.key, builder.build())
    }

    /** "Got it · 6 of 10 habits done today": se ve un momento y se va solo. */
    private fun summary(context: Context, key: String, text: Pair<String, String>, routine: Boolean) {
        if (!Notifications.enabled(context)) return
        val n = baseBuilder(context, routine)
            .setContentTitle(text.first)
            .setContentText(text.second)
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(SUMMARY_TIMEOUT_MS)
            .build()
        notify(context, key, n)
    }

    private fun notify(context: Context, key: String, notification: Notification): Boolean =
        try {
            NotificationManagerCompat.from(context).notify(key, Notifications.ID_CHECKIN, notification)
            true
        } catch (e: SecurityException) {
            // Sin permiso de notificaciones.
            false
        }

    private fun cancel(context: Context, key: String) {
        NotificationManagerCompat.from(context).cancel(key, Notifications.ID_CHECKIN)
    }

    private fun baseBuilder(context: Context, routine: Boolean): NotificationCompat.Builder {
        // Lo que se ve con el celular bloqueado si ocultas el contenido sensible:
        // nunca el nombre del habito.
        val public = NotificationCompat.Builder(context, Notifications.CHANNEL_CHECKINS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(Notifications.ACCENT)
            .setContentTitle(if (routine) "Morning routine" else "Habit check-in")
            .setContentText("JARVIS has a question for you")
            .build()
        return NotificationCompat.Builder(context, Notifications.CHANNEL_CHECKINS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(Notifications.ACCENT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            // Al poner al dia la cuenta (agua) no vuelve a sonar.
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .setContentIntent(Notifications.openApp(context))
    }

    private fun action(context: Context, action: String, kind: String, id: Long, day: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, CheckInReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("jarvis://checkin/$kind/$id/$day")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    /** Las preguntas (con botones) que estan en la cortina ahora: sus claves. */
    private fun showing(context: Context): List<String> =
        try {
            context.getSystemService(NotificationManager::class.java).activeNotifications
                .filter { it.id == Notifications.ID_CHECKIN && it.tag != null && !it.notification.actions.isNullOrEmpty() }
                .map { it.tag }
        } catch (e: Exception) {
            emptyList()
        }

    // ------------------------------------------------- "Not today" del dia
    //
    // Se guarda en un archivo pequeno (SharedPreferences) porque cada boton
    // llega por separado, quiza con la app cerrada.

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun skipped(context: Context, day: Long): Set<String> {
        val p = prefs(context)
        if (p.getLong(KEY_SKIPPED_DAY, -1) != day) return emptySet()
        return p.getStringSet(KEY_SKIPPED, emptySet()).orEmpty().toSet()
    }

    private fun addSkipped(context: Context, day: Long, key: String) {
        prefs(context).edit()
            .putStringSet(KEY_SKIPPED, skipped(context, day) + key)
            .putLong(KEY_SKIPPED_DAY, day)
            .apply()
    }
}

/** Recibe los botones de la notificacion de check-in. */
class CheckInReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // goAsync: pide a Android unos segundos extra para guardar la respuesta.
        val pending = goAsync()
        AppGraph.scope.launch {
            try {
                CheckIns.handle(context, intent)
            } finally {
                pending.finish()
            }
        }
    }
}
