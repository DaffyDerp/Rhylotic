package com.daffyderp.rhylotic.feature.notes

/** Text plus selection (start..end, end exclusive; start == end is a cursor). */
data class Edit(val text: String, val start: Int, val end: Int = start)

/**
 * The editor toolbar's actions as pure functions, so they can be tested
 * without a UI. Each takes and returns text with its selection.
 */
object MarkdownEditing {
    private val bareUrl = Regex("^https?://[^\\s<>()\\[\\]]+$")

    /**
     * If going from [old] to [new] pasted a bare web address (and nothing else), where it now is.
     * Addresses already inside Markdown link syntax or angle brackets don't count.
     */
    fun pastedUrl(old: String, new: String): IntRange? {
        if (new.length <= old.length + 7) return null
        var a = 0
        while (a < old.length && old[a] == new[a]) a++
        var b = 0
        while (b < old.length - a && old[old.length - 1 - b] == new[new.length - 1 - b]) b++
        val inserted = new.substring(a, new.length - b)
        if (!bareUrl.matches(inserted)) return null
        val before = new.getOrNull(a - 1)
        if (before == '(' || before == '<' || before == '[') return null
        return a until new.length - b
    }

    /** A short, readable name for an address: host and path, without "www." or a trailing slash. */
    fun linkLabel(url: String): String {
        val noScheme = url.substringAfter("://").removePrefix("www.").trimEnd('/')
        return if (noScheme.length <= 40) noScheme else noScheme.take(38) + "…"
    }

    /** Turns the pasted address at [range] into `[label](url)`, with the label selected to type over. */
    fun linkifyPaste(e: Edit, range: IntRange): Edit {
        val url = e.text.substring(range)
        val label = linkLabel(url)
        val md = "[$label]($url)"
        val text = e.text.replaceRange(range, md)
        return Edit(text, range.first + 1, range.first + 1 + label.length)
    }


    /** Bold/italic/code: wraps the selection, unwraps if already wrapped, or inserts an empty pair at the cursor. */
    fun wrap(e: Edit, marker: String): Edit {
        val (t, s, en) = e
        val before = t.substring(0, s); val sel = t.substring(s, en); val after = t.substring(en)
        return when {
            before.endsWith(marker) && after.startsWith(marker) ->
                Edit(before.dropLast(marker.length) + sel + after.drop(marker.length), s - marker.length, en - marker.length)
            sel.length >= 2 * marker.length && sel.startsWith(marker) && sel.endsWith(marker) ->
                Edit(before + sel.substring(marker.length, sel.length - marker.length) + after, s, en - 2 * marker.length)
            else -> Edit(before + marker + sel + marker + after, s + marker.length, en + marker.length)
        }
    }

    private val listPrefix = Regex("""^(\s*)(- \[[ xX]] |[-*+] |\d+[.)] )""")
    private val headingPrefix = Regex("""^(#{1,6}) """)

    /** Line range (start offsets) touched by the selection. */
    private fun lineStarts(t: String, s: Int, en: Int): List<Int> {
        val first = t.lastIndexOf('\n', (s - 1).coerceAtLeast(-1)).let { if (s == 0) 0 else it + 1 }
        val starts = mutableListOf(first)
        var i = t.indexOf('\n', first)
        while (i != -1 && i < en) { starts += i + 1; i = t.indexOf('\n', i + 1) }
        return starts
    }

    /** Applies [change] to each touched line, keeping the selection on the same text. */
    private fun perLine(e: Edit, change: (String) -> String): Edit {
        val starts = lineStarts(e.text, e.start, maxOf(e.end, e.start))
        val sb = StringBuilder(e.text)
        var shiftStart = 0; var shiftEnd = 0
        for (ls in starts.reversed()) {
            val le = sb.indexOf("\n", ls).let { if (it == -1) sb.length else it }
            val line = sb.substring(ls, le)
            val changed = change(line)
            sb.replace(ls, le, changed)
            val d = changed.length - line.length
            if (ls <= e.start) shiftStart += d
            shiftEnd += d
        }
        val newStart = (e.start + shiftStart).coerceIn(starts.first(), sb.length)
        return Edit(sb.toString(), newStart, (e.end + shiftEnd).coerceIn(newStart, sb.length))
    }

