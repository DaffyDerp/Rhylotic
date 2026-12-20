package com.daffyderp.rhylotic.core.data.backup

/**
 * Everything Rhylotic stores, as plain data. This is what a backup holds and
 * what a restore writes back. Trashed notes and folders are included.
 */
data class BackupSnapshot(
    val notes: List<BackupNote>,
    val folders: List<BackupFolder>,
    val versions: List<BackupVersion>,
    /** Attachment records; their bytes travel next to the JSON in the zip as attachments/<id>. */
    val attachments: List<BackupAttachment> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val appVersion: String = "",
    /** The locked-notes vault: the key wrapped by the lock password (never the key itself). */
    val vault: String? = null,
    /** Margin comments (they never live in a note's text, so they travel on their own). */
    val comments: List<BackupComment> = emptyList(),
) {
    val activeNoteCount: Int get() = notes.count { it.trashedAt == null }
}

data class BackupNote(
    val id: String,
    val title: String,
    val body: String,
    val folderId: String?,
    /** Explicit tags only; inline #tags are recomputed from the body on restore. */
    val tags: List<String>,
    val pinned: Boolean,
    val favorite: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val trashedAt: Long?,
    val sourceId: String?,
    /** Sealed contents of a locked note (opens only with the vault in [BackupSnapshot.vault]). */
    val lockPayload: String? = null,
    /** Archived (out of lists, in Archive). */
    val archivedAt: Long? = null,
)

data class BackupFolder(
    val id: String,
    val name: String,
    val parentId: String?,
    val color: Int,
    val createdAt: Long,
    val trashedAt: Long?,
    /** The collection definition (JSON), when the folder is a collection. */
    val collection: String? = null,
    /** The manuscript plan (JSON), when the folder is a manuscript. */
    val manuscript: String? = null,
    /** The folder's icon; its colour is [color]. */
    val icon: String? = null,
)

data class BackupAttachment(
    val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val createdAt: Long,
    val sourceId: String?,
)

data class BackupComment(
    val noteId: String,
    val quote: String,
    val start: Int,
    val body: String,
    val createdAt: Long,
    val resolvedAt: Long?,
)

data class BackupVersion(
    val noteId: String,
    val title: String,
    val body: String,
    val savedAt: Long,
    /** A named snapshot (never pruned). */
    val name: String? = null,
)
