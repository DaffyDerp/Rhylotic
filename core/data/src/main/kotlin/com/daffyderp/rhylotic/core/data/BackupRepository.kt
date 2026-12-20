package com.daffyderp.rhylotic.core.data

import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.data.backup.BackupAttachment
import com.daffyderp.rhylotic.core.data.backup.BackupComment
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
/**
 * @param attachments null in tests that don't involve files; then attachments
 * are neither backed up nor restored.
 */
class BackupRepository(
    private val db: RhyloticDatabase,
    private val notes: NotesRepository,
    private val attachments: AttachmentRepository? = null,
    /** The locked-notes vault, carried in backups so locked notes can be opened after a restore. */
    private val vaultStore: VaultStore? = null,
) {
    /** Bytes of one attachment, for BackupArchive.write. */
    suspend fun attachmentBytes(id: String): ByteArray? = attachments?.bytes(id)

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
                        trashedAt = n.trashedAt, sourceId = n.sourceId, lockPayload = n.lockPayload, archivedAt = n.archivedAt,
                    )
                },
                folders = db.folders().all().map { BackupFolder(it.id, it.name, it.parentId, it.color, it.createdAt, it.trashedAt, it.collection, it.manuscript, it.icon) },
                versions = db.notes().allVersions().map { BackupVersion(it.noteId, it.title, it.body, it.savedAt, it.name) },
                attachments = db.attachments().all().map { BackupAttachment(it.id, it.name, it.mime, it.size, it.createdAt, it.sourceId) },
                createdAt = now,
                appVersion = appVersion,
                vault = vaultStore?.read()?.let { it.copy(byBiometric = null).toJson() },
                comments = db.comments().all().map { BackupComment(it.noteId, it.quote, it.start, it.body, it.createdAt, it.resolvedAt) },
            )
        }

    /**
     * Replaces everything with [snapshot] in one transaction: if anything fails,
     * the current notes are left exactly as they were. Tags, links and previews
     * are rebuilt from the restored notes.
     */
    suspend fun recordActivity(kind: ActivityKind, title: String, now: Long = System.currentTimeMillis()) = notes.activity.record(kind, title, now = now)

    suspend fun restore(snapshot: BackupSnapshot, files: Map<String, ByteArray> = emptyMap()) {
        db.withTransaction {
            db.notes().deleteAll()
            db.folders().deleteAll()
            db.folders().insertAll(snapshot.folders.map { FolderEntity(it.id, it.name, it.parentId, it.color, it.createdAt, it.trashedAt, it.collection, it.manuscript, it.icon) })
            for (n in snapshot.notes) {
                notes.save(
                    Note(n.id, n.title, n.body, n.folderId, n.tags, n.pinned, n.favorite, n.createdAt, n.updatedAt, n.trashedAt, lockPayload = n.lockPayload, archivedAt = n.archivedAt),
                    sourceId = n.sourceId,
                )
            }
            val ids = snapshot.notes.map { it.id }.toSet()
            val versions = snapshot.versions.filter { it.noteId in ids }
            if (versions.isNotEmpty()) {
                db.notes().insertVersions(versions.map { NoteVersionEntity(noteId = it.noteId, title = it.title, body = it.body, savedAt = it.savedAt, name = it.name) })
            }
            val comments = snapshot.comments.filter { it.noteId in ids }
            if (comments.isNotEmpty()) {
                db.comments().insertAll(comments.map { com.daffyderp.rhylotic.core.database.CommentEntity(noteId = it.noteId, quote = it.quote, start = it.start, body = it.body, createdAt = it.createdAt, resolvedAt = it.resolvedAt) })
            }
        }
        // The backup's vault goes with its locked notes; a biometric wrap belongs to the old phone and is dropped.
        if (snapshot.vault != null) vaultStore?.write(NoteVault.Vault.fromJson(snapshot.vault))
        // Files are not transactional: write them after the notes are safely restored.
        attachments?.let { store ->
            store.deleteAll()
            for (a in snapshot.attachments) {
                val bytes = files[a.id] ?: continue
                store.put(a.id, a.name, a.mime, a.createdAt, bytes, a.sourceId)
            }
        }
        notes.activity.record(ActivityKind.RESTORED_BACKUP, snapshot.notes.count { it.trashedAt == null }.let { if (it == 1) "1 note" else "$it notes" })
    }
}
