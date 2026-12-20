package com.daffyderp.rhylotic.core.model

/**
 * A Markdown pipe table as rows of cells, for editing it as a grid instead of as text.
 *
 * Found around a cursor offset ([at]), changed with plain functions, and written back ([render])
 * with every column padded to its widest cell, so the source reads as a table too.
 */
data class MarkdownTable(
    /** The header row first, then the body rows; every row has [columns] cells. */
    val rows: List<List<String>>,
    val aligns: List<Align>,
) {
    enum class Align { None, Left, Center, Right }

    val columns: Int get() = aligns.size

    fun set(row: Int, col: Int, text: String) = copy(rows = rows.mapIndexed { r, cells -> if (r != row) cells else cells.mapIndexed { c, v -> if (c == col) clean(text) else v } })

    fun addRow(after: Int = rows.lastIndex) = copy(rows = rows.toMutableList().apply { add((after + 1).coerceIn(1, size), List(columns) { "" }) })

    /** The header can't be removed, and a table keeps at least one body row. */
    fun removeRow(row: Int) = if (row == 0 || rows.size <= 2) this else copy(rows = rows.filterIndexed { r, _ -> r != row })

    fun moveRow(from: Int, to: Int): MarkdownTable {
        if (from == 0 || to == 0 || from !in rows.indices || to !in rows.indices) return this
        return copy(rows = rows.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun addColumn(after: Int = columns - 1, header: String = "") = copy(
        rows = rows.mapIndexed { r, cells -> cells.toMutableList().apply { add((after + 1).coerceIn(0, size), if (r == 0) header else "") } },
        aligns = aligns.toMutableList().apply { add((after + 1).coerceIn(0, size), Align.None) },
    )

    /** A table keeps at least one column. */
    fun removeColumn(col: Int) = if (columns <= 1) this else copy(
        rows = rows.map { cells -> cells.filterIndexed { c, _ -> c != col } },
        aligns = aligns.filterIndexed { c, _ -> c != col },
    )

    fun moveColumn(from: Int, to: Int): MarkdownTable {
        if (from !in 0 until columns || to !in 0 until columns) return this
        fun <T> List<T>.moved() = toMutableList().apply { add(to, removeAt(from)) }
        return copy(rows = rows.map { it.moved() }, aligns = aligns.moved())
    }

    fun align(col: Int, a: Align) = copy(aligns = aligns.mapIndexed { c, v -> if (c == col) a else v })

    fun render(): String {
        val widths = (0 until columns).map { c -> maxOf(3, rows.maxOf { displayWidth(it[c]) }) }
        fun row(cells: List<String>) = cells.mapIndexed { c, v ->
            val pad = widths[c] - displayWidth(v)
            when (aligns[c]) {
                Align.Right -> " ".repeat(pad) + v
                Align.Center -> " ".repeat(pad / 2) + v + " ".repeat(pad - pad / 2)
                else -> v + " ".repeat(pad)
            }
        }.joinToString(" | ", prefix = "| ", postfix = " |")
        val divider = widths.mapIndexed { c, w ->
            when (aligns[c]) {
                Align.Left -> ":" + "-".repeat(w - 1)
                Align.Right -> "-".repeat(w - 1) + ":"
                Align.Center -> ":" + "-".repeat(w - 2) + ":"
                Align.None -> "-".repeat(w)
            }
        }.joinToString(" | ", prefix = "| ", postfix = " |")
        return (listOf(row(rows[0]), divider) + rows.drop(1).map(::row)).joinToString("\n")
    }

    /** Where a table sits in a note: its text spans [start, end) (whole lines, no final newline). */
    data class Found(val table: MarkdownTable, val start: Int, val end: Int)

    companion object {
        private val DIVIDER = Regex("^\\s*\\|?\\s*:?-{1,}:?\\s*(\\|\\s*:?-{1,}:?\\s*)*\\|?\\s*$")

        /**
         * The table whose lines include [offset], if the cursor is in one. Only the lines around the
         * cursor are read, outward from its line to the first line that isn't a row each way, so it
         * costs the table's size, not the note's (it runs at every keystroke and cursor move).
         */
        fun at(text: String, offset: Int): Found? {
            if (offset < 0 || offset > text.length) return null
            fun startOf(i: Int) = text.lastIndexOf('\n', i - 1) + 1 // the line holding position i
            fun endOf(i: Int) = text.indexOf('\n', i).let { if (it < 0) text.length else it }
            fun isRow(a: Int, b: Int): Boolean {
                var bar = false; var any = false
                for (k in a until b) { val c = text[k]; if (c == '|') bar = true; if (!c.isWhitespace()) any = true }
                return bar && any
            }
            val hereA = startOf(offset); val hereB = endOf(offset)
            if (!isRow(hereA, hereB)) return null
            // Outward: the lines above and below that are rows too.
            val starts = ArrayDeque<Int>(); val ends = ArrayDeque<Int>()
            starts += hereA; ends += hereB
            while (starts.first() > 0) {
                val b = starts.first() - 1; val a = startOf(b)
                if (!isRow(a, b)) break
                starts.addFirst(a); ends.addFirst(b)
            }
            while (ends.last() < text.length) {
                val a = ends.last() + 1; val b = endOf(a)
                if (!isRow(a, b)) break
                starts.addLast(a); ends.addLast(b)
            }
            if (starts.size < 2 || !DIVIDER.matches(text.substring(starts[1], ends[1]))) return null
            val table = parse(starts.indices.map { text.substring(starts[it], ends[it]) }) ?: return null
            return Found(table, starts.first(), ends.last())
        }

        fun parse(lines: List<String>): MarkdownTable? {
            if (lines.size < 2) return null
            val header = cells(lines[0])
            val aligns = cells(lines[1]).map { d ->
                val l = d.startsWith(":"); val r = d.endsWith(":")
                when { l && r -> Align.Center; r -> Align.Right; l -> Align.Left; else -> Align.None }
            }
            val n = maxOf(header.size, aligns.size)
            fun fit(c: List<String>) = (c + List(maxOf(0, n - c.size)) { "" }).take(n)
            val rows = listOf(fit(header)) + lines.drop(2).map { fit(cells(it)) }
            return MarkdownTable(if (rows.size == 1) rows + listOf(List(n) { "" }) else rows, (aligns + List(maxOf(0, n - aligns.size)) { Align.None }).take(n))
        }

        /** A new table to insert: [columns] columns and [bodyRows] empty rows under named headers. */
        fun blank(columns: Int = 2, bodyRows: Int = 2) =
            MarkdownTable(listOf(List(columns) { "Column ${it + 1}" }) + List(bodyRows) { List(columns) { "" } }, List(columns) { Align.None })

        /** Cells of a row, honouring `\|` as a literal pipe. */
        private fun cells(line: String): List<String> {
            var t = line.trim()
            if (t.startsWith("|")) t = t.drop(1)
            if (t.endsWith("|") && !t.endsWith("\\|")) t = t.dropLast(1)
            val out = ArrayList<String>()
            val cur = StringBuilder()
            var i = 0
            while (i < t.length) {
                if (t[i] == '\\' && i + 1 < t.length && t[i + 1] == '|') { cur.append("\\|"); i += 2; continue }
                if (t[i] == '|') { out += cur.toString().trim(); cur.clear() } else cur.append(t[i])
                i++
            }
            out += cur.toString().trim()
            return out
        }

        /** A cell is one line, and a typed pipe stays a pipe instead of splitting the cell. */
        private fun clean(s: String) = s.replace('\n', ' ').replace(Regex("(?<!\\\\)\\|"), "\\\\|")

        private fun displayWidth(s: String) = s.codePointCount(0, s.length)
    }
}
