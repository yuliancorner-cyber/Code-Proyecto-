package com.jarvis.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * La base de datos de JARVIS: el archivo "jarvis.db" en el almacenamiento
 * privado del celular. Solo se borra si desinstalas la app o borras sus datos.
 *
 * Versiones:
 *  1 - primera version.
 *  2 - columna "askInCheckIns" en habits (preguntas del dia).
 *  3 - tabla "projects"; columnas "projectId" en tasks y notes; "aiPrivate"
 *      en habits. Los proyectos escritos como texto en las tareas se
 *      convierten en proyectos de verdad.
 *  4 - cada habito tiene sus propias horas de pregunta ("askTimes") y cada
 *      paso de la rutina la suya ("askMinutes"). Reemplaza las rondas fijas
 *      del dia y el recordatorio de cada habito.
 *
 * Cada vez que cambian las tablas se sube [version] y se escribe una
 * "migracion" que pasa los datos de la version vieja a la nueva sin perder
 * nada. Hay una prueba (MigrationTest) que lo comprueba con datos reales.
 */
@Database(
    entities = [
        Task::class, Subtask::class,
        Habit::class, HabitCheck::class,
        RoutineStep::class, RoutineCheck::class,
        Note::class, Project::class
    ],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDao
    abstract fun habitDao(): HabitDao
    abstract fun routineDao(): RoutineDao
    abstract fun noteDao(): NoteDao
    abstract fun projectDao(): ProjectDao

    companion object {
        const val NAME = "jarvis.db"

        /** Abre (o crea) la base de datos. AppGraph la crea una sola vez y la comparte. */
        fun create(context: Context, name: String = NAME): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, name)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .addCallback(SeedCallback)
                .build()

        /** De la 1 a la 2: los habitos que ya tenias quedan con las preguntas activadas. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `askInCheckIns` INTEGER NOT NULL DEFAULT 1")
            }
        }

        /**
         * De la 2 a la 3: proyectos. Cada texto distinto que habia en el campo
         * "project" de las tareas (sin importar mayusculas) pasa a ser un
         * proyecto activo, y sus tareas quedan enlazadas a el.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `projects` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `emoji` TEXT NOT NULL, `outcome` TEXT NOT NULL, `deadline` INTEGER, " +
                        "`status` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `doneAt` INTEGER, `position` INTEGER NOT NULL)"
                )
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `projectId` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tasks_projectId` ON `tasks` (`projectId`)")
                db.execSQL("ALTER TABLE `notes` ADD COLUMN `projectId` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notes_projectId` ON `notes` (`projectId`)")
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `aiPrivate` INTEGER NOT NULL DEFAULT 0")

                val now = System.currentTimeMillis()
                db.execSQL(
                    "INSERT INTO projects (name, emoji, outcome, deadline, status, createdAt, doneAt, position) " +
                        "SELECT TRIM(project), '', '', NULL, 'ACTIVE', ?, NULL, 0 FROM tasks " +
                        "WHERE TRIM(project) != '' GROUP BY LOWER(TRIM(project)) ORDER BY MIN(id)",
                    arrayOf<Any>(now)
                )
                db.execSQL("UPDATE projects SET position = id")
                db.execSQL(
                    "UPDATE tasks SET projectId = (SELECT p.id FROM projects p " +
                        "WHERE LOWER(p.name) = LOWER(TRIM(tasks.project))) WHERE TRIM(project) != ''"
                )
                db.execSQL("UPDATE tasks SET project = ''")
            }
        }

        /**
         * De la 3 a la 4: horas de pregunta por habito y por paso de la rutina.
         * Nada se pierde: un habito con recordatorio pregunta a esa hora; si no,
         * a la hora de su plan ("at 7:00 AM"); si no, a las 9:00 PM. La rutina
         * queda sin horas (se eligen en Today › ✎ o en Ajustes).
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `askTimes` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "UPDATE habits SET askTimes = CAST(reminderMinutes AS TEXT), askInCheckIns = 1 " +
                        "WHERE reminderMinutes IS NOT NULL"
                )
                db.execSQL(
                    "UPDATE habits SET askTimes = CAST(timeMinutes AS TEXT) " +
                        "WHERE askTimes = '' AND askInCheckIns = 1 AND cue = 'TIME' AND timeMinutes IS NOT NULL"
                )
                db.execSQL(
                    "UPDATE habits SET askTimes = '${Seed.DEFAULT_ASK}' WHERE askTimes = '' AND askInCheckIns = 1"
                )
                db.execSQL("UPDATE habits SET reminderMinutes = NULL")
                db.execSQL("ALTER TABLE `routine_steps` ADD COLUMN `askMinutes` INTEGER")
            }
        }

        /**
         * Se ejecuta UNA sola vez, cuando la base de datos se crea (primera
         * vez que abres la app): rellena los habitos y la rutina iniciales.
         */
        private object SeedCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                Seed.HABITS.forEachIndexed { i, h ->
                    db.execSQL(
                        "INSERT INTO habits " +
                            "(name, emoji, behavior, cue, timeMinutes, location, anchor, tinyVersion, " +
                            "days, target, unit, reminderMinutes, position, archived, askTimes) " +
                            "VALUES (?, ?, '', 'TIME', NULL, '', '', '', 127, ?, ?, NULL, ?, 0, ?)",
                        arrayOf<Any>(h.name, h.emoji, h.target, h.unit, i, h.askTimes)
                    )
                }
                Seed.ROUTINE.forEachIndexed { i, title ->
                    db.execSQL(
                        "INSERT INTO routine_steps (title, position) VALUES (?, ?)",
                        arrayOf<Any>(title, i)
                    )
                }
            }
        }
    }
}

/** Datos con los que arranca la app. Todo se puede editar despues desde la app. */
object Seed {
    class SeedHabit(
        val name: String,
        val emoji: String,
        val target: Int = 1,
        val unit: String = "",
        val askTimes: String = DEFAULT_ASK
    )

    /** Hora de pregunta de un habito que aun no tiene la suya: 9:00 PM. */
    const val DEFAULT_ASK = "1260"

    /**
     * Los 10 habitos de la hoja "Habit Tracker May 2026", en el mismo orden.
     * Water lleva una meta de 8 vasos al dia (se puede volver a 1 = casilla simple).
     */
    val HABITS = listOf(
        SeedHabit("Reading", "📖"),
        SeedHabit("Go to Sleep early", "😴"),
        SeedHabit("Diary", "📓"),
        // El agua se pregunta varias veces: 10 AM, 1 PM, 4 PM y 7 PM.
        SeedHabit("Water", "💧", target = 8, unit = "glasses", askTimes = "600,780,960,1140"),
        SeedHabit("Skincare", "🧼"),
        SeedHabit("Stop Watching Porn", "🍆"),
        SeedHabit("Social Media Limit", "✋"),
        SeedHabit("Clean my Room", "🧹"),
        SeedHabit("Good Diet", "🍽️"),
        SeedHabit("Night gratitude", "🙏")
    )

    /** La rutina que JARVIS te recuerda al despertar. */
    val ROUTINE = listOf(
        "Make your bed",
        "Do your push-ups",
        "Organize your space",
        "Drink a big glass of water"
    )
}
