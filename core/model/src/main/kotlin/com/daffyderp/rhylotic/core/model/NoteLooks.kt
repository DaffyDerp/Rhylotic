package com.daffyderp.rhylotic.core.model

/**
 * What a note carries in its front matter about how it looks and where it stands, so it travels
 * with the note (backups, exports, other Markdown apps read them as plain properties):
 *
 *     icon: leaf            one of the icon picker's names (RhyIcons)
 *     color: sage           one of the curated colours ([NoteTint] keys)
 *     status: Draft         a status label: Idea, Draft, Revising, Done, or any word of the writer's own
 *     font: sans            per-note appearance: serif, sans or mono
 *     font-size: 115        per cent of the reading size
 *     width: narrow         narrow, normal or wide page
 *     line-height: airy     tight, normal or airy lines
 *     paper: laid           a texture behind the page: none, laid or cotton
 */
object NoteLooks {
    const val ICON = "icon"
    const val COLOR = "color"
    const val STATUS = "status"
    const val FONT = "font"
    const val SIZE = "font-size"
    const val WIDTH = "width"
    const val LINE_HEIGHT = "line-height"
    const val PAPER = "paper"

    /** The looks and status, read from [md]'s front matter (cheap: only the leading block is read). */
    data class Looks(val icon: String? = null, val color: String? = null, val status: String? = null)

    fun read(md: String): Looks {
        if (!md.startsWith("---") && !md.startsWith("\uFEFF---")) return Looks()
        val p = Props.read(md)
        fun one(k: String) = (p[k] as? PropValue.One)?.value?.trim()?.takeIf { it.isNotEmpty() }
        return Looks(
            icon = one(ICON)?.lowercase()?.takeIf { it in NoteIcons.KEYS },
            color = one(COLOR)?.lowercase()?.takeIf { NoteTint.of(it) != null },
            status = one(STATUS)?.let(NoteStatus::tidy),
        )
    }

    /** Sets (or with null, removes) one key, leaving every other line and the text as they were. */
    fun write(md: String, key: String, value: String?): String = Props.write(md, key, value?.trim()?.takeIf { it.isNotEmpty() }?.let { PropValue.One(it) })

    fun setIcon(md: String, icon: String?) = write(md, ICON, icon)
    fun setColor(md: String, color: String?) = write(md, COLOR, color)
    fun setStatus(md: String, status: String?) = write(md, STATUS, status?.let(NoteStatus::tidy))

    /** The per-note appearance (More → Appearance), or [NoteAppearance.NONE]. */
    fun appearance(md: String): NoteAppearance {
        if (!md.startsWith("---") && !md.startsWith("\uFEFF---")) return NoteAppearance.NONE
        val p = Props.read(md)
        fun one(k: String) = (p[k] as? PropValue.One)?.value?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        return NoteAppearance(
            font = one(FONT)?.let { f -> FontChoice.entries.firstOrNull { it.name.equals(f, true) || it.label.equals(f, true) } },
            sizePercent = one(SIZE)?.removeSuffix("%")?.trim()?.toIntOrNull()?.takeIf { it in NoteAppearance.SIZES.first()..NoteAppearance.SIZES.last() },
            width = one(WIDTH)?.let { w -> PageWidth.entries.firstOrNull { it.key == w } },
            lineSpacing = one(LINE_HEIGHT)?.let { l -> LineSpacing.entries.firstOrNull { it.key == l } },
            paper = one(PAPER)?.let { k -> NotePaper.entries.firstOrNull { it.key == k } },
        )
    }

    fun setAppearance(md: String, a: NoteAppearance): String {
        var out = write(md, FONT, a.font?.name?.lowercase())
        out = write(out, SIZE, a.sizePercent?.takeIf { it != 100 }?.toString())
        out = write(out, WIDTH, a.width?.takeIf { it != PageWidth.NORMAL }?.key)
        out = write(out, LINE_HEIGHT, a.lineSpacing?.takeIf { it != LineSpacing.NORMAL }?.key)
        return write(out, PAPER, a.paper?.takeIf { it != NotePaper.NONE }?.key)
    }
}

