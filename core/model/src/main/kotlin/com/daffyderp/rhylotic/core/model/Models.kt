package com.daffyderp.rhylotic.core.model

/**
 * A single note. [body] is Markdown; timestamps are epoch milliseconds.
 * [tags] are the tags the user added explicitly. [inlineTags] are derived from
 * `#words` in the body on every save and are never stored as explicit tags.
 */
data class Note(
    val id: String,
    val title: String,
    val body: String,
    val folderId: String?,
    val tags: List<String>,
    val pinned: Boolean,
    val favorite: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val trashedAt: Long? = null,
    val inlineTags: List<String> = emptyList(),
) {
    val displayTitle: String get() = title.ifBlank { "Untitled" }

    /** Explicit tags first, then inline ones, case-insensitively de-duplicated. */
    val allTags: List<String> get() = (tags + inlineTags).distinctBy { it.lowercase() }
}

data class Folder(
    val id: String,
    val name: String,
    val parentId: String?,
    val color: Int,
    val createdAt: Long,
)

/** A saved snapshot of a note, used for version history. */
data class NoteVersion(
    val id: Long,
    val noteId: String,
    val title: String,
    val body: String,
    val savedAt: Long,
)

enum class NoteSort(val label: String) {
    UPDATED("Last edited"),
    CREATED("Date created"),
    TITLE("Title"),
}

enum class ThemeChoice(val label: String) {
    LIGHT("Light"),
    DARK("Ink"),
    NIGHT("Night garden"),
    SYSTEM("Follow system"),
}

enum class FontChoice(val label: String) {
    SERIF("Serif"),
    SANS("Sans"),
    MONO("Mono"),
}

data class UserSettings(
    val theme: ThemeChoice = ThemeChoice.LIGHT,
    val font: FontChoice = FontChoice.SERIF,
    val sort: NoteSort = NoteSort.UPDATED,
    val onboarded: Boolean = false,
)
