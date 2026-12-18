package com.daffyderp.rhylotic.core.data.importer

import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.data.AttachmentRepository
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.database.FolderEntity
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.model.Note

/** What an import would do, shown before the user confirms. */
data class ImportPreview(
    val notes: Int,
    val alreadyImported: Int,
    val folders: Int,
    val attachments: Int,
    val lockedNotes: Int,
    val encryptedAttachments: Int,
    val trashedNotes: Int,
)

/** What an import did. */
data class ImportReport(
    val added: Int,
    val updated: Int,
    val unchanged: Int,
    val folders: Int,
    val attachments: Int,
    /** Titles of locked notes that couldn't be read (they stay in Libraries 2). */
    val lockedSkipped: List<String>,
    val encryptedAttachmentsSkipped: Int,
)

/**
 * Brings a Libraries 2 package into Rhylotic. Ids are derived from the old ids
 * (or file paths), so importing the same file again updates notes instead of
 * duplicating them, and never overwrites a note edited in Rhylotic since.
 */
class Libraries2Importer(
    private val db: RhyloticDatabase,
    private val notes: NotesRepository,
    private val attachments: AttachmentRepository?,
) {
    private fun noteId(key: String) = "l2:$key"
    private fun sourceId(key: String) = "libraries2:$key"
    private fun folderId(key: String) = "l2f:$key"
    private fun notebookFolderId(id: String) = "l2nb:$id"

    suspend fun preview(p: Libraries2Package): ImportPreview {
        val readable = p.notes.filter { !it.locked }
        return ImportPreview(
            notes = readable.size,
            alreadyImported = readable.count { notes.getNote(noteId(it.key)) != null },
            folders = p.folders.size + notebookFolders(p).size,
            attachments = p.attachments.count { !it.encrypted && it.bytes != null },
            lockedNotes = p.notes.count { it.locked },
            encryptedAttachments = p.attachments.count { it.encrypted },
            trashedNotes = readable.count { it.trashedAt != null },
        )
    }

    /** Libraries 2 notebooks become top-level folders, but only when there was more than one. */
    private fun notebookFolders(p: Libraries2Package): List<L2Notebook> = if (p.notebooks.size > 1) p.notebooks else emptyList()

    suspend fun import(p: Libraries2Package, now: Long = System.currentTimeMillis()): ImportReport {
        val nbFolders = notebookFolders(p).associateBy { it.id }
        var added = 0; var updated = 0; var unchanged = 0
        db.withTransaction {
            for (nb in nbFolders.values) {
                db.folders().upsert(FolderEntity(notebookFolderId(nb.id), nb.name + if (nb.deleted) " (deleted notebook)" else "", null, 0, now, null))
            }
            for (f in p.folders) {
                val parent = f.parentKey?.let(::folderId) ?: f.notebookId?.takeIf { it in nbFolders }?.let(::notebookFolderId)
                db.folders().upsert(FolderEntity(folderId(f.key), f.name, parent, 0, f.createdAt ?: now, f.trashedAt))
            }
            for (n in p.notes) {
                if (n.locked) continue
                val folder = n.folderKey?.let(::folderId) ?: n.notebookId?.takeIf { it in nbFolders }?.let(::notebookFolderId)
                val created = n.createdAt ?: n.updatedAt ?: now
                val note = Note(
                    id = noteId(n.key), title = n.title, body = n.body, folderId = folder, tags = n.tags,
                    pinned = false, favorite = n.favorite, createdAt = created, updatedAt = n.updatedAt ?: created,
                    trashedAt = n.trashedAt,
                )
                val existing = notes.getNote(note.id)
                when {
                    existing == null -> { notes.save(note, sourceId = sourceId(n.key)); added++ }
                    // Newer in Libraries 2 than what was imported last time, and not edited in Rhylotic since.
                    note.updatedAt > existing.updatedAt -> {
                        notes.save(note.copy(pinned = existing.pinned), sourceId = sourceId(n.key)); updated++
                    }
                    else -> unchanged++
                }
            }
        }
        var files = 0
        if (attachments != null) {
            for (a in p.attachments) {
                val bytes = a.bytes ?: continue
                if (a.encrypted) continue
                attachments.put(a.id, a.name, a.mime, a.createdAt ?: now, bytes, sourceId = "libraries2:${a.id}")
                files++
            }
        }
        return ImportReport(
            added = added, updated = updated, unchanged = unchanged,
            folders = p.folders.size + nbFolders.size, attachments = files,
            lockedSkipped = p.notes.filter { it.locked }.map { it.title.ifBlank { "Locked note" } },
            encryptedAttachmentsSkipped = p.attachments.count { it.encrypted },
        )
    }
}
