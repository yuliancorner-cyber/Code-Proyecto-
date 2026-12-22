package com.jarvis.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Un mensaje que llego como notificacion de otra app (WhatsApp, Gmail,
 * Telegram...) y JARVIS guardo en Brain › Inbox.
 *
 * Se guarda en su propia base de datos ("inbox.db"), aparte de tus tareas y
 * notas: no entra en las copias de seguridad (son mensajes de otras personas)
 * y se borra sola pasados los dias que elijas en Ajustes.
 */
@Entity(
    tableName = "inbox_items",
    indices = [Index(value = ["dedupe"], unique = true), Index("postedAt"), Index(value = ["pkg", "conversation"])]
)
data class InboxItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Paquete de la app ("com.whatsapp"). */
    val pkg: String,
    /** Nombre de la app ("WhatsApp"). */
    val app: String,
    /** El chat o el remitente: "Ana", "Familia", "Bancolombia". */
    val conversation: String,
    /** Quien lo escribio (en un grupo, la persona; "You" = tu respuesta desde JARVIS). */
    val sender: String,
    val text: String,
    val postedAt: Long,
    /** La notificacion de donde salio (para responder o abrir el chat). */
    val notificationKey: String = "",
    /** Huella para no guardar dos veces el mismo mensaje. */
    val dedupe: String,
    /** Ya lo viste (en JARVIS o en la propia app). */
    val read: Boolean = false
) {
    companion object {
        const val SELF = "You"
    }
}

@Dao
interface InboxDao {
    @Query("SELECT * FROM inbox_items ORDER BY postedAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int = 1500): Flow<List<InboxItem>>

    @Query("SELECT * FROM inbox_items ORDER BY postedAt DESC, id DESC LIMIT :limit")
    suspend fun recent(limit: Int = 1500): List<InboxItem>

    @Query("SELECT * FROM inbox_items WHERE pkg = :pkg AND conversation = :conversation ORDER BY postedAt, id")
    fun observeConversation(pkg: String, conversation: String): Flow<List<InboxItem>>

    @Query("SELECT * FROM inbox_items WHERE pkg = :pkg AND conversation = :conversation ORDER BY postedAt, id")
    suspend fun conversation(pkg: String, conversation: String): List<InboxItem>

    /** Los repetidos (misma huella) se ignoran. Devuelve -1 para cada ignorado. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<InboxItem>): List<Long>

    /** La notificacion se quito (la abriste o la descartaste): sus mensajes ya se vieron. */
    @Query("UPDATE inbox_items SET read = 1 WHERE notificationKey = :key")
    suspend fun markReadByKey(key: String)

    @Query("UPDATE inbox_items SET read = 1 WHERE pkg = :pkg AND conversation = :conversation")
    suspend fun markConversationRead(pkg: String, conversation: String)

    @Query("UPDATE inbox_items SET read = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM inbox_items WHERE pkg = :pkg AND conversation = :conversation")
    suspend fun deleteConversation(pkg: String, conversation: String)

    @Query("DELETE FROM inbox_items WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM inbox_items WHERE pkg = :pkg")
    suspend fun deleteApp(pkg: String)

    @Query("DELETE FROM inbox_items")
    suspend fun deleteAll()

    @Query("DELETE FROM inbox_items WHERE postedAt < :before")
    suspend fun deleteOlderThan(before: Long)

    /** Deja solo los [keep] mas recientes. */
    @Query("DELETE FROM inbox_items WHERE id NOT IN (SELECT id FROM inbox_items ORDER BY postedAt DESC, id DESC LIMIT :keep)")
    suspend fun trimTo(keep: Int)

    @Query("SELECT COUNT(*) FROM inbox_items")
    suspend fun count(): Int
}

@Database(entities = [InboxItem::class], version = 1, exportSchema = false)
abstract class InboxDatabase : RoomDatabase() {
    abstract fun dao(): InboxDao

    companion object {
        const val NAME = "inbox.db"

        fun create(context: Context, name: String = NAME): InboxDatabase =
            Room.databaseBuilder(context.applicationContext, InboxDatabase::class.java, name)
                // Si algun dia cambia la tabla, se empieza de cero: son mensajes
                // temporales, no tus datos.
                .fallbackToDestructiveMigration(true)
                .build()
    }
}
