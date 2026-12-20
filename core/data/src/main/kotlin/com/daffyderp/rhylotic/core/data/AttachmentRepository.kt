package com.daffyderp.rhylotic.core.data

import android.content.Context
import com.daffyderp.rhylotic.core.database.AttachmentEntity
import com.daffyderp.rhylotic.core.database.AttachmentFiles
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class Attachment(val id: String, val name: String, val mime: String, val size: Long, val createdAt: Long) {
    val isImage: Boolean get() = mime.startsWith("image/")
}

/** Stores attachment files and their records. The file is written before the record, so a record never points at nothing. */
class AttachmentRepository(private val context: Context, private val db: RhyloticDatabase) {
    private val dao = db.attachments()

    suspend fun put(id: String, name: String, mime: String, createdAt: Long, bytes: ByteArray, sourceId: String? = null) {
        withContext(Dispatchers.IO) { AttachmentFiles.file(context, id).writeBytes(bytes) }
        dao.upsert(AttachmentEntity(id, name, mime, bytes.size.toLong(), createdAt, sourceId))
    }

    /** Stores [source] (moved when it can be, else copied) as attachment [id]; the file is in place before the record. */
    suspend fun putFile(id: String, name: String, mime: String, createdAt: Long, source: File, sourceId: String? = null) {
        val size = withContext(Dispatchers.IO) {
            val dest = AttachmentFiles.file(context, id)
            dest.delete()
            if (!source.renameTo(dest)) { source.copyTo(dest, overwrite = true); source.delete() }
            dest.length()
        }
        dao.upsert(AttachmentEntity(id, name, mime, size, createdAt, sourceId))
    }

    /** Gives an attachment a new name (its file and the notes that use it stay as they are). */
    suspend fun rename(id: String, name: String) {
        val clean = name.trim().replace(Regex("[\\/\n\r]"), " ").take(200)
        if (clean.isNotEmpty()) dao.rename(id, clean)
    }

    suspend fun get(id: String): Attachment? = dao.get(id)?.toModel()

    suspend fun all(): List<Attachment> = dao.all().map { it.toModel() }

    /** The stored file, or null if it's missing. */
    fun file(id: String): File? = AttachmentFiles.file(context, id).takeIf { it.isFile }

    suspend fun bytes(id: String): ByteArray? = withContext(Dispatchers.IO) { file(id)?.readBytes() }

    /** Removes every attachment (used by restore before writing the backup's own). */
    /** Deletes one attachment: its record and its file. */
    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        dao.delete(id)
        AttachmentFiles.file(context, id).delete()
    }

    internal suspend fun deleteAll() {
        dao.deleteAll()
        withContext(Dispatchers.IO) { AttachmentFiles.dir(context).listFiles()?.forEach { it.delete() } }
    }

    internal suspend fun sourceIdOf(id: String): String? = dao.get(id)?.sourceId

    private fun AttachmentEntity.toModel() = Attachment(id, name, mime, size, createdAt)
}
