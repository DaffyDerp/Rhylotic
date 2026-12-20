package com.daffyderp.rhylotic.feature.notes.editor

import android.text.Layout
import android.text.Spannable
import android.text.Spanned
import android.text.TextPaint

/**
 * Tables in live preview: off the cursor a Markdown table is drawn as Read sets it, a book's table.
 * Columns line up (each pipe, with the spaces round it, becomes a [CellGapSpan] wide enough to bring
 * the next cell to its column, drawing nothing: no pipe and no rule), the header is in small
 * capitals, the divider row becomes the rule under the header ([TableRuleSpan]) and a hairline closes
 * the last row ([TableEndSpan]); rows are Read's height. The text itself never changes. The
 * cursor's row shows its raw Markdown and is left out of the column widths, so typing in it never
 * shifts the other rows.
 */
internal object LiveTables {
    private const val FLAGS = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE

    /**
     * One row of a table: where its line starts, its length, and whether the cursor is on it
     * ([editing], at document offset [cursor]). The cursor's row stays part of the grid; only the
     * cell the cursor is in shows syntax (its inline marks, and faint pipes beside it).
     */
    class Row(val start: Int, val len: Int, val editing: Boolean, val cursor: Int = -1)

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
        // The header reads as Read's: small capitals, medium, inkSoft; the body cells at Read's size.
        for (c in cells[0]) if (c.last > c.first) {
            s.setSpan(SmallCapsSpan(t.face(500, false, LiveTheme.Role.Body), HEAD_SCALE, 0.06f, SMALL_CAPS), c.first, c.last, FLAGS)
            s.setSpan(InkSpan(t.inkSoft), c.first, c.last, FLAGS)
        }
        for (i in 2 until rows.size) for (c in cells[i]) if (c.last > c.first) s.setSpan(SizeSpan(BODY_SCALE), c.first, c.last, FLAGS)
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            typeface = t.face(400, false, LiveTheme.Role.Body); textSize = t.textSize
            if (t.fontFeatures.isNotEmpty()) fontFeatureSettings = t.fontFeatures
        }
        val body = rows.indices.filter { it != 1 }
        val n = body.maxOf { cells[it].size }
        val widths = rows.indices.map { i -> cells[i].map { c -> if (c.last > c.first) Layout.getDesiredWidth(s, c.first, c.last, paint) else 0f } }
        val measured = body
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
        // As Read sets it when there's room: each column at least Read's 84 dp, 18 dp between them.
        val widened = FloatArray(n) { maxOf(col[it], t.textSize * MIN_COL_EM) }
        val roomy = widened.sum() + t.textSize * GAP_WIDE * (n - 1) <= page - 2f
        if (roomy) for (c in 0 until n) col[c] = widened[c]
        val gap = (if (roomy) t.textSize * GAP_WIDE else gapFor(col.sum(), n, t.textSize, page - 2f)) ?: run {
            // Too wide even then: the rows stay as written (their pipes faint), but the divider
            // row is still drawn as the rule under the header, never as raw `|:--|--:|`.
            hideDivider(s, rows[1], t, page.toFloat())
            return false
        }
        val total = col.sum() + gap * (n - 1)
        val spacing = LiveStyler.spacing(t)
        for (i in rows.indices) {
            val r = rows[i]
            if (i == 1 && r.editing) continue // the divider row under the cursor shows its Markdown
            val end = r.start + r.len
            if (i == 1) { hideDivider(s, r, t, total); continue }
            val paraEnd = if (end < s.length) end + 1 else end
            s.setSpan(ExactLineSpan(t.textSize * (if (i == 0) HEAD_ROW_EM else ROW_EM), spacing, belowPx = if (i == rows.lastIndex) t.textSize * END_GAP_EM else 0f), r.start, paraEnd, FLAGS)
            if (i == rows.lastIndex) s.setSpan(TableEndSpan((t.inkFaint and 0x00FFFFFF) or (0x80 shl 24), total, maxOf(1f, t.textSize * 0.6f / 17.5f)), r.start, paraEnd, FLAGS) // faint-ok: a rule
            val cs = cells[i]
            if (cs.isEmpty()) continue
            fun before(c: Int): Float { val extra = col[c] - widths[i][c]; return when { right[c] -> extra; centre[c] -> extra / 2; else -> 0f } }
            fun after(c: Int): Float = col[c] - widths[i][c] - before(c)
            // Pipes become space: no glyph and no vertical rule, as Read draws none. Beside the cell
            // the cursor is in, its pipes are drawn faint in the gaps (nothing moves).
            val at = if (r.editing && r.cursor >= 0) cellAt(s, r.start, r.len, r.cursor) else -1
            val pipe = (t.inkFaint and 0x00FFFFFF) or (0xB0 shl 24) // faint-ok: table pipes are syntax
            s.setSpan(CellGapSpan(before(0).toInt(), -1f, t.inkFaint, pipeAt = if (at == 0 && before(0) >= t.textSize * 0.4f) before(0) - t.textSize * 0.25f else -1f, pipeColor = pipe), r.start, cs[0].first, FLAGS)
            for (c in 1 until cs.size) {
                val a = after(c - 1)
                s.setSpan(CellGapSpan((a + gap + before(c)).toInt(), -1f, t.inkFaint, pipeAt = if (at == c || at == c - 1) a + gap / 2 else -1f, pipeColor = pipe), cs[c - 1].last, cs[c].first, FLAGS)
            }
            s.setSpan(CellGapSpan(after(cs.size - 1).toInt(), -1f, t.inkFaint, pipeAt = if (at == cs.size - 1) after(cs.size - 1) + t.textSize * 0.25f else -1f, pipeColor = pipe), cs.last().last, end, FLAGS)
        }
        return true
    }

    /** The divider row: its text hidden, Read's header rule ([length] px long, 1 dp of ink at 55%) in a line Read's gap tall. */
    private fun hideDivider(s: Spannable, r: Row, t: LiveTheme, length: Float) {
        if (r.editing) return
        val end = r.start + r.len
        s.setSpan(HiddenSpan(), r.start, end, FLAGS)
        val paraEnd = if (end < s.length) end + 1 else end
        s.setSpan(TableRuleSpan((t.ink and 0x00FFFFFF) or (0x8C shl 24), length, maxOf(1f, t.textSize / 17.5f)), r.start, paraEnd, FLAGS)
        s.setSpan(ExactLineSpan(t.textSize * RULE_ROW_EM, LiveStyler.spacing(t)), r.start, paraEnd, FLAGS)
    }

    /** Read's table, in body sizes: header small caps 12.5 of 17.5 sp in a 24 dp row, the rule's 5 dp, body cells 15 sp in 33 dp rows. */
    const val HEAD_SCALE = 12.5f / 17.5f
    const val BODY_SCALE = 15f / 17.5f
    const val HEAD_ROW_EM = 24f / 17.5f
    const val RULE_ROW_EM = 5f / 17.5f
    const val ROW_EM = 33f / 17.5f
    /** Read's room between the last row and the table's closing hairline (6 dp and the hairline). */
    const val END_GAP_EM = 6.6f / 17.5f
    private const val SMALL_CAPS = "kern, smcp, c2sc, lnum, tnum"

    /** Which cell of the row at [o] (length [len]) holds document offset [at]: after its opening pipe, up to its closing one. */
    fun cellAt(s: CharSequence, o: Int, len: Int, at: Int): Int {
        var k = -1; var i = 0
        while (i < len) {
            val ch = s[o + i]
            if (ch == '\\' && i + 1 < len) { i += 2; continue }
            if (ch == '|') { if (o + i >= at) return maxOf(0, k); k++ }
            i++
        }
        return maxOf(0, k - 1)
    }

    /** Widest and narrowest gap between columns, as fractions of the text size (the widest is Read's 18 dp). */
    const val GAP_WIDE = 18f / 17.5f
    /** A column's least width when the table has room, as Read's (84 dp). */
    const val MIN_COL_EM = 84f / 17.5f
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
