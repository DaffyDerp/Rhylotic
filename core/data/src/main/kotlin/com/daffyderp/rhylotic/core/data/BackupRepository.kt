package com.daffyderp.rhylotic.core.data

import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.data.backup.BackupFolder
import com.daffyderp.rhylotic.core.data.backup.BackupNote
import com.daffyderp.rhylotic.core.data.backup.BackupSnapshot
import com.daffyderp.rhylotic.core.data.backup.BackupVersion
import com.daffyderp.rhylotic.core.database.FolderEntity
import com.daffyderp.rhylotic.core.database.NoteVersionEntity
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.model.Note
import kotlinx.coroutines.flow.first

/** Takes a full snapshot of the database, and restores one. */
class BackupRepository(private val db: RhyloticDatabase, private val notes: NotesRepository) {

    /** Live notes right now, for "your N current notes are kept as a safety copy". */
    suspend fun activeNoteCount(): Int = db.notes().observeActiveCount().first()

    suspend fun snapshot(appVersion: String = "", now: Long = System.currentTimeMillis()): BackupSnapshot =
        db.withTransaction {
            BackupSnapshot(
                notes = db.notes().allWithTags().map { r ->
                    val n = r.note
                    BackupNote(
                        id = n.id, title = n.title, body = n.body, folderId = n.folderId,
                        tags = r.tags.filter { !it.isInline }.map { it.tag },
                        pinned = n.pinned, favorite = n.favorite, createdAt = n.createdAt, updatedAt = n.updatedAt,
                        trashedAt = n.trashedAt, sourceId = n.sourceId,
                    )
                },
                folders = db.folders().all().map { BackupFolder(it.id, it.name, it.parentId, it.color, it.createdAt, it.trashedAt) },
                versions = db.notes().allVersions().map { BackupVersion(it.noteId, it.title, it.body, it.savedAt) },
                createdAt = now,
                appVersion = appVersion,
            )
        }

    /**
     * Replaces everything with [snapshot] in one transaction: if anything fails,
     * the current notes are left exactly as they were. Tags, links and previews
     * are rebuilt from the restored notes.
     */
    suspend fun restore(snapshot: BackupSnapshot) {
        db.withTransaction {
            db.notes().deleteAll()
            db.folders().deleteAll()
            db.folders().insertAll(snapshot.folders.map { FolderEntity(it.id, it.name, it.parentId, it.color, it.createdAt, it.trashedAt) })
            for (n in snapshot.notes) {
                notes.save(
                    Note(n.id, n.title, n.body, n.folderId, n.tags, n.pinned, n.favorite, n.createdAt, n.updatedAt, n.trashedAt),
                    sourceId = n.sourceId,
                )
            }
            val ids = snapshot.notes.map { it.id }.toSet()
            val versions = snapshot.versions.filter { it.noteId in ids }
            if (versions.isNotEmpty()) {
                db.notes().insertVersions(versions.map { NoteVersionEntity(noteId = it.noteId, title = it.title, body = it.body, savedAt = it.savedAt) })
            }
        }
    }
}
