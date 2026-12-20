package com.daffyderp.rhylotic.core.model

/**
 * Markdown parsed for live-preview editing: what each stretch of a line is (a heading, bold, a
 * link) and which characters are only syntax (`**`, `# `, `](url)`), so an editor can style the
 * words and hide the punctuation everywhere except the line being edited.
 *
 * It works one line at a time, carrying only whether a code fence is open, so an editor can
 * re-parse just the lines that changed: [Incremental] keeps results per line and re-parses a line
 * only when its text or the fence state before it changes. That keeps typing cost independent of
 * note length (100,000-word notes are the target).
 *
 * Offsets in [Line] are relative to the line; [Doc] results are document offsets.
 */
object LiveMarkdown {

    enum class Kind {
        Heading, Bold, Italic, Strike, Code,
        /** `==marked==` or `<mark class="green">marked</mark>`: [Span.extra] is the colour's name ("" for the default). */
        Highlight,
        /** `<u>underlined</u>`. */
        Underline,
        /** `[[Target|alias]]`: the visible label (alias if given, else the target). */
        WikiLink,
        /** `[text](url)`: the text. */
        Link,
        /** `![alt](src)`: the whole image reference. */
        Image,
        Tag,
        /** `[^1]` in running text. */
        FootnoteRef,
        /** `[^1]: …` at the start of a line: the marker. */
        FootnoteDef,
        /** The `> ` of a quote line; the span covers the whole line's text after it. */
        Quote,
        /** `> [!note] Title`: the callout's kind is in [Span.extra] (note, warning, quote, tip…). */
        Callout,
        /** A list marker (`- `, `* `, `1. `); [Span.extra] is the marker text. */
        Bullet,
        /** A task marker `- [ ] ` / `- [x] `; [Span.extra] is "x" when done. */
        Task,
        /** `---`, `***` or `___` alone on a line. */
        Rule,
        /** A ``` fence line. */
        Fence,
        /** A line inside a code fence. */
        FenceBody,
        /** A table row `| a | b |`. */
        TableRow,
    }

    /** A styled stretch [start, end) of the line. [level] is the heading level. */
    data class Span(val kind: Kind, val start: Int, val end: Int, val level: Int = 0, val extra: String = "")

    /** Everything known about one line: styled spans and the syntax ranges [start, end) to hide. */
    data class Line(val spans: List<Span>, val syntax: List<IntRange>, val fenceAfter: Boolean) {
        companion object { val EMPTY = Line(emptyList(), emptyList(), false) }
    }

    /** A whole document: spans and syntax ranges in document offsets, plus where each line starts. */
    data class Doc(val spans: List<Span>, val syntax: List<IntRange>, val lineStarts: IntArray)

    private val heading = Regex("""^(#{1,6})([ \t]+)""")
    private val quote = Regex("""^(>[ \t]?)""")
    private val callout = Regex("""^(>[ \t]?)(\[!([A-Za-z]+)\][+-]?)[ \t]*""")
    private val task = Regex("""^([ \t]*)([-*+][ \t]+\[([ xX])\][ \t]+)""")
    private val bullet = Regex("""^([ \t]*)([-*+][ \t]+)""")
    private val ordered = Regex("""^([ \t]*)(\d{1,9}[.)][ \t]+)""")
    private val rule = Regex("""^[ \t]*([-*_])([ \t]*\1){2,}[ \t]*$""")
    private val fence = Regex("""^[ \t]*(```|~~~)|^[ \t]*\$\$[ \t]*$""")
    private val footDef = Regex("""^(\[\^[^\]\s]+\]:)[ \t]?""")
    private val tableRow = Regex("""^[ \t]*\|.*\|[ \t]*$""")

