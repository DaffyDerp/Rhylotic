package com.daffyderp.rhylotic.feature.notes

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints

/**
 * A line of small parts set like the editor's meta line ("PNG picture · 1.2 MB · 18 Dec 2026"):
 * each part holds together, a line breaks only between parts, and the dot gives way to the break
 * (no line starts or ends with one). Read by TalkBack as one phrase.
 */
@Composable
fun DotLine(parts: List<String>, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val shown = parts.filter { it.isNotBlank() }
    Layout(
        content = {
            shown.forEach { Text(it.replace(' ', '\u00A0'), style = style, color = color, maxLines = 1, softWrap = false) }
            shown.forEach { _ -> Text(" · ", style = style, color = color, maxLines = 1, softWrap = false) }
        },
        modifier = modifier.semantics(mergeDescendants = true) {}.clearAndSetSemantics { contentDescription = shown.joinToString(", ") },
    ) { measurables, constraints ->
        val n = shown.size
        val loose = Constraints(maxWidth = constraints.maxWidth)
        val words = measurables.take(n).map { it.measure(loose) }
        val dots = measurables.drop(n).map { it.measure(loose) }
        val dotW = dots.firstOrNull()?.width ?: 0
        // Rows of part indices, greedily: a part joins the row when it and a dot before it still fit.
        val rows = mutableListOf<MutableList<Int>>()
        var x = 0
        for (i in 0 until n) {
            val w = words[i].width
            if (rows.isEmpty() || x + dotW + w > constraints.maxWidth) { rows += mutableListOf(i); x = w } else { rows.last() += i; x += dotW + w }
        }
        val lineH = (words + dots).maxOfOrNull { it.height } ?: 0
        val width = rows.maxOfOrNull { r -> r.sumOf { words[it].width } + dotW * (r.size - 1) }?.coerceAtMost(constraints.maxWidth) ?: 0
        layout(width.coerceAtLeast(constraints.minWidth), lineH * rows.size) {
            rows.forEachIndexed { ri, r ->
                var px = 0
                r.forEachIndexed { k, i ->
                    if (k > 0) { dots[i].placeRelative(px, ri * lineH); px += dotW }
                    words[i].placeRelative(px, ri * lineH); px += words[i].width
                }
            }
        }
    }
}
