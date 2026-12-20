package com.daffyderp.rhylotic.core.data.importer

import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.data.ActivityKind
import com.daffyderp.rhylotic.core.data.AttachmentRepository
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.database.FolderEntity
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.model.Note

/** What importing a vault would do, shown before it is confirmed. */
data class VaultPreview(
    val name: String,
    val isObsidian: Boolean,
    val notes: Int,
    val folders: Int,
    val attachments: Int,
    /** Notes brought in from this vault before (they're updated, not doubled). */
    val alreadyImported: Int,
    val problems: List<MdProblem>,
)

/** What importing a vault did. */
data class VaultReport(
    val name: String,
    val added: Int,
    val updated: Int,
    /** Brought in before and unchanged, or edited here since (kept as edited), or already here word for word. */
    val skipped: Int,
    val folders: Int,
    val attachments: Int,
    val problems: List<MdProblem>,
    /** The folder the vault went into. */
    val folderId: String,
)

/**
 * Brings a [MarkdownVault] into Rhylotic, inside one folder named after the vault, its own folders
 * as subfolders. Ids come from the vault's name and each file's path, so importing the same vault
 * again updates what changed there (unless it was edited here since) instead of doubling it; a note
 * that is already here word for word under the same title is skipped.
 */
class MarkdownVaultImporter(
    private val db: RhyloticDatabase,
    private val notes: NotesRepository,
    private val attachments: AttachmentRepository,
) {
    private fun key(v: MarkdownVault, path: String) = v.name + "/" + path
    private fun noteId(v: MarkdownVault, path: String) = "md:" + MarkdownVaultReader.hash(key(v, path))
    private fun folderId(v: MarkdownVault, dir: String) = "mdf:" + MarkdownVaultReader.hash(key(v, dir))
    private fun attachmentId(v: MarkdownVault, path: String) = "mda-" + MarkdownVaultReader.hash(key(v, path))
    private fun sourceId(v: MarkdownVault, path: String) = "markdown:" + key(v, path)

    suspend fun preview(v: MarkdownVault): VaultPreview = VaultPreview(
        name = v.name, isObsidian = v.isObsidian, notes = v.notes.size, folders = v.folders.size, attachments = v.attachments.size,
        alreadyImported = v.notes.count { notes.getNote(noteId(v, it.path)) != null }, problems = v.problems,
    )

    suspend fun import(v: MarkdownVault, now: Long = System.currentTimeMillis()): VaultReport {
        // Files first, so a note never points at a picture that isn't there yet.
        val ids = LinkedHashMap<String, String>()
        val problems = v.problems.toMutableList()
        for (a in v.attachments) {
            val id = attachmentId(v, a.path)
            val ok = runCatching { attachments.putFile(id, a.name, a.mime, a.modifiedAt ?: now, a.file, sourceId = sourceId(v, a.path)) }.isSuccess
            if (ok) ids[a.path] = id else problems += MdProblem(a.path, "Couldn't be copied into Rhylotic.")
        }
        val links = VaultLinks(v.notes.map { it.path }, ids)
        val root = folderId(v, "")
        var added = 0; var updated = 0; var skipped = 0
        db.withTransaction {
            // A folder renamed or moved here since the last import keeps its new name and place.
            suspend fun folder(id: String, name: String, parent: String?) {
                if (db.folders().get(id) == null) db.folders().upsert(FolderEntity(id, name, parent, 0, now, null))
            }
            folder(root, v.name, null)
            for (dir in v.folders) folder(folderId(v, dir), dir.substringAfterLast('/'), dir.substringBeforeLast('/', "").let { if (it.isEmpty()) root else folderId(v, it) })
            for (n in v.notes) {
                val dir = n.path.substringBeforeLast('/', "")
                val folder = if (dir.isEmpty()) root else folderId(v, dir)
                val body = links.rewrite(n.body, n.path)
                val created = n.createdAt ?: n.updatedAt ?: now
                val note = Note(noteId(v, n.path), n.title, body, folder, n.tags, pinned = false, favorite = false, createdAt = created, updatedAt = n.updatedAt ?: created)
                val existing = notes.getNote(note.id)
                when {
                    existing == null -> {
                        // Already here word for word, under the same title (made by hand, or by another import): not doubled.
                        if (notes.bodiesTitled(note.title).any { it.trim() == body.trim() }) { skipped++; continue }
                        notes.save(note, sourceId = sourceId(v, n.path)); added++
                    }
                    existing.trashedAt == null && existing.title == note.title && existing.body == body && existing.tags.toSet() == note.tags.toSet() -> skipped++
                    // Newer in the vault than when it came in, and not edited here since: updated in place.
                    note.updatedAt > existing.updatedAt && existing.trashedAt == null -> {
                        notes.save(note.copy(pinned = existing.pinned, favorite = existing.favorite, archivedAt = existing.archivedAt, folderId = existing.folderId, createdAt = existing.createdAt), sourceId = sourceId(v, n.path)); updated++
                    }
                    else -> skipped++
                }
            }
        }
        notes.activity.record(ActivityKind.IMPORTED, "${v.name}: $added new, $updated updated", detail = if (ids.isNotEmpty()) "${ids.size} attachments" else null)
        return VaultReport(v.name, added, updated, skipped, v.folders.size + 1, ids.size, problems, root)
    }
}