    /** Parses one line. [inFence] says whether a code fence is open before it. */
    fun parseLine(line: String, inFence: Boolean): Line {
        if (fence.containsMatchIn(line)) {
            return Line(listOf(Span(Kind.Fence, 0, line.length)), emptyList(), fenceAfter = !inFence)
        }
        if (inFence) return Line(listOf(Span(Kind.FenceBody, 0, line.length)), emptyList(), fenceAfter = true)
        val spans = ArrayList<Span>(4)
        val syntax = ArrayList<IntRange>(4)
        var bodyStart = 0

        if (rule.matches(line)) return Line(listOf(Span(Kind.Rule, 0, line.length)), listOf(0 until line.length), false)
        if (tableRow.matches(line)) {
            spans += Span(Kind.TableRow, 0, line.length)
            inline(line, 0, line.length, spans, syntax)
            return Line(spans, syntax, false)
        }
        heading.find(line)?.let { m ->
            val level = m.groupValues[1].length
            spans += Span(Kind.Heading, m.range.last + 1, line.length, level)
            syntax += 0..m.range.last
            bodyStart = m.range.last + 1
        } ?: callout.find(line)?.let { m ->
            spans += Span(Kind.Callout, 0, line.length, extra = m.groupValues[3].lowercase())
            syntax += 0..m.range.last
            bodyStart = m.range.last + 1
        } ?: quote.find(line)?.let { m ->
            spans += Span(Kind.Quote, m.range.last + 1, line.length)
            syntax += 0..m.range.last
            bodyStart = m.range.last + 1
        }
        // A list marker may follow a quote marker (`> - item`).
        val rest = line.substring(bodyStart)
        task.find(rest)?.let { m ->
            val s = bodyStart + m.groups[2]!!.range.first
            val e = bodyStart + m.range.last + 1
            spans += Span(Kind.Task, s, e, extra = if (m.groupValues[3].isBlank()) "" else "x")
            bodyStart = e
        } ?: bullet.find(rest)?.let { m ->
            val s = bodyStart + m.groups[2]!!.range.first
            val e = bodyStart + m.range.last + 1
            spans += Span(Kind.Bullet, s, e, extra = m.groupValues[2].trim())
            bodyStart = e
        } ?: ordered.find(rest)?.let { m ->
            val s = bodyStart + m.groups[2]!!.range.first
            val e = bodyStart + m.range.last + 1
            spans += Span(Kind.Bullet, s, e, extra = m.groupValues[2].trim())
            bodyStart = e
        } ?: footDef.find(rest)?.let { m ->
            val e = bodyStart + m.range.last + 1
            spans += Span(Kind.FootnoteDef, bodyStart, bodyStart + m.groups[1]!!.range.last + 1)
            bodyStart = e
        }
        inline(line, bodyStart, line.length, spans, syntax)
        return Line(spans, syntax, false)
    }

