package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import com.daffyderp.rhylotic.core.designsystem.Rhy

/**
 * How a table's columns share the page. Each column has a natural width (its widest cell on one
 * line) and a floor (its longest word: narrower than that a word would be cut). Columns get their
 * natural width when the table fits; otherwise they shrink toward their floors, each in proportion
 * to how much it has to give, so long cells wrap and the table fits the page; only when even the
 * floors don't fit does the table scroll (and then its edge fades).
 */
internal object TableFit {
    class Result(val widths: List<Float>, val scrolls: Boolean) {
        val total: Float get() = widths.sum()
    }

    /**
     * [natural] and [word] per column, in any one unit; [gap] goes after every column but the last.
     * A column is drawn between [minCol] and [maxCol] when there is room (a longer cell wraps at
     * [maxCol]), never narrower than its longest word, and never narrower than [squeezeMin] (or
     * its natural width, if that is less) when space is short.
     */
    fun fit(natural: List<Float>, word: List<Float>, available: Float, gap: Float, minCol: Float, maxCol: Float, squeezeMin: Float): Result {
        val n = natural.size
        if (n == 0) return Result(emptyList(), false)
        val desired = List(n) { maxOf(natural[it].coerceIn(minCol, maxCol), word[it]) }
        val floor = List(n) { maxOf(word[it], minOf(squeezeMin, natural[it]), 1f).coerceAtMost(desired[it]) }
        val room = available - gap * (n - 1)
        if (desired.sum() <= room) return Result(desired, false)
        if (floor.sum() > room) return Result(floor, true)
        val give = List(n) { desired[it] - floor[it] }
        val spare = room - floor.sum()
        val totalGive = give.sum()
        return Result(List(n) { floor[it] + if (totalGive > 0f) spare * give[it] / totalGive else 0f }, false)
    }
}

/**
 * A row (or table) that scrolls sideways, with its end fading into [color] while more of it lies
 * past the edge, so it reads as "more this way" and never as text cut off. The fade is tagged
 * [tag] for tests.
 */
@Composable
internal fun MoreEdge(scroll: ScrollState, color: Color, modifier: Modifier = Modifier, tag: String = "more-edge", scrolls: Boolean = true, content: @Composable () -> Unit) {
    Box(modifier) {
        content()
        // [scrolls] false: the content isn't scrolling now (a scroll state keeps its old extent).
        if (scrolls && scroll.canScrollForward) Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.width(MoreEdgeWidth).fillMaxHeight().drawBehind { drawRect(moreEdgeBrush(color, 0f, size.width)) }.testTag(tag))
        }
    }
}

/**
 * The editor's reading column on any window: as wide as the reading width at most, centred. Bars
 * that belong to the text (find, a comment being written, the format bar's tools) use it so they
 * stand over and under the words, not at the window's left.
 */
@Composable
internal fun Modifier.readingColumn(): Modifier =
    fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = Rhy.spacing.readingWidth).fillMaxWidth()
