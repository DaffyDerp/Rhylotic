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
        wikiLink.findAll(withoutCode(md)).map { it.groupValues[1].trim() }
            .filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.toList()

    /** Inline `#tags`; pure numbers (like `#1`) are not tags. */
    fun inlineTags(md: String): List<String> =
        inlineTag.findAll(withoutCode(md)).map { it.groupValues[1].trimEnd('/', '-') }
            .filter { it.isNotEmpty() && !it.all(Char::isDigit) }
            .distinctBy { it.lowercase() }.toList()

    /** A one-line plain-text preview for note lists. */
    fun preview(md: String, max: Int = 140): String {
        val text = md.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("```") && it != "---" }
            .joinToString(" ") { line ->
                line.replace(Regex("^#{1,6}\\s+"), "")
                    .replace(Regex("^[-*+]\\s+(\\[[ xX]]\\s+)?"), "")
                    .replace(Regex("^>\\s?"), "")
            }
            .replace(wikiLink) { it.groupValues[1] }
            .replace(Regex("""!?\[([^\]]*)]\([^)]*\)"""), "$1")
            .replace(Regex("[*_~`]"), "")
        return if (text.length <= max) text else text.take(max - 1).trimEnd() + "…"
    }

    /** Word count that ignores Markdown punctuation. */
    fun wordCount(md: String): Int =
        Regex("""[\p{L}\p{N}'’]+""").findAll(md).count()
}
