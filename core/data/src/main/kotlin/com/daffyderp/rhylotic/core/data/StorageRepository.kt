package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.scan

import android.content.Context
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What Rhylotic keeps on the phone. */
data class StorageReport(
    val notes: Int,
    val trashed: Int,
    val attachments: Int,
    val attachmentBytes: Long,
    val databaseBytes: Long,
    /** Attachments no note, trashed note or saved version refers to. Empty while [lockedUnchecked] > 0. */
    val unused: List<Attachment>,
    /** Locked notes that couldn't be read (vault closed): their pictures might be among the "unused". */
    val lockedUnchecked: Int,
) {
    val unusedBytes: Long get() = unused.sumOf { it.size }
}

/** A note that uses an attachment. */
data class NoteUse(val id: String, val title: String, val trashed: Boolean)

/** One attachment and where it is used: in notes (trashed ones last), and whether a saved version holds it. */
data class AttachmentUse(val attachment: Attachment, val notes: List<NoteUse>, val inVersions: Boolean) {
    /** No note, trashed note or saved version refers to it. */
    val unused: Boolean get() = notes.isEmpty() && !inVersions
}

/** Every attachment with its uses, newest first. While locked notes can't be read, none is called unused. */
data class AttachmentLibrary(val items: List<AttachmentUse>, val lockedUnchecked: Int) {
    val totalBytes: Long get() = items.sumOf { it.attachment.size }
    fun unused(): List<AttachmentUse> = if (lockedUnchecked > 0) emptyList() else items.filter { it.unused }
}

class StorageRepository(private val context: Context, private val db: RhyloticDatabase, private val attachments: AttachmentRepository, private val locks: LockRepository) {
    private val ref = Regex("att:([A-Za-z0-9._-]+)")

    suspend fun report(): StorageReport = withContext(Dispatchers.IO) {
        val notes = db.notes().allWithTags().map { it.note }
        val all = attachments.all()
        val used = HashSet<String>()
        var lockedUnchecked = 0
        for (n in notes) {
            ref.scan(n.body).forEach { used += it.groupValues[1] }
            if (n.lockPayload != null) {
                val open = locks.read(n.id)
                if (open == null) lockedUnchecked++ else ref.scan(open.body).forEach { used += it.groupValues[1] }
            }
        }
        // Saved versions too, so restoring an old version never loses its pictures.
        db.notes().allVersions().forEach { v -> ref.scan(v.body).forEach { used += it.groupValues[1] } }
        StorageReport(
            notes = notes.count { it.trashedAt == null }, trashed = notes.count { it.trashedAt != null },
            attachments = all.size, attachmentBytes = all.sumOf { it.size },
            databaseBytes = listOf("rhylotic.db", "rhylotic.db-wal", "rhylotic.db-shm").sumOf { context.getDatabasePath(it).length() },
            // A sketch's strokes (`<picture>.strokes`) are in use while its picture is.
            unused = if (lockedUnchecked > 0) emptyList() else all.filter { it.id !in used && !(it.id.endsWith(".strokes") && it.id.removeSuffix(".strokes") in used) },
            lockedUnchecked = lockedUnchecked,
        )
    }

    /** Every attachment, newest first, with the notes that use it (read off the main thread). */
    suspend fun library(): AttachmentLibrary = withContext(Dispatchers.IO) {
        val notes = db.notes().allWithTags().map { it.note }
        val uses = HashMap<String, MutableList<NoteUse>>()
        var lockedUnchecked = 0
        for (n in notes) {
            val title = n.title.ifBlank { "Untitled" }
            val text = if (n.lockPayload != null) locks.read(n.id)?.body.also { if (it == null) lockedUnchecked++ } else n.body
            text ?: continue
            ref.scan(text).map { it.groupValues[1] }.distinct().forEach { id -> uses.getOrPut(id) { mutableListOf() } += NoteUse(n.id, title, n.trashedAt != null) }
        }
        val inVersions = HashSet<String>()
        db.notes().allVersions().forEach { v -> ref.scan(v.body).forEach { inVersions += it.groupValues[1] } }
        AttachmentLibrary(
            attachments.all().sortedByDescending { it.createdAt }.map { a ->
                AttachmentUse(a, uses[a.id].orEmpty().sortedWith(compareBy<NoteUse> { it.trashed }.thenBy { it.title.lowercase() }), a.id in inVersions)
            },
            lockedUnchecked,
        )
    }

    /** Deletes attachments by id, but only ones still unused when checked again now. Returns how many went. */
    suspend fun deleteUnused(ids: Collection<String>): Int {
        val again = report()
        if (again.lockedUnchecked > 0) return 0
        val safe = again.unused.map { it.id }.toSet()
        var n = 0
        for (id in ids) if (id in safe) { attachments.delete(id); n++ }
        return n
    }
}
