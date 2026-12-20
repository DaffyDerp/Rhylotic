package com.daffyderp.rhylotic.core.model

/** Small, pure Markdown helpers shared by the editor, search and the importer. */
object Markdown {
    private val wikiLink = Regex("""\[\[([^\]|#^\n]+)(?:[#^][^\]|\n]*)?(?:\|[^\]\n]*)?]]""")
    private val inlineTag = Regex("""(?<![\w/&#])#([\p{L}\p{N}_][\p{L}\p{N}_/-]*)""")
    private val fence = Regex("""(^|\n)(```|~~~)[^\n]*\n[\s\S]*?(\n\2[^\n]*|$)""")
    private val inlineCode = Regex("`[^`\n]*`")

    /** Code blocks and inline code are blanked out so links and tags inside them are ignored. */
    private fun withoutCode(md: String): String =
        md.replace(fence) { m -> m.value.replace(Regex("[^\n]"), " ") }
            .replace(inlineCode) { m -> " ".repeat(m.value.length) }

    /** Titles referenced with `[[Title]]`, `[[Title|alias]]` or `[[Title#heading]]`, in order, without duplicates. */
    fun wikiLinks(md: String): List<String> =
        wikiLink.scan(withoutCode(md)).map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.toList()

    /**
     * Renames inline `#old` to `#new` wherever it is a tag (not in code), keeping any trailing `/`
     * or `-`; nested tags follow (`#old/sub` becomes `#new/sub`). Case doesn't matter for matching.
     */
    fun renameInlineTag(md: String, old: String, new: String): String {
        val o = old.removePrefix("#"); val n = new.removePrefix("#")
        if (o.isEmpty() || n.isEmpty()) return md
        val sb = StringBuilder(md)
        var shift = 0
        for (m in inlineTag.scan(withoutCode(md))) {
            val g = m.groups[1] ?: continue
            val tag = g.value.trimEnd('/', '-')
            val replacement = when {
                tag.equals(o, ignoreCase = true) -> n + g.value.substring(tag.length)
                tag.lowercase().startsWith(o.lowercase() + "/") -> n + g.value.substring(o.length)
                else -> continue
            }
            sb.replace(g.range.first + shift, g.range.last + 1 + shift, replacement)
            shift += replacement.length - g.value.length
        }
        return sb.toString()
    }

    /** Inline `#tags`; pure numbers (like `#1`) are not tags. */
    fun inlineTags(md: String): List<String> =
        inlineTag.scan(withoutCode(md)).map { it.groupValues[1].trimEnd('/', '-') }
            .filter { it.isNotEmpty() && !it.all(Char::isDigit) }
            .distinctBy { it.lowercase() }.toList()

    /**
     * A one-line plain-text preview for note lists. If the text opens with a
     * heading that just repeats [title], that heading is skipped.
     */
    fun preview(md: String, max: Int = 140, title: String? = null): String {
        // Front matter (a cover, a reminder) is the note's settings, not its words.
        val lines = md.replaceFirst(frontMatter, "").lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        val first = lines.firstOrNull()
        if (title != null && first != null && first.startsWith("#") &&
            first.trimStart('#').trim().equals(title.trim(), ignoreCase = true)
        ) lines.removeAt(0)
        val text = lines.asSequence()
            .filter { !it.startsWith("```") && it != "---" }
            .joinToString(" ") { line ->
                line.replace(Regex("^#{1,6}\\s+"), "")
                    .replace(Regex("^[-*+]\\s+(\\[[ xX]]\\s+)?"), "")
                    .replace(Regex("^>\\s?"), "")
            }
            .replace(wikiLink) { it.groupValues[1] }
            .replace(Regex("""!?\[([^\]]*)]\([^)]*\)"""), "$1")
            .replace(Regex("""</?(?:u|mark)(?:\s[^>]*)?>"""), "")
            .replace("==", "")
            .replace(Regex("[*_~`]"), "")
        return if (text.length <= max) text else text.take(max - 1).trimEnd() + "…"
    }

    private val linkWithParts = Regex("""(!?)\[\[([^\]|#^\n]+)([#^][^\]|\n]*)?(\|[^\]\n]*)?]]""")

    /** Character ranges of fenced code blocks and inline code, where links are just text. */
    private fun codeRanges(md: String): List<IntRange> =
        (fence.scan(md).map { it.range } + inlineCode.scan(md).map { it.range }).toList()

    /**
     * Points every link to [oldTitle] at [newTitle]: `[[Old]]`, `[[Old|alias]]`,
     * `[[Old#heading]]`, `[[Old#heading|alias]]` and embeds `![[Old]]`. Matching
     * ignores case and surrounding spaces; headings and aliases are kept; links
     * inside code are left alone.
     */
    fun renameLinks(md: String, oldTitle: String, newTitle: String): String {
        val key = oldTitle.trim()
        if (key.isEmpty() || newTitle.isBlank()) return md
        val code = codeRanges(md)
        return linkWithParts.replace(md) { m ->
            val target = m.groupValues[2].trim()
            if (!target.equals(key, ignoreCase = true) || code.any { m.range.first in it }) m.value
            else "${m.groupValues[1]}[[${newTitle.trim()}${m.groupValues[3]}${m.groupValues[4]}]]"
        }
    }

    private val frontMatter = Regex("^---\\n([\\s\\S]*?)\\n---\\n?")
    private val coverLine = Regex("^cover:\\s*[\"']?(att:[\\w.-]+)[\"']?\\s*$", RegexOption.MULTILINE)

    /** The note's cover picture (`cover: att:<id>` in its front matter), or null. */
    fun coverOf(md: String): String? {
        val block = frontMatterBlock(md)
        return if (block.isEmpty()) null else frontMatter.find(block)?.groupValues?.get(1)?.let { coverLine.find(it)?.groupValues?.get(1) }
    }

    /**
     * The front matter at the top of [md], from its opening `---` through its closing one (the part
     * [coverOf] reads), or "" if there is none. It reads only that far, so it is cheap at every
     * keystroke; a screen can remember the cover keyed on this instead of on the whole text.
     */
    fun frontMatterBlock(md: String): String {
        if (!md.startsWith("---\n")) return ""
        // Front matter that never closes is not front matter: look for its close only so far, so a
        // note that opens with a stray `---` costs nothing per keystroke however long it is.
        val close = md.indexOf("\n---", 4).takeIf { it in 0..FRONT_MATTER_REACH } ?: -1
        return if (close < 0) "" else md.substring(0, close + 4)
    }

    /** The furthest into a note front matter's closing `---` is looked for (about 200 lines of properties). */
    const val FRONT_MATTER_REACH = 16_384

    /**
     * Sets or removes the cover in the front matter, creating or dropping the
     * front-matter block as needed and leaving other properties untouched.
     */
    fun setCover(md: String, cover: String?): String {
        val m = frontMatter.find(md)
        if (m == null) return if (cover == null) md else "---\ncover: $cover\n---\n$md"
        val others = m.groupValues[1].lines().filterNot { it.trimStart().startsWith("cover:") }.filter { it.isNotBlank() }
        val lines = if (cover == null) others else listOf("cover: $cover") + others
        val rest = md.substring(m.range.last + 1)
        return if (lines.isEmpty()) rest else "---\n" + lines.joinToString("\n") + "\n---\n" + rest
    }

    /** Word count that ignores Markdown punctuation and front matter. */
    fun wordCount(md: String): Int = WORD.countIn(md.replaceFirst(frontMatter, ""))

    private val WORD = Regex("""[\p{L}\p{N}'’]+""")
}