    /** Inline marks between [from] and [to]. Code spans are found first and protect their contents. */
    private fun inline(s: String, from: Int, to: Int, spans: MutableList<Span>, syntax: MutableList<IntRange>) {
        if (from >= to) return
        // Characters already claimed by code spans, links or images, so emphasis can't cut into them.
        val claimed = BooleanArray(to - from)
        fun free(a: Int, b: Int): Boolean { for (i in a until b) if (claimed[i - from]) return false; return true }
        fun claim(a: Int, b: Int) { for (i in a until b) claimed[i - from] = true }

        // `code`
        var i = from
        while (i < to) {
            if (s[i] == '`') {
                var n = 1
                while (i + n < to && s[i + n] == '`') n++
                val close = s.indexOf("`".repeat(n), i + n).takeIf { it in (i + n) until to - n + 1 }
                if (close != null && close > i + n - 1) {
                    spans += Span(Kind.Code, i + n, close)
                    syntax += i until i + n; syntax += close until close + n
                    claim(i, close + n)
                    i = close + n; continue
                }
                i += n; continue
            }
            i++
        }
        // ![alt](src) and [text](url)
        i = from
        while (i < to) {
            val image = s[i] == '!' && i + 1 < to && s[i + 1] == '['
            if ((s[i] == '[' || image) && free(i, i + 1)) {
                val open = if (image) i + 1 else i
                if (open + 1 < to && s[open + 1] == '[') { i++; continue } // [[wiki]] handled below
                val closeBracket = s.indexOf(']', open + 1).takeIf { it in (open + 1) until to }
                if (closeBracket != null && closeBracket + 1 < to && s[closeBracket + 1] == '(') {
                    val closeParen = s.indexOf(')', closeBracket + 2).takeIf { it in (closeBracket + 2) until to }
                    if (closeParen != null && free(i, closeParen + 1)) {
                        if (image) {
                            spans += Span(Kind.Image, i, closeParen + 1, extra = s.substring(closeBracket + 2, closeParen))
                        } else {
                            spans += Span(Kind.Link, open + 1, closeBracket, extra = s.substring(closeBracket + 2, closeParen))
                            syntax += open..open; syntax += closeBracket..closeParen
                        }
                        claim(i, closeParen + 1)
                        i = closeParen + 1; continue
                    }
                }
            }
            i++
        }
        // [[Target]] and [[Target|alias]]
        i = from
        while (i + 1 < to) {
            if (s[i] == '[' && s[i + 1] == '[' && free(i, i + 2)) {
                val close = s.indexOf("]]", i + 2).takeIf { it in (i + 2) until to - 1 }
                if (close != null && close > i + 2 && free(i, close + 2)) {
                    val pipe = s.indexOf('|', i + 2).takeIf { it in (i + 2) until close }
                    if (pipe != null) {
                        spans += Span(Kind.WikiLink, pipe + 1, close, extra = s.substring(i + 2, pipe))
                        syntax += i..pipe
                    } else {
                        spans += Span(Kind.WikiLink, i + 2, close, extra = s.substring(i + 2, close))
                        syntax += i until i + 2
                    }
                    syntax += close until close + 2
                    claim(i, close + 2)
                    i = close + 2; continue
                }
            }
            i++
        }
        // [^footnote]
        i = from
        while (i + 2 < to) {
            if (s[i] == '[' && s[i + 1] == '^' && free(i, i + 2)) {
                val close = s.indexOf(']', i + 2).takeIf { it in (i + 2) until to }
                if (close != null && close > i + 2 && s.substring(i + 2, close).none { it.isWhitespace() } && free(i, close + 1)) {
                    spans += Span(Kind.FootnoteRef, i, close + 1, extra = s.substring(i + 2, close))
                    claim(i, close + 1)
                    i = close + 1; continue
                }
            }
            i++
        }
        // `<u>…</u>` and `<mark class="colour">…</mark>`: the HTML other Markdown apps understand.
        htmlPairs(s, from, to, spans, syntax, ::free, ::claim)
        // Delimited emphasis, longest delimiters first so *** wins over ** and *.
        delimited(s, from, to, "***", Kind.Bold, spans, syntax, ::free, ::claim, alsoItalic = true)
        delimited(s, from, to, "___", Kind.Bold, spans, syntax, ::free, ::claim, alsoItalic = true, wordBound = true)
        delimited(s, from, to, "**", Kind.Bold, spans, syntax, ::free, ::claim)
        delimited(s, from, to, "__", Kind.Bold, spans, syntax, ::free, ::claim, wordBound = true)
        delimited(s, from, to, "~~", Kind.Strike, spans, syntax, ::free, ::claim)
        delimited(s, from, to, "==", Kind.Highlight, spans, syntax, ::free, ::claim)
        delimited(s, from, to, "*", Kind.Italic, spans, syntax, ::free, ::claim)
        delimited(s, from, to, "_", Kind.Italic, spans, syntax, ::free, ::claim, wordBound = true)
        // #tags: after start or whitespace, a letter first, then letters, digits, - _ /
        i = from
        while (i < to) {
            if (s[i] == '#' && (i == from || s[i - 1].isWhitespace() || s[i - 1] == '(') && i + 1 < to && s[i + 1].isLetter() && free(i, i + 1)) {
                var e = i + 1
                while (e < to && (s[e].isLetterOrDigit() || s[e] == '-' || s[e] == '_' || s[e] == '/')) e++
                spans += Span(Kind.Tag, i, e, extra = s.substring(i + 1, e))
                i = e; continue
            }
            i++
        }
    }

    private val htmlOpen = Regex("""<(u|mark)(?:\s+class\s*=\s*"([A-Za-z]+)")?\s*>""")

