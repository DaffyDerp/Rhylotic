package com.daffyderp.rhylotic.core.model

/**
 * The headings of a note as a document outline, and moving whole sections around.
 *
 * A section is a heading line and everything under it up to the next heading of the same or a
 * higher level, so moving a chapter carries its scenes with it. Headings inside fenced code are
 * not headings. Text before the first heading belongs to no section and never moves.
 */
object Outline {
    data class Heading(
        /** 1–6, the number of #. */
        val level: Int,
        val title: String,
        /** Offset of the start of the heading line. */
        val start: Int,
        /** Offset just past the whole section (subsections included). */
        val end: Int,
    )

    private val HEADING = Regex("^(#{1,6})[ \\t]+(.*?)[ \\t#]*$")

    fun headings(text: String): List<Heading> {
        data class Raw(val level: Int, val title: String, val start: Int)
        val raw = ArrayList<Raw>()
        var fence: String? = null
        var at = 0
        while (at <= text.length) {
            val nl = text.indexOf('\n', at).let { if (it < 0) text.length else it }
            val line = text.substring(at, nl)
            val trimmed = line.trimStart()
            val marker = when {
                trimmed.startsWith("```") -> "```"
                trimmed.startsWith("~~~") -> "~~~"
                else -> null
            }
            if (fence != null) {
                if (marker == fence) fence = null
            } else if (marker != null) {
                fence = marker
            } else {
                HEADING.matchEntire(line)?.let { m -> raw += Raw(m.groupValues[1].length, m.groupValues[2].trim(), at) }
            }
            if (nl >= text.length) break
            at = nl + 1
        }
        return raw.mapIndexed { i, h ->
            val next = (i + 1 until raw.size).firstOrNull { raw[it].level <= h.level }
            Heading(h.level, h.title, h.start, next?.let { raw[it].start } ?: text.length)
        }
    }

    /** The index of the heading whose section holds [offset] most closely, or null before the first heading. */
    fun headingAt(headings: List<Heading>, offset: Int): Int? = headings.indexOfLast { it.start <= offset }.takeIf { it >= 0 }

    /** Index of the first heading after [index]'s subtree (= headings.size at the end). */
    fun subtreeEnd(headings: List<Heading>, index: Int): Int =
        (index + 1 until headings.size).firstOrNull { headings[it].level <= headings[index].level } ?: headings.size

    data class Moved(val text: String, /** Where the moved section now starts. */ val start: Int)

    /**
     * Moves section [index] (with its subsections) so it starts where heading [before] starts now,
     * or to the end of the note when [before] == headings.size. Null when that is no move at all.
     */
    fun move(text: String, index: Int, before: Int): Moved? {
        val hs = headings(text)
        if (index !in hs.indices || before !in 0..hs.size) return null
        val subEnd = subtreeEnd(hs, index)
        if (before in index..subEnd) return null
        // Work on text that ends in a newline so every section is whole lines.
        val addedNewline = !text.endsWith("\n")
        val t = if (addedNewline) text + "\n" else text
        val blockStart = hs[index].start
        val blockEnd = if (subEnd < hs.size) hs[subEnd].start else t.length
        val block = t.substring(blockStart, blockEnd)
        val without = t.removeRange(blockStart, blockEnd)
        var insertAt = if (before < hs.size) hs[before].start else t.length
        if (insertAt > blockStart) insertAt -= block.length
        var out = without.substring(0, insertAt) + block + without.substring(insertAt)
        if (addedNewline && out.endsWith("\n")) out = out.dropLast(1)
        return Moved(out, insertAt)
    }

    /** Swaps section [index] with the sibling above it (same level, same parent), or null if it has none. */
    fun moveUp(text: String, index: Int): Moved? {
        val hs = headings(text)
        if (index !in hs.indices) return null
        val level = hs[index].level
        for (j in index - 1 downTo 0) {
            if (hs[j].level < level) return null
            if (hs[j].level == level) return move(text, index, j)
        }
        return null
    }

    /** Swaps section [index] with the sibling below it, or null if it has none. */
    fun moveDown(text: String, index: Int): Moved? {
        val hs = headings(text)
        if (index !in hs.indices) return null
        val next = subtreeEnd(hs, index)
        if (next >= hs.size || hs[next].level != hs[index].level) return null
        val swapped = move(text, next, index) ?: return null
        // The section we were asked to move now sits right after its former sibling's block.
        val after = headings(swapped.text)
        val sibling = after.indexOfFirst { it.start == swapped.start }
        val moved = subtreeEnd(after, sibling)
        return Moved(swapped.text, after[moved].start)
    }
}
