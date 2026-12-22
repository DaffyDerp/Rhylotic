package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.model.Highlights
import com.daffyderp.rhylotic.core.model.scan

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
    private fun perLine(e: Edit, change: (String) -> String): Edit = perLineAt(e) { _, line -> change(line) }

    /** [perLine], telling [change] where each line started in the text before. */
    private fun perLineAt(e: Edit, change: (lineStart: Int, line: String) -> String): Edit {
        val starts = lineStarts(e.text, e.start, maxOf(e.end, e.start))
        val sb = StringBuilder(e.text)
        var shiftStart = 0; var shiftEnd = 0
        for (ls in starts.reversed()) {
            val le = sb.indexOf("\n", ls).let { if (it == -1) sb.length else it }
            val line = sb.substring(ls, le)
            val changed = change(ls, line)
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

    /**
     * Wraps the selection in [open]…[close] (`<u>`…`</u>`), or unwraps it if it is already wrapped
     * (the tags just outside it or at its ends); with no selection, inserts the pair with the cursor between.
     */
    fun wrapPair(e: Edit, open: String, close: String): Edit {
        val (t, s, en) = e
        val before = t.substring(0, s); val sel = t.substring(s, en); val after = t.substring(en)
        return when {
            before.endsWith(open) && after.startsWith(close) ->
                Edit(before.dropLast(open.length) + sel + after.drop(close.length), s - open.length, en - open.length)
            sel.length >= open.length + close.length && sel.startsWith(open) && sel.endsWith(close) ->
                Edit(before + sel.substring(open.length, sel.length - close.length) + after, s, en - open.length - close.length)
            else -> Edit(before + open + sel + close + after, s + open.length, en + open.length)
        }
    }

    private val markOpen = Regex("""<mark(?:\s+class\s*=\s*"([A-Za-z]+)")?\s*>$""")

    /**
     * Highlights the selection in the colour [name] (see [Highlights]); null takes a highlight off.
     * A selection already highlighted (its marks just outside it) changes colour, or loses the
     * highlight when it is that colour already. One edit either way.
     */
    fun highlight(e: Edit, name: String?): Edit {
        val (t, s, en) = e
        val before = t.substring(0, s); val sel = t.substring(s, en); val after = t.substring(en)
        // The highlight the selection sits in, if any: (its colour, the open mark's length, the close mark's length).
        val current: Triple<String, Int, Int>? = when {
            before.endsWith("==") && after.startsWith("==") -> Triple(Highlights.NAMES.first(), 2, 2)
            after.startsWith("</mark>") -> markOpen.find(before)?.let { m -> Triple(m.groupValues[1].lowercase().ifEmpty { Highlights.NAMES.first() }, m.value.length, 7) }
            else -> null
        }
        if (current != null) {
            val (colour, o, c) = current
            val bare = Edit(before.dropLast(o) + sel + after.drop(c), s - o, en - o)
            return if (name == null || name == colour) bare else highlight(bare, name)
        }
        if (name == null) return e
        val md = Highlights.markup(sel, name)
        val open = md.indexOf(sel).takeIf { sel.isNotEmpty() } ?: (if (name == Highlights.NAMES.first()) 2 else md.length - 7)
        return Edit(before + md + after, s + open, s + open + sel.length)
    }

    /** Heading [level] (1–3) on the touched line(s); lines already at that level go back to plain text. */
    fun heading(e: Edit, level: Int): Edit {
        val lines = lineStarts(e.text, e.start, e.end)
        val all = lines.all { ls -> headingPrefix.find(e.text.substring(ls))?.groupValues?.get(1)?.length == level }
        return perLine(e) { line ->
            val m = headingPrefix.find(line)
            val rest = if (m != null) line.substring(m.range.last + 1) else line
            if (all) rest else "#".repeat(level) + " " + rest
        }
    }

    private val quotePrefix = Regex("""^>[ \t]?""")

    /** Quote: `> ` before each touched line, or taken off if they all have it. */
    fun toggleQuote(e: Edit): Edit {
        val lines = lineStarts(e.text, e.start, e.end)
        val all = lines.all { ls -> quotePrefix.containsMatchIn(e.text.substring(ls, e.text.indexOf('\n', ls).let { if (it < 0) e.text.length else it })) }
        return perLine(e) { line -> if (all) line.replaceFirst(quotePrefix, "") else "> $line" }
    }

    /** Numbered list: the touched lines become 1., 2., 3. … (replacing another list marker), or plain if they all are numbered. */
    fun toggleNumbered(e: Edit): Edit {
        val lines = lineStarts(e.text, e.start, e.end)
        val all = lines.all { ls -> listPrefix.find(e.text.substring(ls))?.groupValues?.get(2)?.first()?.isDigit() == true }
        val numberOf = HashMap<Int, Int>()
        var n = 0
        // Blank lines between chosen lines stay blank; the one empty line the cursor is on starts the list.
        for (ls in lines) if (lines.size == 1 || e.text.substring(ls, e.text.indexOf('\n', ls).let { if (it < 0) e.text.length else it }).isNotBlank()) numberOf[ls] = ++n
        return perLineAt(e) { ls, line ->
            val m = listPrefix.find(line)
            val indent = m?.groupValues?.get(1) ?: line.takeWhile { it == ' ' }
            val rest = if (m != null) line.substring(m.range.last + 1) else line.trimStart(' ')
            val num = numberOf[ls]
            if (all || num == null) indent + rest else "$indent$num. $rest"
        }
    }

    /** Indent: two spaces before each touched line (a list item becomes a sub-item). */
    fun indent(e: Edit): Edit = perLine(e) { line -> "  $line" }

    /** Outdent: up to two leading spaces (or a tab) off each touched line. */
    fun outdent(e: Edit): Edit = perLine(e) { line ->
        when {
            line.startsWith("\t") -> line.drop(1)
            line.startsWith("  ") -> line.drop(2)
            line.startsWith(" ") -> line.drop(1)
            else -> line
        }
    }

    /**
     * Puts [block] on lines of its own at the selection (replacing it), with a blank line between it
     * and the text either side; the cursor goes [caret] characters into the block (its end by default).
     * From inside a formula or a code block it goes after it: put in where the cursor is, a picture
     * or a divider would only be more code.
     */
    fun insertBlock(e: Edit, block: String, caret: Int = block.length, caretEnd: Int = caret): Edit {
        val text = e.text
        val out = if (e.start == e.end) endOfFenceAround(text, e.start) else null
        val head = text.substring(0, out ?: e.start); val tail = text.substring(out ?: e.end)
        val before = when { head.isEmpty() || head.endsWith("\n\n") -> ""; head.endsWith("\n") -> "\n"; else -> "\n\n" }
        val after = when { tail.isEmpty() || tail.startsWith("\n\n") -> ""; tail.startsWith("\n") -> "\n"; else -> "\n\n" }
        val at = head.length + before.length
        return Edit(head + before + block + after + tail, at + caret, at + caretEnd)
    }

    /** Where the closed code block or `$$` formula holding [pos] ends (after its closing line), or null outside one. */
    private fun endOfFenceAround(text: String, pos: Int): Int? {
        var open: String? = null; var openAt = 0
        var i = 0
        while (i <= text.length) {
            val end = text.indexOf('\n', i).let { if (it < 0) text.length else it }
            val line = text.substring(i, end).trim()
            val o = open
            if (o == null) {
                // Past the cursor with nothing open: it is outside every fence.
                if (i >= pos) return null
                open = when { line.startsWith("```") -> "```"; line.startsWith("~~~") -> "~~~"; line == "$$" -> "$$"; else -> null }
                openAt = i
            } else if (if (o == "$$") line == o else line.startsWith(o) && line.all { it == o[0] }) {
                if (pos in (openAt + 1)..end) return end
                open = null
            }
            i = end + 1
        }
        return null
    }

    /** A divider (`---`) on its own line, the cursor on the line after it (a blank line between). */
    fun divider(e: Edit): Edit {
        val r = insertBlock(e, "---")
        var at = r.start
        if (at >= r.text.length) return Edit(r.text + "\n\n", r.text.length + 2)
        while (at < r.text.length && r.text[at] == '\n') at++
        return Edit(r.text, at)
    }

    /** A web link: the selection becomes `[words](https://)` with the cursor at the address (an address selected becomes the link's target). */
    fun webLink(e: Edit): Edit {
        val sel = e.text.substring(e.start, e.end)
        return if (bareUrl.matches(sel)) {
            val md = "[${linkLabel(sel)}]($sel)"
            Edit(e.text.replaceRange(e.start, e.end, md), e.start + 1, e.start + 1 + linkLabel(sel).length)
        } else {
            val words = sel.ifEmpty { "link" }
            val md = "[$words](https://)"
            val caret = e.start + md.length - 1
            if (sel.isEmpty()) Edit(e.text.replaceRange(e.start, e.end, md), e.start + 1, e.start + 1 + words.length)
            else Edit(e.text.replaceRange(e.start, e.end, md), caret)
        }
    }

    /** A callout (`> [!note] Note`): the selected lines go inside it; the cursor on the title, selected to type over. */
    fun callout(e: Edit, kind: String = "note", title: String = "Note", fold: String = ""): Edit {
        val sel = e.text.substring(e.start, e.end)
        val head = "> [!$kind]$fold $title"
        val body = if (sel.isEmpty()) "\n> " else "\n" + sel.lines().joinToString("\n") { "> $it" }
        val block = head + body
        return insertBlock(e, block, head.length - title.length, head.length)
    }

    /** A code block round the selection, the cursor inside it. */
    fun codeBlock(e: Edit): Edit {
        val sel = e.text.substring(e.start, e.end)
        val block = "```\n$sel\n```"
        return insertBlock(e, block, 4 + sel.length)
    }

    /** A maths block (`$$ … $$`), the cursor on its empty middle line. */
    fun mathBlock(e: Edit): Edit {
        val sel = e.text.substring(e.start, e.end)
        return insertBlock(e, "$$\n$sel\n$$", 3 + sel.length)
    }

    private val footLabel = Regex("""\[\^(\d+)]""")

    /**
     * A footnote: `[^n]` at the cursor (n the next free number) and its definition `[^n]: ` at the
     * end of the note, where the cursor goes to write it.
     */
    fun footnote(e: Edit): Edit {
        val n = (footLabel.scan(e.text).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull() ?: 0) + 1
        val ref = "[^$n]"
        val withRef = e.text.substring(0, e.start) + ref + e.text.substring(e.end)
        val sep = when { withRef.endsWith("\n\n") -> ""; withRef.endsWith("\n") -> "\n"; withRef.isEmpty() -> ""; else -> "\n\n" }
        val out = withRef + sep + "[^$n]: "
        return Edit(out, out.length)
    }

    /** The date and time at the cursor ("2026-12-20 14:05"), replacing the selection. */
    fun timestamp(e: Edit, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): Edit =
        insert(e, now.format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))

    /** Today's date in words ("Sunday 20 December 2026"), as the daily notes read. */
    fun todaysDate(e: Edit, today: java.time.LocalDate = java.time.LocalDate.now()): Edit =
        insert(e, com.daffyderp.rhylotic.core.model.DailyNotes.heading(today))

    /**
     * The Markdown of the words at [start, end): widened at either end to take in the whole of an
     * inline element it cuts into (the selection shows the words; their `**`, `[[ ]]` or `<u>` are
     * folded away beside them), so what is copied is Markdown that means what was seen.
     */
    fun markdownOf(text: String, start: Int, end: Int): String {
        fun widen(pos: Int, toStart: Boolean): Int {
            val ls = text.lastIndexOf('\n', (pos - 1).coerceAtLeast(0)).let { if (pos == 0) 0 else it + 1 }
            val le = text.indexOf('\n', pos).let { if (it < 0) text.length else it }
            if (ls > le) return pos
            val line = com.daffyderp.rhylotic.core.model.LiveMarkdown.parseLine(text.substring(ls, le), false)
            for (el in com.daffyderp.rhylotic.feature.notes.editor.LiveStyler.elements(line)) {
                val es = ls + el.start; val ee = ls + el.end
                // Touching the words from inside the marks (or the marks alone): the whole element.
                if (toStart && pos > es && pos < ee) return es
                if (!toStart && pos > es && pos < ee) return ee
            }
            return pos
        }
        val a = widen(start.coerceIn(0, text.length), true)
        val b = widen(end.coerceIn(0, text.length), false)
        return text.substring(minOf(a, b), maxOf(a, b))
    }

    /** Each touched line becomes an open task (`- [ ] `), keeping any indent; a bullet becomes a task. */
    fun makeTasks(e: Edit): Edit = perLine(e) { line ->
        if (line.isBlank()) return@perLine line
        val m = listPrefix.find(line)
        when {
            m != null && m.groupValues[2].startsWith("- [") -> line
            m != null -> m.groupValues[1] + "- [ ] " + line.substring(m.range.last + 1)
            else -> line.takeWhile { it == ' ' } + "- [ ] " + line.trimStart(' ')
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
