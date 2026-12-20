package com.daffyderp.rhylotic.feature.notes.editor

import android.text.Layout
import android.text.Spannable
import android.text.Spanned
import android.text.TextPaint

/**
 * Tables in live preview: off the cursor a Markdown table is drawn as a grid. Columns line up
 * (each pipe, with the spaces round it, becomes a [CellGapSpan] wide enough to bring the next cell
 * to its column), pipes become faint hairlines, and the divider row becomes one rule under the
 * header ([TableRuleSpan]). The text itself never changes. The cursor's row shows its raw Markdown
 * and is left out of the column widths, so typing in it never shifts the other rows.
 */
internal object LiveTables {
    private const val FLAGS = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE

    /** One row of a table: where its line starts, its length, and whether the cursor is on it. */
    class Row(val start: Int, val len: Int, val editing: Boolean)

    private enum class Align { None, Left, Right, Center }

    private val numeric = Regex("""[-+]?[$£€]?\d[\d.,]*\s*(%|cm|mm|m|kg|g)?""")

    /** True if [line] is a divider row (`| --- | :-: |`). */
    fun isDivider(line: CharSequence): Boolean = line.any { it == '-' } && line.all { it in "|-: \t" }

    /**
     * Draws [rows] (a whole table, header first, divider second, already styled line by line) as a
     * grid no wider than [page] px. Returns false when the table has no divider (left as it is) or
     * its columns can't fit even with the gaps closed up (the rows keep their faint pipes; the
     * divider is still drawn as a rule).
     */
    fun apply(s: Spannable, rows: List<Row>, t: LiveTheme, page: Int): Boolean {
        if (rows.size < 2 || !isDivider(s.subSequence(rows[1].start, rows[1].start + rows[1].len))) return false
        val cells = rows.map { r -> cellsOf(s, r.start, r.len) }
        val aligns = cells[1].map { c ->
            val d = s.subSequence(c.first, c.last).toString().trim()
            val l = d.startsWith(":"); val r = d.endsWith(":")
            when { l && r -> Align.Center; r -> Align.Right; l -> Align.Left; else -> Align.None }
        }
        // The header reads as a header: medium weight in inkSoft (as Read sets it apart).
        if (!rows[0].editing) for (c in cells[0]) if (c.last > c.first) {
            s.setSpan(FaceSpan(t.face(600, false, LiveTheme.Role.Body)), c.first, c.last, FLAGS)
            s.setSpan(InkSpan(t.inkSoft), c.first, c.last, FLAGS)
        }
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            typeface = t.face(400, false, LiveTheme.Role.Body); textSize = t.textSize
            if (t.fontFeatures.isNotEmpty()) fontFeatureSettings = t.fontFeatures
        }
        val body = rows.indices.filter { it != 1 }
        val n = body.maxOf { cells[it].size }
        val widths = rows.indices.map { i -> cells[i].map { c -> if (c.last > c.first) Layout.getDesiredWidth(s, c.first, c.last, paint) else 0f } }
        val measured = body.filter { !rows[it].editing }
        if (measured.isEmpty()) return true
        val col = FloatArray(n) { c -> measured.maxOf { widths[it].getOrElse(c) { 0f } } }
        // Figures line up on the right, as in Read, unless the divider says otherwise.
        val right = BooleanArray(n) { c ->
            when (aligns.getOrElse(c) { Align.None }) {
                Align.Right -> true
                Align.None -> body.drop(1).mapNotNull { i -> cells[i].getOrNull(c)?.takeIf { it.last > it.first }?.let { s.subSequence(it.first, it.last).toString() } }
                    .let { v -> v.isNotEmpty() && v.all { it.matches(numeric) } }
                else -> false
            }
        }
        val centre = BooleanArray(n) { c -> aligns.getOrElse(c) { Align.None } == Align.Center }
        // The gap between columns is generous when there's room and closes up (to 0.6 of the text
        // size, still clear of the hairline) before the table gives up on the grid.
        val gap = gapFor(col.sum(), n, t.textSize, page - 2f) ?: run {
            // Too wide even then: the rows stay as written (their pipes faint), but the divider
            // row is still drawn as the rule under the header, never as raw `|:--|--:|`.
            hideDivider(s, rows[1], t, page.toFloat())
            return false
        }
        val total = col.sum() + gap * (n - 1)
        for (i in rows.indices) {
            val r = rows[i]
            if (r.editing) continue
            val end = r.start + r.len
            if (i == 1) { hideDivider(s, r, t, total); continue }
            val cs = cells[i]
            if (cs.isEmpty()) continue
            fun before(c: Int): Float { val extra = col[c] - widths[i][c]; return when { right[c] -> extra; centre[c] -> extra / 2; else -> 0f } }
            fun after(c: Int): Float = col[c] - widths[i][c] - before(c)
            s.setSpan(CellGapSpan(before(0).toInt(), -1f, t.inkFaint), r.start, cs[0].first, FLAGS)
            for (c in 1 until cs.size) {
                val a = after(c - 1)
                s.setSpan(CellGapSpan((a + gap + before(c)).toInt(), a + gap / 2, t.inkFaint), cs[c - 1].last, cs[c].first, FLAGS)
            }
            s.setSpan(CellGapSpan(after(cs.size - 1).toInt(), -1f, t.inkFaint), cs.last().last, end, FLAGS)
        }
        return true
    }

    /** The divider row: its text hidden, one hairline [length] px long, the line set short. */
    private fun hideDivider(s: Spannable, r: Row, t: LiveTheme, length: Float) {
        if (r.editing) return
        val end = r.start + r.len
        s.setSpan(HiddenSpan(), r.start, end, FLAGS)
        val paraEnd = if (end < s.length) end + 1 else end
        s.setSpan(TableRuleSpan(t.inkFaint, length), r.start, paraEnd, FLAGS)
        s.setSpan(ShortLineSpan(0.6f), r.start, paraEnd, FLAGS)
    }

    /** Widest and narrowest gap between columns, as fractions of the text size. */
    const val GAP_WIDE = 1.4f
    const val GAP_NARROW = 0.6f

    /**
     * The gap between [n] columns [cells] px wide in all, on a [page] px wide: [GAP_WIDE] of the
     * [textSize] when that fits, else as much as fits down to [GAP_NARROW]; null if not even that.
     */
    fun gapFor(cells: Float, n: Int, textSize: Float, page: Float): Float? {
        if (n <= 1) return if (cells <= page) textSize * GAP_WIDE else null
        val fits = (page - cells) / (n - 1)
        return when {
            fits >= textSize * GAP_WIDE -> textSize * GAP_WIDE
            fits >= textSize * GAP_NARROW -> fits
            else -> null
        }
    }

    /**
     * The cells of the row at [o] (length [len]) as document ranges first..last (exclusive end) of
     * their words, spaces trimmed; an empty cell is an empty range just after its pipe. A `\|` is
     * a literal pipe, not a cell break.
     */
    fun cellsOf(s: CharSequence, o: Int, len: Int): List<IntRange> {
        val pipes = ArrayList<Int>()
        var i = 0
        while (i < len) {
            val ch = s[o + i]
            if (ch == '\\' && i + 1 < len) { i += 2; continue }
            if (ch == '|') pipes += o + i
            i++
        }
        val out = ArrayList<IntRange>(maxOf(0, pipes.size - 1))
        for (k in 0 until pipes.size - 1) {
            var a = pipes[k] + 1; var b = pipes[k + 1]
            while (a < b && s[a].isWhitespace()) a++
            while (b > a && s[b - 1].isWhitespace()) b--
            out += if (a == b) IntRange(pipes[k] + 1, pipes[k] + 1) else IntRange(a, b)
        }
        return out
    }
}
