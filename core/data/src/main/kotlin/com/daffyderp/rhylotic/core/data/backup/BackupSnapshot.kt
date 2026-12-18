package com.daffyderp.rhylotic.core.data.backup

/**
 * Everything Rhylotic stores, as plain data. This is what a backup holds and
 * what a restore writes back. Trashed notes and folders are included.
 */
data class BackupSnapshot(
    val notes: List<BackupNote>,
    val folders: List<BackupFolder>,
    val versions: List<BackupVersion>,
    val createdAt: Long = System.currentTimeMillis(),
    val appVersion: String = "",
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
)

data class BackupFolder(
    val id: String,
    val name: String,
    val parentId: String?,
    val color: Int,
    val createdAt: Long,
    val trashedAt: Long?,
)

data class BackupVersion(
    val noteId: String,
    val title: String,
    val body: String,
    val savedAt: Long,
)