/** A note's own font, size, page width, line spacing and paper, over the app's choices; null means "as the app is set". */
data class NoteAppearance(
    val font: FontChoice? = null,
    val sizePercent: Int? = null,
    val width: PageWidth? = null,
    val lineSpacing: LineSpacing? = null,
    val paper: NotePaper? = null,
) {
    val isDefault: Boolean get() = font == null && (sizePercent == null || sizePercent == 100) && (width == null || width == PageWidth.NORMAL) &&
        (lineSpacing == null || lineSpacing == LineSpacing.NORMAL) && (paper == null || paper == NotePaper.NONE)
    val scale: Float get() = (sizePercent ?: 100) / 100f

    companion object {
        val NONE = NoteAppearance()
        /** The sizes offered, in per cent of the reading size. */
        val SIZES = listOf(85, 92, 100, 108, 115, 125, 140)
    }
}

/** How wide a note's page is, as a share of the reading measure (66 characters at Normal). */
enum class PageWidth(val key: String, val label: String, val factor: Float) {
    NARROW("narrow", "Narrow", 0.8f),
    NORMAL("normal", "Normal", 1f),
    WIDE("wide", "Wide", 1.3f),
}

/** How far apart a note's lines sit, as a share of the reading line height (1.55 em at Normal). */
enum class LineSpacing(val key: String, val label: String, val factor: Float) {
    TIGHT("tight", "Tight", 0.88f),
    NORMAL("normal", "Normal", 1f),
    AIRY("airy", "Airy", 1.18f),
}

/**
 * A texture drawn behind a note's page, under its words: Laid (the fine ribs and wider chain lines
 * of laid writing paper) or Cotton (soft mottling and stray fibres of rag paper). Kept faint enough
 * that every theme's text keeps its contrast.
 */
enum class NotePaper(val key: String, val label: String) {
    NONE("none", "None"),
    LAID("laid", "Laid"),
    COTTON("cotton", "Cotton"),
}

/** Status labels: four offered, any other word kept as the writer typed it. */
object NoteStatus {
    val BUILT_IN = listOf("Idea", "Draft", "Revising", "Done")

    /** "draft" → "Draft" for the built-in ones; a custom label is trimmed and kept, at most 24 characters. */
    fun tidy(s: String): String? {
        val t = s.trim().replace(Regex("\\s+"), " ").take(24).trim()
        if (t.isEmpty()) return null
        return BUILT_IN.firstOrNull { it.equals(t, ignoreCase = true) } ?: t
    }

    /** Which of the curated colours a status wears: the built-in ones fixed, a custom one by its letters. */
    fun tint(status: String): NoteTint = when (status.lowercase()) {
        "idea" -> NoteTint.GOLD
        "draft" -> NoteTint.SKY
        "revising" -> NoteTint.PLUM
        "done" -> NoteTint.SAGE
        // Manuscripts' own words (DESIGN §manuscripts) read the same way.
        "revised" -> NoteTint.PLUM
        "final" -> NoteTint.SAGE
        else -> NoteTint.entries[Math.floorMod(status.lowercase().hashCode(), NoteTint.entries.size)]
    }
}

/**
 * The curated colours a note or folder can wear. Each is a hue; the design system works out its
 * shade for every theme so that it reaches 3:1 against the page (marks, not text).
 */
enum class NoteTint(val key: String, val label: String, val argb: Long) {
    OXBLOOD("oxblood", "Oxblood", 0xFF9A3B3B),
    RUST("rust", "Rust", 0xFFB5602A),
    GOLD("gold", "Gold", 0xFFB08A1E),
    SAGE("sage", "Sage", 0xFF5B8A5E),
    TEAL("teal", "Teal", 0xFF2F8A86),
    SKY("sky", "Sky", 0xFF3E78B5),
    PLUM("plum", "Plum", 0xFF7D4E9E),
    ROSE("rose", "Rose", 0xFFB5517A),
    SLATE("slate", "Slate", 0xFF5E6B7A);

    /** The folder model keeps a colour as a number: 0 for none, else this tint's place plus one. */
    val index: Int get() = ordinal + 1

    companion object {
        fun of(key: String?): NoteTint? = key?.trim()?.lowercase()?.let { k -> entries.firstOrNull { it.key == k } }
        fun ofIndex(i: Int): NoteTint? = entries.getOrNull(i - 1)
    }
}

/** The icons a note or folder can wear, by the name kept in front matter; drawn from RhyIcons in the design system. */
object NoteIcons {
    val KEYS = listOf(
        "note", "folder", "book", "quill", "pen", "lightbulb", "star", "heart", "sprout", "home",
        "briefcase", "calendar", "tasks", "bell", "flag", "clock", "globe", "plane", "camera", "image",
        "music", "coffee", "chart", "code", "math", "quote", "key", "archive", "collections", "sketch",
    )
}
