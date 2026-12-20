package com.daffyderp.rhylotic.core.data.importer

import org.json.JSONObject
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
    val versions: Int = 0,
    val templates: Int = 0,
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
    val versions: Int = 0,
    val templates: Int = 0,
    /** Versions saved while "encrypt everything" was on can't be read without the old vault. */
    val encryptedVersionsSkipped: Int = 0,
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

    /** Rhylotic's Templates folder; Libraries 2 templates are imported into it. */
    private val templatesFolderId = com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID

    /**
     * Folders that are live in Libraries 2: not trashed, under a live parent, and
     * not in a deleted notebook. Trashed folders aren't recreated; their notes
     * arrive in the trash.
     */
    private fun liveFolders(p: Libraries2Package): Set<String> {
        val byKey = p.folders.associateBy { it.key }
        val deletedNotebooks = p.notebooks.filter { it.deleted }.map { it.id }.toSet()
        fun live(key: String?, depth: Int = 0): Boolean {
            val f = key?.let(byKey::get) ?: return false
            if (f.trashedAt != null || f.notebookId in deletedNotebooks || depth > 64) return false
            return f.parentKey == null || live(f.parentKey, depth + 1)
        }
        return p.folders.filter { live(it.key) }.map { it.key }.toSet()
    }

    /** When a note's folder or notebook is gone in Libraries 2, the note belongs in the trash. */
    private fun effectiveTrash(n: L2Note, p: Libraries2Package, live: Set<String>, now: Long): Long? {
        n.trashedAt?.let { return it }
        val folderGone = n.folderKey != null && n.folderKey !in live
        val notebookGone = n.notebookId != null && p.notebooks.any { it.id == n.notebookId && it.deleted }
        return if (folderGone || notebookGone) {
            p.folders.firstOrNull { it.key == n.folderKey }?.trashedAt ?: now
        } else null
    }

    suspend fun preview(p: Libraries2Package): ImportPreview {
        val live = liveFolders(p)
        val readable = p.notes.filter { !it.locked }
        return ImportPreview(
            notes = readable.size,
            alreadyImported = readable.count { notes.getNote(noteId(it.key)) != null },
            folders = live.size + notebookFolders(p).size,
            attachments = p.attachments.count { !it.encrypted && it.bytes != null },
            lockedNotes = p.notes.count { it.locked },
            encryptedAttachments = p.attachments.count { it.encrypted },
            trashedNotes = readable.count { effectiveTrash(it, p, live, 0L) != null },
            versions = p.versions.count { v -> readable.any { it.key == v.noteKey } },
            templates = p.templates.size,
        )
    }

    /** Libraries 2 notebooks become top-level folders, but only when there was more than one live notebook. */
    private fun notebookFolders(p: Libraries2Package): List<L2Notebook> = p.notebooks.filter { !it.deleted }.let { if (it.size > 1) it else emptyList() }

    /** Libraries 2 locked notes in the package that could be opened with its PIN. */
    fun lockedCount(p: Libraries2Package): Int = p.notes.count { it.locked && it.lockPayload != null }

    /**
     * Opens Libraries 2 locked notes with [vaultKey] (from its PIN or recovery key) and brings
     * them in locked again under Rhylotic's vault, which must be open. Folders must already be
     * imported (run [import] first). Returns how many came across; ones that don't open are skipped.
     */
    suspend fun importLocked(p: Libraries2Package, vaultKey: ByteArray, locks: com.daffyderp.rhylotic.core.data.LockRepository, now: Long = System.currentTimeMillis()): Int {
        if (!locks.isOpen) return 0
        val nbFolders = notebookFolders(p).associateBy { it.id }
        val live = liveFolders(p)
        var count = 0
        for (n in p.notes) {
            val payload = n.lockPayload ?: continue
            if (notes.getNote(noteId(n.key))?.locked == true) { count++; continue } // already brought in
            val u = Libraries2Vault.open(vaultKey, payload) ?: continue
            var body = u.body
            for ((k, v) in u.props) {
                if (k == "locked") continue
                val value = when (v) {
                    null, JSONObject.NULL -> null
                    is org.json.JSONArray -> com.daffyderp.rhylotic.core.model.PropValue.Many((0 until v.length()).map { v.opt(it).toString() })
                    else -> com.daffyderp.rhylotic.core.model.PropValue.One(v.toString())
                }
                if (value != null) body = com.daffyderp.rhylotic.core.model.Props.write(body, k, value)
            }
            val folder = n.folderKey?.takeIf { it in live }?.let(::folderId) ?: n.notebookId?.takeIf { it in nbFolders && n.folderKey == null }?.let(::notebookFolderId)
            val created = n.createdAt ?: n.updatedAt ?: now
            val note = Note(
                id = noteId(n.key), title = u.title.ifBlank { n.title }, body = body, folderId = folder, tags = u.tags,
                pinned = false, favorite = n.favorite, createdAt = created, updatedAt = n.updatedAt ?: created, trashedAt = effectiveTrash(n, p, live, now),
            )
            notes.save(note, sourceId = sourceId(n.key))
            if (locks.lock(note.id, n.lockHideTitle)) count++
        }
        if (count > 0) notes.activity.record(com.daffyderp.rhylotic.core.data.ActivityKind.IMPORTED, if (count == 1) "1 locked note" else "$count locked notes")
        return count
    }

    suspend fun import(p: Libraries2Package, now: Long = System.currentTimeMillis()): ImportReport {
        val nbFolders = notebookFolders(p).associateBy { it.id }
        val live = liveFolders(p)
        var added = 0; var updated = 0; var unchanged = 0; var versions = 0
        db.withTransaction {
            for (nb in nbFolders.values) {
                db.folders().upsert(FolderEntity(notebookFolderId(nb.id), nb.name, null, 0, now, null))
            }
            for (f in p.folders) {
                if (f.key !in live) continue
                val parent = f.parentKey?.let(::folderId) ?: f.notebookId?.takeIf { it in nbFolders }?.let(::notebookFolderId)
                // A collection changed in Rhylotic since the last import is kept.
                val before = db.folders().get(folderId(f.key))
                val existing = before?.collection
                // So is a manuscript made of it (Libraries 2 has no manuscripts to bring).
                db.folders().upsert(FolderEntity(folderId(f.key), f.name, parent, before?.color ?: 0, f.createdAt ?: now, null, existing ?: f.collection, before?.manuscript, before?.icon))
            }
            for (n in p.notes) {
                if (n.locked) continue
                val trashedAt = effectiveTrash(n, p, live, now)
                val folder = n.folderKey?.takeIf { it in live }?.let(::folderId)
                    ?: n.notebookId?.takeIf { it in nbFolders && n.folderKey == null }?.let(::notebookFolderId)
                val created = n.createdAt ?: n.updatedAt ?: now
                val note = Note(
                    id = noteId(n.key), title = n.title, body = n.body, folderId = folder, tags = n.tags,
                    pinned = false, favorite = n.favorite, createdAt = created, updatedAt = n.updatedAt ?: created,
                    trashedAt = trashedAt,
                )
                val existing = notes.getNote(note.id)
                when {
                    existing == null -> {
                        notes.save(note, sourceId = sourceId(n.key)); added++
                        // Version history comes with a note the first time it's imported.
                        val vs = p.versions.filter { it.noteKey == n.key }
                        if (vs.isNotEmpty()) {
                            db.notes().insertVersions(vs.map { com.daffyderp.rhylotic.core.database.NoteVersionEntity(noteId = note.id, title = it.title, body = it.body, savedAt = it.at) })
                            versions += vs.size
                        }
                    }
                    // Newer in Libraries 2 than what was imported last time, and not edited in Rhylotic since.
                    note.updatedAt > existing.updatedAt -> {
                        notes.save(note.copy(pinned = existing.pinned, favorite = existing.favorite || note.favorite, archivedAt = existing.archivedAt), sourceId = sourceId(n.key)); updated++
                    }
                    else -> unchanged++
                }
            }
            if (p.templates.isNotEmpty()) {
                if (db.folders().get(templatesFolderId) == null) {
                    db.folders().upsert(FolderEntity(templatesFolderId, "Templates", null, 0, now, null))
                }
                for (t in p.templates) {
                    val id = "l2tpl:" + t.name.trim().lowercase()
                    if (notes.getNote(id) == null) {
                        val md = com.daffyderp.rhylotic.core.model.TemplateEngine.toNoteBody(
                            com.daffyderp.rhylotic.core.model.NoteTemplate(id, t.name, t.description, t.newTitle, t.body, t.props),
                        )
                        notes.save(Note(id, t.name, md, templatesFolderId, emptyList(), false, false, now, now), sourceId = "libraries2-template:${t.name}")
                    }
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
        notes.activity.record(
            com.daffyderp.rhylotic.core.data.ActivityKind.IMPORTED,
            "$added new, $updated updated",
            detail = if (files > 0) "$files attachments" else null,
        )
        return ImportReport(
            added = added, updated = updated, unchanged = unchanged,
            folders = live.size + nbFolders.size, attachments = files,
            lockedSkipped = p.notes.filter { it.locked }.map { it.title.ifBlank { "Locked note" } },
            encryptedAttachmentsSkipped = p.attachments.count { it.encrypted },
            versions = versions,
            templates = p.templates.size,
            encryptedVersionsSkipped = p.encryptedVersions,
        )
    }
}
