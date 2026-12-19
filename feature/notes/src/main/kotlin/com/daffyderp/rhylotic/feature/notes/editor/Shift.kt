package com.daffyderp.rhylotic.feature.notes.editor

import com.daffyderp.rhylotic.core.model.LiveMarkdown

/**
 * Whether a line's spans are still right after an edit without being redone. Android moves
 * existing spans when text is inserted or deleted; if the line parses afterwards to exactly what
 * the old spans become once moved, nothing needs restyling. That is the common case (typing a
 * word in plain text, or inside a bold word) and it keeps keystrokes cheap in long notes, since
 * every span change on a long text costs time in proportion to its total number of spans.
 */
internal object Shift {
    /** Where offset [x] (relative to the line) goes after [removed] chars at [p] are replaced by [inserted]; [isStart] for span starts. */
    private fun move(x: Int, p: Int, removed: Int, inserted: Int, isStart: Boolean): Int = when {
        removed == 0 -> if (if (isStart) x >= p else x > p) x + inserted else x // exclusive spans: text at a span's edge stays outside it
        inserted == 0 -> when { x <= p -> x; x >= p + removed -> x - removed; else -> p }
        else -> -1 // replacements: don't guess
    }

    fun sameAfterEdit(old: LiveMarkdown.Line, new: LiveMarkdown.Line, p: Int, removed: Int, inserted: Int): Boolean {
        if (removed != 0 && inserted != 0) return false
        if (old.spans.size != new.spans.size || old.syntax.size != new.syntax.size) return false
        // Whole-line styles (headings, fences, quotes…) are tied to the line's length, which changed.
        if (old.spans.any { it.kind in WHOLE_LINE }) return false
        val moved = old.spans.map { it.copy(start = move(it.start, p, removed, inserted, true), end = move(it.end, p, removed, inserted, false)) }
        if (moved.any { it.start < 0 || it.end < 0 || it.end < it.start }) return false
        if (moved.sortedWith(ORDER) != new.spans.sortedWith(ORDER)) return false
        val movedSyntax = old.syntax.map { r -> move(r.first, p, removed, inserted, true) to move(r.last + 1, p, removed, inserted, false) }
        val newSyntax = new.syntax.map { it.first to it.last + 1 }
        return movedSyntax.sortedWith(compareBy({ it.first }, { it.second })) == newSyntax.sortedWith(compareBy({ it.first }, { it.second }))
    }

    private val ORDER = compareBy<LiveMarkdown.Span>({ it.start }, { it.end }, { it.kind.ordinal })
    private val WHOLE_LINE = setOf(
        LiveMarkdown.Kind.Heading, LiveMarkdown.Kind.Quote, LiveMarkdown.Kind.Callout, LiveMarkdown.Kind.Rule,
        LiveMarkdown.Kind.Fence, LiveMarkdown.Kind.FenceBody, LiveMarkdown.Kind.TableRow, LiveMarkdown.Kind.Task,
    )
}
