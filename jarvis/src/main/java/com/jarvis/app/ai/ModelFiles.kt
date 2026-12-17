package com.jarvis.app.ai

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/** Como va la descarga de un modelo. */
data class DownloadState(
    val downloaded: Long,
    val total: Long,
    val waitingForWifi: Boolean,
    val failed: Boolean
) {
    val percent: Int get() = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
}

/**
 * Los archivos de los modelos de IA del celular: donde se guardan, descargas
 * (con el gestor de descargas de Android, que sigue aunque cierres la app) e
 * importacion desde un archivo.
 *
 * Se guardan en la carpeta privada de la app en el almacenamiento externo
 * (Android/data/...): no hace falta ningun permiso y se borran al desinstalar.
 * No entran en la copia de seguridad (ver res/xml/backup_rules.xml).
 */
object ModelFiles {

    fun dir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "models").apply { mkdirs() }

    /** El archivo del modelo elegido (puede no existir todavia). */
    fun file(context: Context, choice: String): File? =
        LocalModels.fileNameOf(choice).takeIf { it.isNotEmpty() }?.let { File(dir(context), it) }

    /** ¿Esta el modelo completo en el celular? */
    fun isReady(context: Context, choice: String): Boolean {
        val file = file(context, choice) ?: return false
        if (!file.isFile) return false
        val expected = LocalModels.byId(choice)?.sizeBytes
        return if (expected != null) file.length() == expected else file.length() > 1_000_000
    }

    /** Modelos importados a mano (archivos .litertlm que no son del catalogo). */
    fun imported(context: Context): List<String> {
        val catalog = LocalModels.ALL.map { it.fileName }.toSet()
        return dir(context).listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".litertlm") && it.name !in catalog }
            .map { LocalModels.FILE_PREFIX + it.name }
            .sorted()
    }

    /**
     * Archivos de cache que LiteRT-LM crea junto al modelo la primera vez que lo
     * carga (para que las siguientes cargas sean mas rapidas).
     */
    private fun caches(context: Context, choice: String): List<File> {
        val name = LocalModels.fileNameOf(choice).takeIf { it.isNotEmpty() } ?: return emptyList()
        return dir(context).listFiles().orEmpty().filter { it.isFile && it.name != name && it.name.startsWith(name) }
    }

    /** Espacio que ocupa el modelo en el celular (archivo + cache). */
    fun usedBytes(context: Context, choice: String): Long =
        (file(context, choice)?.takeIf { it.isFile }?.length() ?: 0L) + caches(context, choice).sumOf { it.length() }

    fun delete(context: Context, choice: String) {
        cancelDownload(context, choice)
        caches(context, choice).forEach { it.delete() }
        file(context, choice)?.delete()
    }

    // ------------------------------------------------------------ Descargas

    private fun downloads(context: Context): DownloadManager =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    /** Empieza a descargar el modelo. [wifiOnly] = esperar a tener Wi-Fi. */
    fun startDownload(context: Context, model: LocalModel, wifiOnly: Boolean): Long {
        cancelDownload(context, model.id)
        File(dir(context), model.fileName).delete()
        val request = DownloadManager.Request(Uri.parse(model.url))
            .setTitle("JARVIS AI: ${model.label}")
            .setDescription("AI model for JARVIS (${model.sizeLabel})")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, null, "models/${model.fileName}")
            .setAllowedOverMetered(!wifiOnly)
            .setAllowedOverRoaming(false)
        return downloads(context).enqueue(request)
    }

    /** La descarga en curso del modelo, o null si no se esta descargando. */
    fun downloadState(context: Context, choice: String): DownloadState? {
        val model = LocalModels.byId(choice) ?: return null
        return try {
            downloads(context).query(DownloadManager.Query()).use { c ->
                val uriCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_URI)
                val statusCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                val reasonCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
                val doneCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                var state: DownloadState? = null
                while (c.moveToNext()) {
                    if (c.getString(uriCol) != model.url) continue
                    val status = c.getInt(statusCol)
                    if (status == DownloadManager.STATUS_SUCCESSFUL) continue
                    val total = c.getLong(totalCol).takeIf { it > 0 } ?: model.sizeBytes
                    state = DownloadState(
                        downloaded = c.getLong(doneCol),
                        total = total,
                        waitingForWifi = status == DownloadManager.STATUS_PAUSED &&
                            c.getInt(reasonCol) == DownloadManager.PAUSED_QUEUED_FOR_WIFI,
                        failed = status == DownloadManager.STATUS_FAILED
                    )
                }
                state
            }
        } catch (e: Exception) {
            null
        }
    }

    fun cancelDownload(context: Context, choice: String) {
        val model = LocalModels.byId(choice) ?: return
        try {
            val ids = mutableListOf<Long>()
            downloads(context).query(DownloadManager.Query()).use { c ->
                val idCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)
                val uriCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_URI)
                val statusCol = c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                while (c.moveToNext()) {
                    if (c.getString(uriCol) == model.url && c.getInt(statusCol) != DownloadManager.STATUS_SUCCESSFUL) {
                        ids += c.getLong(idCol)
                    }
                }
            }
            if (ids.isNotEmpty()) downloads(context).remove(*ids.toLongArray())
        } catch (e: Exception) {
            // Sin gestor de descargas: nada que cancelar.
        }
    }

    // ----------------------------------------------------------- Importar

    /**
     * Copia un modelo .litertlm elegido con el selector de archivos.
     * @return la eleccion para Ajustes ("file:nombre.litertlm").
     */
    fun import(context: Context, uri: Uri, onProgress: (Long) -> Unit = {}): String {
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: uri.lastPathSegment ?: "model"
        if (!name.endsWith(".litertlm", ignoreCase = true)) {
            throw AiException("That isn't a .litertlm model file.")
        }
        val fileName = LocalModels.safeFileName(name)
        val target = File(dir(context), fileName)
        val temp = File(dir(context), "$fileName.part")
        try {
            resolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(1 shl 20)
                    var copied = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        onProgress(copied)
                    }
                }
            } ?: throw AiException("Couldn't open that file.")
            target.delete()
            if (!temp.renameTo(target)) throw AiException("Couldn't save the model.")
        } catch (e: AiException) {
            temp.delete()
            throw e
        } catch (e: Exception) {
            temp.delete()
            throw AiException("Couldn't copy the model. Is there enough free space?", e)
        }
        return LocalModels.FILE_PREFIX + fileName
    }
}