    /** Bullet / checkbox: adds the prefix to each line, replaces another list marker, or removes it if present. */
    fun toggleList(e: Edit, prefix: String): Edit {
        val lines = lineStarts(e.text, e.start, e.end)
        val allHave = lines.all { ls -> e.text.substring(ls).let { listPrefix.find(it)?.groupValues?.get(2) == prefix } }
        return perLine(e) { line ->
            val m = listPrefix.find(line)
            val indent = m?.groupValues?.get(1) ?: line.takeWhile { it == ' ' }
            val rest = if (m != null) line.substring(m.range.last + 1) else line.trimStart(' ')
            if (allHave) indent + rest else indent + prefix + rest
        }
    }

    /** Heading: cycles none → # → ## → ### → none on the current line(s). */
    fun cycleHeading(e: Edit): Edit = perLine(e) { line ->
        val m = headingPrefix.find(line)
        val rest = if (m != null) line.substring(m.range.last + 1) else line
        when (m?.groupValues?.get(1)?.length ?: 0) {
            0 -> "# $rest"; 1 -> "## $rest"; 2 -> "### $rest"; else -> rest
        }
    }

    /** Wiki link: wraps the selection in [[ ]] or opens an empty one (which starts autocomplete). */
    fun link(e: Edit): Edit = if (e.start == e.end) {
        Edit(e.text.substring(0, e.start) + "[[]]" + e.text.substring(e.start), e.start + 2)
    } else {
        val sel = e.text.substring(e.start, e.end)
        Edit(e.text.substring(0, e.start) + "[[" + sel + "]]" + e.text.substring(e.end), e.start + 2, e.end + 2)
    }

    /** How far back from the cursor an unfinished `[[` is looked for: a title is never longer. */
    const val LINK_QUERY_REACH = 200

    /**
     * Where the unfinished `[[` the cursor is typing in starts, or -1. Reads back from the cursor
     * only, to the line's start and at most [LINK_QUERY_REACH] characters, so it costs the same
     * on every keystroke and cursor move however long the note is. (The title typed so far can't
     * hold a bracket, a newline, `|` or `#`.)
     */
    private fun openLinkAt(text: String, cursor: Int): Int {
        val c = cursor.coerceIn(0, text.length)
        var i = c - 1
        val stop = maxOf(-1, c - 1 - LINK_QUERY_REACH)
        while (i > stop) {
            when (text[i]) {
                '[' -> return if (i > 0 && text[i - 1] == '[') i - 1 else -1
                ']', '\n', '|', '#' -> return -1
            }
            i--
        }
        return -1
    }

    /** The partial title being typed inside an unfinished `[[` at the cursor, or null. */
    fun linkQuery(e: Edit): String? {
        if (e.start != e.end) return null
        val at = openLinkAt(e.text, e.start)
        return if (at < 0) null else e.text.substring(at + 2, e.start)
    }

    /** Completes the link at the cursor with [title], reusing a following "]]" if there is one. */
    fun completeLink(e: Edit, title: String): Edit {
        val openAt = openLinkAt(e.text, e.start).takeIf { it >= 0 } ?: return e
        val tail = e.text.substring(e.start).let { if (it.startsWith("]]")) it.drop(2) else it }
        val inserted = "[[$title]]"
        return Edit(e.text.substring(0, openAt) + inserted + tail, openAt + inserted.length)
    }

    /**
     * Replaces the selection with [text]. With [caretFromEnd], the caret stops that many
     * characters before the end (e.g. inside `{{ask:}}`, ready to type the question).
     */
    fun insert(e: Edit, text: String, caretFromEnd: Int = 0): Edit {
        val out = e.text.substring(0, e.start) + text + e.text.substring(e.end)
        val at = e.start + text.length - caretFromEnd
        return Edit(out, at, at)
    }
}