    /** `<u>words</u>` and `<mark class="green">words</mark>` on one line; the tags are syntax. */
    private fun htmlPairs(
        s: String, from: Int, to: Int, spans: MutableList<Span>, syntax: MutableList<IntRange>,
        free: (Int, Int) -> Boolean, claim: (Int, Int) -> Unit,
    ) {
        var i = s.indexOf('<', from)
        while (i in from until to) {
            val m = htmlOpen.matchAt(s, i)
            if (m == null || m.range.last + 1 > to || !free(i, m.range.last + 1)) { i = s.indexOf('<', i + 1); continue }
            val tag = m.groupValues[1]
            val close = "</$tag>"
            val c = s.indexOf(close, m.range.last + 1).takeIf { it >= 0 && it + close.length <= to }
            if (c == null || c == m.range.last + 1 || !free(c, c + close.length)) { i = s.indexOf('<', i + 1); continue }
            val a = m.range.last + 1
            spans += if (tag == "u") Span(Kind.Underline, a, c) else Span(Kind.Highlight, a, c, extra = m.groupValues[2].lowercase())
            syntax += i..m.range.last; syntax += c until c + close.length
            claim(i, a); claim(c, c + close.length)
            i = s.indexOf('<', c + close.length)
        }
    }

    private fun delimited(
        s: String, from: Int, to: Int, d: String, kind: Kind,
        spans: MutableList<Span>, syntax: MutableList<IntRange>,
        free: (Int, Int) -> Boolean, claim: (Int, Int) -> Unit,
        alsoItalic: Boolean = false, wordBound: Boolean = false,
    ) {
        val n = d.length
        var i = from
        while (i + n <= to) {
            if (s.startsWith(d, i) && free(i, i + n) && isOpener(s, i, n, from, to, d[0], wordBound)) {
                var j = i + n + 1
                var close = -1
                while (j + n <= to) {
                    if (s.startsWith(d, j) && free(j, j + n) && isCloser(s, j, n, from, to, d[0], wordBound)) { close = j; break }
                    j++
                }
                if (close > i + n) {
                    spans += Span(kind, i + n, close)
                    if (alsoItalic) spans += Span(Kind.Italic, i + n, close)
                    syntax += i until i + n; syntax += close until close + n
                    claim(i, i + n); claim(close, close + n)
                    i = close + n; continue
                }
            }
            i++
        }
    }

    /** An opening delimiter is followed by a non-space and is not part of a longer run. */
    private fun isOpener(s: String, i: Int, n: Int, from: Int, to: Int, c: Char, wordBound: Boolean): Boolean {
        if (i + n >= to || s[i + n].isWhitespace() || s[i + n] == c) return false
        if (i > from && s[i - 1] == c) return false
        if (wordBound && i > from && s[i - 1].isLetterOrDigit()) return false
        return true
    }

    /** A closing delimiter follows a non-space and is not part of a longer run. */
    private fun isCloser(s: String, j: Int, n: Int, from: Int, to: Int, c: Char, wordBound: Boolean): Boolean {
        if (j <= from || s[j - 1].isWhitespace() || s[j - 1] == c) return false
        if (j + n < to && s[j + n] == c) return false
        if (wordBound && j + n < to && s[j + n].isLetterOrDigit()) return false
        return true
    }

    /** Parses a whole document (convenient for tests and short notes; editors use [Incremental]). */
    fun parse(text: String): Doc = Incremental().apply { update(text) }.doc()

    /**
     * Keeps per-line results and re-parses only lines whose text, or the fence state before them,
     * changed. [update] returns the indexes of lines whose result changed, so an editor can
     * restyle just those.
     */
    class Incremental {
        private var lines: List<String> = emptyList()
        private var results: List<Line> = emptyList()
        private var starts: IntArray = IntArray(0)

        val lineCount get() = lines.size
        fun line(i: Int): Line = results[i]
        fun lineStart(i: Int): Int = starts[i]
        fun lineText(i: Int): String = lines[i]

        /** Which line holds document offset [offset]. */
        fun lineAt(offset: Int): Int {
            var lo = 0; var hi = starts.size - 1
            while (lo < hi) { val mid = (lo + hi + 1) ushr 1; if (starts[mid] <= offset) lo = mid else hi = mid - 1 }
            return lo
        }

