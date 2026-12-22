package com.daffyderp.rhylotic.feature.notes.editor

/**
 * What typing does beyond inserting characters: smart typography (curly quotes, dashes, the
 * ellipsis) and list continuation on Enter. Pure functions over the text, so they are tested
 * without a view; the editor calls them from its input handling.
 */
object Typing {

    /** A change to make: replace [start, end) with [text] and put the cursor at [cursor]. */
    data class Change(val start: Int, val end: Int, val text: String, val cursor: Int)

    /**
     * After [typed] was inserted so that it ends at [cursor] in [text], returns a replacement
     * that makes it typographically right, or null to leave it. [inCode] is true inside code
     * spans and fences, where nothing is touched.
     */
    fun smarten(text: CharSequence, cursor: Int, typed: Char, inCode: Boolean): Change? {
        if (inCode || cursor <= 0 || cursor > text.length || text[cursor - 1] != typed) return null
        val before = if (cursor >= 2) text[cursor - 2] else '\n'
        return when (typed) {
            '"' -> Change(cursor - 1, cursor, if (opens(before) && !closesBrokenSpeech(text, cursor - 1, before)) "\u201C" else "\u201D", cursor)
            '\'' -> Change(cursor - 1, cursor, if (opens(before)) "\u2018" else "\u2019", cursor)
            '-' -> {
                // "--" becomes an em dash, except at the start of a line (lists, rules, front matter).
                if (before != '-') return null
                val lineStart = lineStart(text, cursor - 2)
                if (text.subSequence(lineStart, cursor - 2).isBlank()) return null
                if (cursor >= 3 && text[cursor - 3] == '-') return null
                Change(cursor - 2, cursor, "\u2014", cursor - 1)
            }
            ' ' -> {
                // " - " between words becomes " – " (an en dash with spaces), e.g. "1990 - 1995".
                if (cursor < 3 || text[cursor - 2] != '-' || text[cursor - 3] != ' ') return null
                val lineStart = lineStart(text, cursor - 3)
                if (text.subSequence(lineStart, cursor - 3).isBlank()) return null
                Change(cursor - 2, cursor - 1, "\u2013", cursor)
            }
            '.' -> {
                if (cursor < 3 || text[cursor - 2] != '.' || text[cursor - 3] != '.') return null
                if (cursor >= 4 && text[cursor - 4] == '.') return null
                Change(cursor - 3, cursor, "\u2026", cursor - 2)
            }
            else -> null
        }
    }

    /** A quote opens after the start of a line, whitespace, or an opening bracket or dash. */
    private fun opens(before: Char) = before.isWhitespace() || before in "([{\u2014\u2013/" || before == '\u201C' || before == '\u2018'

    /**
     * Speech broken off with a dash (“The coastguard, or—”): a quote straight after a dash closes
     * when the line has a quote open, rather than opening a new one. It always opened, so the
     * novelist's commonest dash could only end with the wrong mark (and Backspace gave a straight one).
     */
    private fun closesBrokenSpeech(text: CharSequence, at: Int, before: Char): Boolean {
        if (before != '\u2014' && before != '\u2013') return false
        var open = 0
        for (i in lineStart(text, at) until at) when (text[i]) { '\u201C' -> open++; '\u201D' -> if (open > 0) open-- }
        return open > 0
    }

    private fun lineStart(text: CharSequence, at: Int): Int {
        var i = at
        while (i > 0 && text[i - 1] != '\n') i--
        return i
    }

    private val task = Regex("""^([ \t]*(?:>[ \t]?)?)([-*+])([ \t]+)\[([ xX])\][ \t]+""")
    private val bullet = Regex("""^([ \t]*(?:>[ \t]?)?)([-*+])([ \t]+)""")
    private val ordered = Regex("""^([ \t]*(?:>[ \t]?)?)(\d{1,9})([.)])([ \t]+)""")
    private val quote = Regex("""^([ \t]*)(>[ \t]?)""")

    /**
     * Enter was pressed with the cursor at [cursor] (nothing selected) in [text]: continue the
     * list, task list or quote the line belongs to, or end it if the item is empty. Returns null
     * when Enter should just insert a newline.
     */
    fun enter(text: CharSequence, cursor: Int): Change? {
        // Right before the marks that close what is being typed (<u>low tide|</u>), Enter leaves them
        // on this line: splitting the pair showed its tags raw on both lines.
        val after = pastClosers(text, cursor)
        if (after > cursor) return enter(text, after) ?: Change(after, after, "\n", after + 1)
        val ls = lineStart(text, cursor)
        var le = cursor
        while (le < text.length && text[le] != '\n') le++
        val line = text.subSequence(ls, le).toString()
        val head = cursor - ls
        fun continueWith(marker: String, markerEnd: Int): Change {
            val itemEmpty = line.substring(markerEnd).isBlank()
            return if (itemEmpty && head >= markerEnd) {
                // Enter on an empty item ends the list: the marker goes, the line stays empty.
                Change(ls, le, "", ls)
            } else Change(cursor, cursor, "\n" + marker, cursor + 1 + marker.length)
        }
        task.find(line)?.let { m -> if (head >= m.range.last + 1) return continueWith("${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}[ ] ", m.range.last + 1) }
        ordered.find(line)?.let { m ->
            if (head >= m.range.last + 1) {
                val next = (m.groupValues[2].toLongOrNull() ?: 0L) + 1
                return continueWith("${m.groupValues[1]}$next${m.groupValues[3]}${m.groupValues[4]}", m.range.last + 1)
            }
        }
        bullet.find(line)?.let { m -> if (head >= m.range.last + 1) return continueWith("${m.groupValues[1]}${m.groupValues[2]}${m.groupValues[3]}", m.range.last + 1) }
        quote.find(line)?.let { m -> if (head >= m.range.last + 1) return continueWith(m.groupValues[1] + m.groupValues[2], m.range.last + 1) }
        return null
    }

    /** The place after every closing mark that stands at [cursor] with its opener earlier on the line. */
    private fun pastClosers(text: CharSequence, cursor: Int): Int {
        val ls = lineStart(text, cursor)
        var at = cursor
        while (true) {
            val line = text.subSequence(ls, at).toString()
            val closer = CLOSERS.firstOrNull { (open, close) ->
                text.startsWith(close, at) && when {
                    open != close -> count(line, open) > count(line, close)
                    // A single * or _ is counted without the doubled ones (**bold** is not two italics).
                    close.length == 1 && close != "`" -> count(line.replace(close + close, ""), close) % 2 == 1
                    else -> count(line, close) % 2 == 1
                }
            } ?: return at
            at += closer.second.length
        }
    }

    private fun CharSequence.startsWith(s: String, at: Int) = at + s.length <= length && s.indices.all { this[at + it] == s[it] }

    private fun count(line: String, s: String): Int { var n = 0; var i = line.indexOf(s); while (i >= 0) { n++; i = line.indexOf(s, i + s.length) }; return n }

    private val CLOSERS = listOf("<u>" to "</u>", "<mark" to "</mark>", "**" to "**", "__" to "__", "==" to "==", "~~" to "~~", "*" to "*", "_" to "_", "`" to "`")

    /**
     * Backspace right after a smart replacement takes the replacement back to what was typed
     * (as on iOS): returns the original characters for [replaced], or null.
     */
    fun undoSmart(replaced: String): String? = when (replaced) {
        "\u201C", "\u201D" -> "\""
        "\u2018", "\u2019" -> "'"
        "\u2014" -> "--"
        "\u2013" -> "-"
        "\u2026" -> "..."
        else -> null
    }
}
