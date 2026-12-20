package com.daffyderp.rhylotic.core.model

/**
 * A note as plain words, for sharing into a message or an email: the Markdown marks taken out and
 * what they meant kept (a bullet as •, a task as ☐ or ☑, a link as its words, a web link with its
 * address after it). Front matter, block ids and picture markup go; the title leads.
 */
object PlainText {
    private val frontMatter = Regex("^---\\n[\\s\\S]*?\\n---\\n?")
    private val fence = Regex("^\\s*(```|~~~)")
    private val heading = Regex("^#{1,6}\\s+")
    private val task = Regex("^(\\s*)[-*+]\\s+\\[([ xX])]\\s+")
    private val bullet = Regex("^(\\s*)[-*+]\\s+")
    private val quote = Regex("^\\s*>\\s?")
    private val rule = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
    private val blockId = Regex("\\s\\^[a-z0-9][a-z0-9-]{0,31}\\s*$")
    private val footnoteDef = Regex("^\\[\\^([^\\]\\s]+)]:\\s*")
    private val inlineField = Regex("""\s*\[[\w-]+::\s*[^\]\n]*]""")
    private val picture = Regex("""!\[([^\]\n]*)]\([^)\n]*\)""")
    private val embed = Regex("""!\[\[([^\]|#\n]+)[^\]\n]*]]""")
    private val wiki = Regex("""\[\[([^\]|\n]+?)(?:\|([^\]\n]+))?]]""")
    private val link = Regex("""\[([^\]\n]+)]\(([^)\s]+)\)""")
    private val emphasis = listOf(
        Regex("""\*\*([^*\n]+)\*\*"""), Regex("""__([^_\n]+)__"""), Regex("""~~([^~\n]+)~~"""), Regex("""==([^=\n]+)=="""),
        Regex("""(?<![\w*])\*([^*\n]+)\*(?!\w)"""), Regex("""(?<![\w_])_([^_\n]+)_(?!\w)"""), Regex("""`([^`\n]+)`"""),
    )
    private val footnoteRef = Regex("""\[\^([^\]\s]+)](?!:)""")

    fun of(title: String, md: String): String {
        val body = md.replace("\r\n", "\n").replaceFirst(frontMatter, "")
        val out = StringBuilder()
        if (title.isNotBlank()) out.append(title.trim()).append("\n\n")
        var inCode = false
        val lines = body.split("\n")
        // A first heading that only repeats the title isn't said twice.
        val skip = lines.indexOfFirst { it.isNotBlank() }.takeIf { i -> i >= 0 && heading.containsMatchIn(lines[i]) && lines[i].replace(heading, "").trim().equals(title.trim(), ignoreCase = true) }
        for ((i, raw) in lines.withIndex()) {
            if (i == skip) continue
            if (fence.containsMatchIn(raw)) { inCode = !inCode; continue }
            if (inCode) { out.append(raw).append('\n'); continue }
            var line = raw.replace(blockId, "")
            line = when {
                rule.matches(line) -> "———"
                heading.containsMatchIn(line) -> line.replace(heading, "")
                task.containsMatchIn(line) -> task.replace(line) { m -> m.groupValues[1] + if (m.groupValues[2] == " ") "☐ " else "☑ " }.replace(inlineField, "")
                bullet.containsMatchIn(line) -> bullet.replace(line) { m -> m.groupValues[1] + "• " }
                quote.containsMatchIn(line) -> line.replace(quote, "")
                footnoteDef.containsMatchIn(line) -> footnoteDef.replace(line) { m -> "[${m.groupValues[1]}] " }
                else -> line
            }
            out.append(inline(line)).append('\n')
        }
        return out.toString().replace(Regex("\n{3,}"), "\n\n").trim() + "\n"
    }

    /** The words of one line, its marks taken out. */
    fun inline(text: String): String {
        var t = text
            .replace(embed) { it.groupValues[1].trim() }
            .replace(picture) { m -> m.groupValues[1].takeIf { it.isNotBlank() }?.let { "[$it]" } ?: "" }
            .replace(wiki) { m -> m.groupValues[2].ifBlank { m.groupValues[1].substringBefore("#^").replace("#", " › ").trim() } }
            .replace(link) { m -> val (w, url) = m.destructured; if (w == url || url.startsWith("att:")) w else "$w ($url)" }
        for (e in emphasis) t = t.replace(e) { it.groupValues[1] }
        return t.replace(footnoteRef) { "[${it.groupValues[1]}]" }
    }
}
