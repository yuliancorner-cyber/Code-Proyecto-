package com.jarvis.app.capture

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.jarvis.app.MainActivity
import com.jarvis.app.R
import com.jarvis.app.data.AppData
import com.jarvis.app.data.AppGraph
import com.jarvis.app.logic.DaySummary
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Widget de la pantalla de inicio: el % del dia, la proxima tarea y tres
 * botones (+ Task, + Note, Talk) que abren la ventana de captura.
 *
 * Se agrega manteniendo pulsado el fondo de pantalla › Widgets › JARVIS.
 */
class CaptureWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Refresher.ensureStarted(context)
        AppGraph.scope.launch { refresh(context, AppGraph.data.value) }
    }

    override fun onEnabled(context: Context) {
        Refresher.ensureStarted(context)
    }

    /** Mantiene el widget al dia mientras la app esta viva (cambios en tareas, habitos...). */
    object Refresher {
        private var job: Job? = null

        @OptIn(FlowPreview::class)
        @Synchronized
        fun ensureStarted(context: Context) {
            if (job?.isActive == true) return
            val app = context.applicationContext
            job = AppGraph.scope.launch {
                AppGraph.data.filterNotNull().debounce(400).collect { refresh(app, it) }
            }
        }

        /** Solo si hay algun widget puesto (al abrir la app). */
        fun startIfPlaced(context: Context) {
            if (ids(context).isNotEmpty()) ensureStarted(context)
        }
    }

    companion object {
        fun ids(context: Context): IntArray =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, CaptureWidget::class.java))

        /** Vuelve a dibujar todos los widgets con los datos de [data] (o de la base de datos). */
        suspend fun refresh(context: Context, data: AppData?) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val snapshot = data ?: load()
            val views = views(context, snapshot, LocalDate.now())
            // De a una actualizacion a la vez; y si el sistema falla, que no se cierre la app.
            synchronized(lock) {
                try {
                    AppWidgetManager.getInstance(context).updateAppWidget(ids, views)
                } catch (e: RuntimeException) {
                    // Se vuelve a intentar con el proximo cambio.
                }
            }
        }

        private val lock = Any()

        fun views(context: Context, data: AppData, today: LocalDate): RemoteViews {
            val progress = DaySummary.progress(data, today)
            val next = DaySummary.pendingTasks(data, today).firstOrNull()
            return RemoteViews(context.packageName, R.layout.widget_capture).apply {
                setTextViewText(R.id.widget_progress, "Today ${progress.percent}%")
                setTextViewText(
                    R.id.widget_next,
                    if (next != null) "Next: ${next.title}" else "Nothing pending today"
                )
                setOnClickPendingIntent(R.id.widget_header, openApp(context))
                setOnClickPendingIntent(R.id.widget_add_task, capture(context, CaptureActivity.MODE_TASK, 1))
                setOnClickPendingIntent(R.id.widget_add_note, capture(context, CaptureActivity.MODE_NOTE, 2))
                setOnClickPendingIntent(R.id.widget_talk, capture(context, CaptureActivity.MODE_VOICE, 3))
            }
        }

        private suspend fun load(): AppData {
            val repo = AppGraph.repo
            return AppData(
                tasks = repo.tasks.all(),
                habits = repo.habits.all(),
                habitChecks = repo.habits.allChecks(),
                routineSteps = repo.routine.steps(),
                routineChecks = repo.routine.allChecks()
            )
        }

        private fun capture(context: Context, mode: String, request: Int): PendingIntent =
            PendingIntent.getActivity(
                context, 200 + request, CaptureActivity.intent(context, mode),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

        private fun openApp(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context, 210,
                android.content.Intent(context, MainActivity::class.java)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
    }
}
