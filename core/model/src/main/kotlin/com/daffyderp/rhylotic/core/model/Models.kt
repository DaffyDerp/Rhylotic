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
    /** Set when the note is locked: its sealed contents. The body is then empty. */
    val lockPayload: String? = null,
    /** Set when the note is archived: out of lists and search by default, still in Archive. */
    val archivedAt: Long? = null,
) {
    val displayTitle: String get() = title.ifBlank { "Untitled" }
    val locked: Boolean get() = lockPayload != null
    val archived: Boolean get() = archivedAt != null

    /** Explicit tags first, then inline ones, case-insensitively de-duplicated. */
    val allTags: List<String> get() = (tags + inlineTags).distinctBy { it.lowercase() }
}

/**
 * What the notes list shows for one note: no body, just a short preview, so
 * scrolling thousands of notes never loads their full text.
 */
data class NoteSummary(
    val id: String,
    val title: String,
    val preview: String,
    val folderId: String?,
    val pinned: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val tags: List<String>,
    /** Starred: shown in Favourites. */
    val favorite: Boolean = false,
    /** From the note's front matter ([NoteLooks]): its icon and colour keys and status label. */
    val icon: String? = null,
    val color: String? = null,
    val status: String? = null,
    val archived: Boolean = false,
) {
    val displayTitle: String get() = title.ifBlank { "Untitled" }

    companion object {
        /** Length of the stored preview: enough for two lines on a wide phone. */
        const val PREVIEW_CHARS = 200
    }
}

data class Folder(
    val id: String,
    val name: String,
    val parentId: String?,
    /** 0 for none, else a curated colour ([NoteTint.index]). */
    val color: Int,
    val createdAt: Long,
    /** One of [NoteIcons.KEYS], or null for the plain folder. */
    val icon: String? = null,
)

/** A saved snapshot of a note, used for version history. */
data class NoteVersion(
    val id: Long,
    val noteId: String,
    val title: String,
    val body: String,
    val savedAt: Long,
    /** A snapshot named by the writer ("before the big rewrite"): never pruned. */
    val name: String? = null,
)

enum class NoteSort(val label: String) {
    UPDATED("Last edited"),
    CREATED("Date created"),
    TITLE("Title"),
    /** Longest first. */
    WORDS("Word count"),
    /** A manuscript's own order (its binder's), offered only in a manuscript's folders. */
    MANUAL("Manuscript order"),
}

/** How the notes list lays out its notes: full cards, one line each, or a grid of cards with pictures. */
enum class NoteView(val label: String) {
    LIST("List"),
    COMPACT("Compact"),
    CARDS("Cards"),
}

enum class ThemeChoice(val label: String) {
    LIGHT("Paper"),
    DARK("Ink"),
    /** Stored as NIGHT (its old name was Night garden); shown as Lamplight. */
    NIGHT("Lamplight"),
    SEPIA("Sepia"),
    SLATE("Slate"),
    FOREST("Forest"),
    MIDNIGHT("Midnight"),
    CONTRAST("High contrast"),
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
    /** "Lock Rhylotic": the lock password (or fingerprint) opens the app. */
    val appLock: Boolean = false,
    /** Look and handling the person chose (accents, app icon, swipes, dock, toolbar, hints seen). */
    val custom: Customisation = Customisation(),
)
