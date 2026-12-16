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
    version = 3,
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
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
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
         * Se ejecuta UNA sola vez, cuando la base de datos se crea (primera
         * vez que abres la app): rellena los habitos y la rutina iniciales.
         */
        private object SeedCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                Seed.HABITS.forEachIndexed { i, h ->
                    db.execSQL(
                        "INSERT INTO habits " +
                            "(name, emoji, behavior, cue, timeMinutes, location, anchor, tinyVersion, " +
                            "days, target, unit, reminderMinutes, position, archived) " +
                            "VALUES (?, ?, '', 'TIME', NULL, '', '', '', 127, ?, ?, NULL, ?, 0)",
                        arrayOf<Any>(h.name, h.emoji, h.target, h.unit, i)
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
    class SeedHabit(val name: String, val emoji: String, val target: Int = 1, val unit: String = "")

    /**
     * Los 10 habitos de la hoja "Habit Tracker May 2026", en el mismo orden.
     * Water lleva una meta de 8 vasos al dia (se puede volver a 1 = casilla simple).
     */
    val HABITS = listOf(
        SeedHabit("Reading", "📖"),
        SeedHabit("Go to Sleep early", "😴"),
        SeedHabit("Diary", "📓"),
        SeedHabit("Water", "💧", target = 8, unit = "glasses"),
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
