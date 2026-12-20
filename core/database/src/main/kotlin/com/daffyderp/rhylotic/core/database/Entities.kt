package com.daffyderp.rhylotic.core.database

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notes",
    indices = [Index("folderId"), Index("updatedAt"), Index("trashedAt")],
)
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val folderId: String?,
    val pinned: Boolean,
    val favorite: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val trashedAt: Long?,
    /** Where the note came from, e.g. "libraries2:<old id>", so a repeated import doesn't duplicate it. */
    val sourceId: String?,
    /** Plain-text preview (NoteSummary.PREVIEW_CHARS), written on every save so the list never reads bodies. */
    @androidx.room.ColumnInfo(defaultValue = "") val preview: String = "",
    /** A locked note's sealed contents (NoteVault); its body is then stored empty. */
    @androidx.room.ColumnInfo(defaultValue = "NULL") val lockPayload: String? = null,
    /** Archived: out of lists and search by default (Archive shows them). */
    @androidx.room.ColumnInfo(defaultValue = "NULL") val archivedAt: Long? = null,
    /** Read from the front matter on every save (NoteLooks), so the list never reads bodies. */
    @androidx.room.ColumnInfo(defaultValue = "NULL") val icon: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "NULL") val color: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "NULL") val status: String? = null,
)

/**
 * A file attached to notes (a picture, a voice note, a PDF). Notes refer to it
 * in Markdown as `att:<id>`, e.g. `![Cover](att:abc)`. The bytes live in the
 * app's private files at [AttachmentFiles] `/<id>`.
 */
@Entity(tableName = "attachments")
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mime: String,
    val size: Long,
    val createdAt: Long,
    /** Where it came from, e.g. "libraries2:<old id>", so a re-import replaces rather than duplicates. */
    val sourceId: String?,
)

/**
 * A rename whose links haven't been dealt with yet. Written as soon as a new
 * title is saved and cleared once the user updates or keeps the old links, so
 * a rename survives the app being stopped or killed mid-edit.
 */
@Entity(
    tableName = "pending_renames",
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
)
data class PendingRenameEntity(
    @PrimaryKey val noteId: String,
    /** The title other notes link to (the first one, across several renames). */
    val oldTitle: String,
    val newTitle: String,
    val createdAt: Long,
)

/** A note that may carry a reminder in its front matter. */
data class ReminderRow(val id: String, val title: String, val body: String)

/** List projection: everything a list row needs, nothing more. */
data class NoteListRow(
    val id: String,
    val title: String,
    val preview: String,
    val folderId: String?,
    val pinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    /** Tags joined by spaces (explicit first), or null. */
    val tagLine: String?,
    val favorite: Boolean = false,
    val icon: String? = null,
    val color: String? = null,
    val status: String? = null,
    val archivedAt: Long? = null,
)

/** One full-text match with its FTS4 matchinfo('pcnalx') blob, used for ranking. */
/** What search operators need to know about a note, without its text. */
data class NoteFacet(
    val id: String,
    val folderId: String?,
    val pinned: Boolean,
    val updatedAt: Long,
    val locked: Boolean,
    val favorite: Boolean = false,
    val archived: Boolean = false,
    val status: String? = null,
)

data class SearchMatch(
    val id: String,
    val updatedAt: Long,
    val info: ByteArray,
    val folderId: String? = null,
)

/** A short passage around the match, with matched words between \u0001 and \u0002. */
data class SearchSnippet(val id: String, val snippet: String)

/** Full-text index over notes; Room keeps it in sync with [NoteEntity] through triggers. */
@Fts4(contentEntity = NoteEntity::class)
@Entity(tableName = "notes_fts")
data class NoteFtsEntity(val title: String, val body: String)

@Entity(tableName = "folders", indices = [Index("parentId")])
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val parentId: String?,
    val color: Int,
    val createdAt: Long,
    val trashedAt: Long?,
    /** Collection definition (Libraries 2's JSON shape) when the folder is a collection. */
    val collection: String? = null,
    /** Manuscript plan (chapter and scene order, research folder) when the folder is a manuscript. */
    val manuscript: String? = null,
    /** The folder's icon (NoteIcons key); its colour is [color] (0 none, else NoteTint.index). */
    @androidx.room.ColumnInfo(defaultValue = "NULL") val icon: String? = null,
)

@Entity(
    tableName = "note_tags",
    primaryKeys = ["noteId", "tag"],
    indices = [Index("tag")],
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
)
data class NoteTagEntity(
    val noteId: String,
    val tag: String,
    /** True when derived from a `#tag` in the body (recomputed on every save); false when added explicitly. */
    @androidx.room.ColumnInfo(defaultValue = "0") val isInline: Boolean = false,
)

/** Outgoing `[[wiki links]]`, stored by lower-cased target title so renames and the Web map can find them. */
@Entity(
    tableName = "note_links",
    primaryKeys = ["fromId", "toTitleKey"],
    indices = [Index("toTitleKey")],
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["fromId"], onDelete = ForeignKey.CASCADE)],
)
data class NoteLinkEntity(val fromId: String, val toTitleKey: String)

@Entity(
    tableName = "note_versions",
    indices = [Index("noteId")],
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
)
data class NoteVersionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: String,
    val title: String,
    val body: String,
    val savedAt: Long,
    /** A snapshot the writer named: never pruned. */
    @androidx.room.ColumnInfo(defaultValue = "NULL") val name: String? = null,
)

/**
 * A comment in the margin of a note. It never changes the note's text: it is anchored to the words
 * it is about ([quote]) near where they were ([start]), and re-found as the text around them moves.
 */
@Entity(
    tableName = "note_comments",
    indices = [Index("noteId")],
    foreignKeys = [ForeignKey(NoteEntity::class, ["id"], ["noteId"], onDelete = ForeignKey.CASCADE)],
)
data class CommentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: String,
    val quote: String,
    val start: Int,
    val body: String,
    val createdAt: Long,
    val resolvedAt: Long? = null,
)

data class NoteWithTags(
    @androidx.room.Embedded val note: NoteEntity,
    @androidx.room.Relation(parentColumn = "id", entityColumn = "noteId")
    val tags: List<NoteTagEntity>,
)

/** One line of the local activity log (never synced; kept out of backups). */
@Entity(tableName = "activity_log", indices = [androidx.room.Index("at"), androidx.room.Index("noteId")])
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val at: Long,
    /** created, edited, trashed, restored, deleted, emptied, imported, backed-up, restored-backup */
    val kind: String,
    val noteId: String?,
    val title: String,
    val detail: String? = null,
)

/** A note and the text from its first `att:` reference on (the notes list's card pictures). */
data class NoteRefRow(val id: String, val ref: String)