        fun update(text: String): IntRange {
            val newLines = text.split('\n')
            // Unchanged lines at the start and end are reused as they are (when the fence state
            // flowing into them is unchanged too).
            var head = 0
            val max = minOf(lines.size, newLines.size)
            while (head < max && lines[head] == newLines[head]) head++
            var tail = 0
            while (tail < max - head && lines[lines.size - 1 - tail] == newLines[newLines.size - 1 - tail]) tail++
            val out = ArrayList<Line>(newLines.size)
            for (k in 0 until head) out += results[k]
            var fenceOpen = if (head == 0) false else out[head - 1].fenceAfter
            var changedTo = head - 1
            val firstTailNew = newLines.size - tail
            for (k in head until newLines.size) {
                if (k >= firstTailNew) {
                    val old = results[k - firstTailNew + (lines.size - tail)]
                    val before = if (k == 0) false else out[k - 1].fenceAfter
                    val oldBefore = (k - firstTailNew + (lines.size - tail)).let { o -> if (o == 0) false else results[o - 1].fenceAfter }
                    if (before == oldBefore) {
                        out += old; fenceOpen = old.fenceAfter; continue
                    }
                }
                val r = parseLine(newLines[k], fenceOpen)
                out += r; fenceOpen = r.fenceAfter; changedTo = k
            }
            lines = newLines; results = out
            starts = IntArray(newLines.size).also { a -> var o = 0; for (k in newLines.indices) { a[k] = o; o += newLines[k].length + 1 } }
            return head..maxOf(head - 1, changedTo)
        }

        /**
         * Applies one edit without re-splitting the whole text: [removed] characters at [at] were
         * replaced by [inserted], giving [text]. Only the touched lines are re-parsed, plus any
         * lines after them whose fence state changed. Returns the changed lines, like [update].
         */
        fun applyEdit(at: Int, removed: Int, inserted: String, text: CharSequence): IntRange {
            if (lines.isEmpty()) return update(text.toString())
            val k0 = lineAt(at)
            val k1 = lineAt(at + removed)
            val regionStart = starts[k0]
            val oldRegionEnd = starts[k1] + lines[k1].length
            val newRegionEnd = oldRegionEnd - removed + inserted.length
            if (newRegionEnd > text.length || regionStart > newRegionEnd) return update(text.toString())
            val newRegion = text.subSequence(regionStart, newRegionEnd).toString().split('\n')
            val ls = ArrayList(lines); val rs = ArrayList(results)
            val oldFenceAfter = results[k1].fenceAfter
            for (k in k1 downTo k0) { ls.removeAt(k); rs.removeAt(k) }
            ls.addAll(k0, newRegion)
            var fence = if (k0 == 0) false else rs[k0 - 1].fenceAfter
            val parsedNew = newRegion.map { l -> parseLine(l, fence).also { fence = it.fenceAfter } }
            rs.addAll(k0, parsedNew)
            var last = k0 + newRegion.size - 1
            // A fence opened or closed by this edit changes how every later line reads, until the states agree again.
            if (fence != oldFenceAfter) {
                var k = last + 1
                while (k < ls.size) {
                    val r = parseLine(ls[k], fence)
                    val same = r == rs[k]
                    rs[k] = r; fence = r.fenceAfter; last = k
                    if (same) break
                    k++
                }
            }
            lines = ls; results = rs
            val newStarts = IntArray(ls.size)
            for (k in 0 until k0) newStarts[k] = starts[k]
            var o = regionStart
            for (k in k0 until ls.size) { newStarts[k] = o; o += ls[k].length + 1 }
            starts = newStarts
            return k0..last
        }

        fun doc(): Doc {
            val spans = ArrayList<Span>(); val syntax = ArrayList<IntRange>()
            for (k in lines.indices) {
                val o = starts[k]; val r = results[k]
                r.spans.mapTo(spans) { it.copy(start = it.start + o, end = it.end + o) }
                r.syntax.mapTo(syntax) { (it.first + o)..(it.last + o) }
            }
            return Doc(spans, syntax, starts)
        }
    }
}
