package com.daffyderp.rhylotic.feature.notes.editor

/**
 * Where the writing view's window onto a long note begins and ends.
 *
 * A note longer than [WINDOWED_ABOVE] characters is not put in the text view whole: the platform
 * lays out (and hands to accessibility) every character a text view holds, which for a
 * 100,000-word manuscript froze the screen for seconds. The view holds a window of it (the
 * paragraphs around the cursor, a few screens' worth) and the rest is kept beside it as plain
 * text; the window grows and slides as the person scrolls or types (see [LiveEditText]).
 *
 * A window always starts at the start of a line and ends at the end of one, so the text before
 * it ends with a newline and the text after it starts with one; and it never starts inside a
 * code fence, so the lines it holds read (and are styled) exactly as they do in the whole note.
 * Where it can, it starts and ends at a paragraph break, so tables, lists and quotes stay whole.
 */
internal object NoteWindow {
    /** Notes longer than this many characters are written a window at a time. */
    const val WINDOWED_ABOVE = 32_000
    /** Characters taken on each side of the cursor when a window is chosen. */
    const val REACH = 8_000
    /** About how many characters come in at a time as the window grows. */
    const val CHUNK = 3_000
    /** What a trim leaves on each side of the screen and the cursor (more than the growing asks for, so the two never chase each other). */
    const val KEEP = 6_000
    /** The window is trimmed back to about this size, away from what is on screen and the cursor. */
    const val MAX = 36_000
    /** How far a boundary may move to land on a paragraph break rather than a line break. */
    private const val PARAGRAPH_REACH = 2_000

    /** The window [first, last) of [doc] that holds [a]..[b] with about [reach] characters either side. */
    fun around(doc: CharSequence, a: Int, b: Int, reach: Int = REACH): Pair<Int, Int> {
        val lo = minOf(a, b).coerceIn(0, doc.length); val hi = maxOf(a, b).coerceIn(0, doc.length)
        // Near either end of the note, what can't be taken on that side is taken on the other.
        val before = reach + maxOf(0, hi + reach - doc.length)
        val after = reach + maxOf(0, reach - lo)
        return startAtOrBefore(doc, lo - before, lo) to endAtOrAfter(doc, hi + after)
    }

    /**
     * A start for a window at or before [target] (and at or before [limit], which it must not
     * pass): the start of a line, preferably of a paragraph, never inside a code fence.
     */
    fun startAtOrBefore(doc: CharSequence, target: Int, limit: Int = target): Int {
        val t = minOf(target, limit).coerceIn(0, doc.length)
        if (t == 0) return 0
        var s = lineStart(doc, t)
        // A paragraph's first line (after a blank line) close by, if there is one.
        val blank = lastIndexOf(doc, "\n\n", s - 2)
        if (blank >= 0 && s - (blank + 2) <= PARAGRAPH_REACH) s = blank + 2
        // Inside a code fence: start at the fence that opens it.
        if (fenceOpenAt(doc, s)) s = lastFenceLineBefore(doc, s)
        return s
    }

    /** An end for a window at or after [target]: the end of a line (a newline's index, or the end), preferably a paragraph's. */
    fun endAtOrAfter(doc: CharSequence, target: Int): Int {
        val t = target.coerceIn(0, doc.length)
        if (t == doc.length) return t
        val e = indexOf(doc, '\n', t).let { if (it < 0) return doc.length else it }
        val blank = indexOf(doc, "\n\n", e)
        return if (blank >= 0 && blank - e <= PARAGRAPH_REACH) blank else e
    }

    /** Whether a code fence is open at [pos] (the start of a line): an odd number of fence lines start before it. */
    fun fenceOpenAt(doc: CharSequence, pos: Int): Boolean {
        var open = false
        var i = 0
        val end = pos.coerceAtMost(doc.length)
        while (i < end) {
            if (isFenceLine(doc, i)) open = !open
            val nl = indexOf(doc, '\n', i)
            if (nl < 0) break
            i = nl + 1
        }
        return open
    }

    /** Whether the line starting at [i] is a fence line (``` or ~~~ after optional spaces), as LiveMarkdown reads it. */
    private fun isFenceLine(doc: CharSequence, i: Int): Boolean {
        var k = i
        while (k < doc.length && (doc[k] == ' ' || doc[k] == '\t')) k++
        if (k + 3 > doc.length) return false
        val c = doc[k]
        return (c == '`' || c == '~') && doc[k + 1] == c && doc[k + 2] == c
    }

    private fun lastFenceLineBefore(doc: CharSequence, pos: Int): Int {
        var found = 0
        var i = 0
        while (i < pos) {
            if (isFenceLine(doc, i)) found = i
            val nl = indexOf(doc, '\n', i)
            if (nl < 0) break
            i = nl + 1
        }
        return found
    }

    private fun lineStart(doc: CharSequence, t: Int): Int {
        var i = t
        while (i > 0 && doc[i - 1] != '\n') i--
        return i
    }

    private fun indexOf(doc: CharSequence, c: Char, from: Int): Int {
        if (doc is String) return doc.indexOf(c, from)
        for (i in from.coerceAtLeast(0) until doc.length) if (doc[i] == c) return i
        return -1
    }

    private fun indexOf(doc: CharSequence, s: String, from: Int): Int {
        if (doc is String) return doc.indexOf(s, from)
        return doc.toString().indexOf(s, from)
    }

    private fun lastIndexOf(doc: CharSequence, s: String, from: Int): Int {
        if (from < 0) return -1
        if (doc is String) return doc.lastIndexOf(s, from)
        return doc.toString().lastIndexOf(s, from)
    }
}
