package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.model.Outline
import com.daffyderp.rhylotic.core.model.Markdown

/**
 * The note's headings as a table of contents: tap to go there, drag the grip (or long-press the
 * row) to move a section, with everything under it, somewhere else. Screen readers get Move up
 * and Move down instead of the drag.
 */
@Composable
fun OutlinePanel(
    text: String,
    cursor: Int,
    onJump: (Outline.Heading) -> Unit,
    onMove: (index: Int, before: Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    /**
     * For previews/screenshots: show a row (by index) lifted mid-drag, carried past this many rows
     * (negative: up), however tall the rows are at this text size.
     */
    initialDrag: Pair<Int, Int>? = null,
) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val headings = remember(text) { Outline.headings(text) }
    val current = Outline.headingAt(headings, cursor)
    val words = remember(text) { headings.map { Markdown.wordCount(text.substring(it.start, it.end)) } }
    Column(Modifier.padding(bottom = s.xl)) {
        Text(
            "Outline", style = Rhy.type.display.copy(fontSize = 26.sp), color = pal.ink,
            modifier = Modifier.padding(horizontal = s.gutter).semantics { heading() },
        )
        Text(
            when (headings.size) {
                0 -> "Headings you write (# Chapter, ## Scene) appear here."
                1 -> "One section. Tap to go there."
                else -> "${headings.size} sections. Tap to go there; drag the grip to move one, with everything under it."
            },
            style = Rhy.type.caption, color = pal.inkSoft,
            modifier = Modifier.padding(horizontal = s.gutter).padding(top = s.xxs, bottom = s.md),
        )
        if (headings.isEmpty()) return@Column
        val haptics = LocalHapticFeedback.current
        // Where each row sits, so a drag knows which gap it is over.
        val tops = remember(text) { mutableStateMapOf<Int, Pair<Float, Float>>() }
        var dragging by remember(text) { mutableStateOf(initialDrag?.first) }
        var dy by remember(text) { mutableFloatStateOf(0f) }
        if (initialDrag != null) androidx.compose.runtime.LaunchedEffect(text, tops.size) {
            val (from, by) = initialDrag
            val end = Outline.subtreeEnd(headings, from)
            val passed = if (by < 0) (from + by).coerceAtLeast(0) until from else end until (end + by).coerceAtMost(headings.size)
            val own = tops[from]?.second ?: return@LaunchedEffect
            if (passed.any { tops[it] == null }) return@LaunchedEffect
            // Past the rows' own height, and a quarter row more so its middle is over the gap.
            val h = passed.sumOf { tops[it]!!.second.toDouble() }.toFloat() + own * 0.25f
            dy = if (by < 0) -h else h
        }
        val subEnd = dragging?.let { Outline.subtreeEnd(headings, it) }
        // Read from state each time: the gesture handlers outlive the composition that made them.
        fun targetNow(): Int? {
            val from = dragging ?: return null
            val end = Outline.subtreeEnd(headings, from)
            val (top, h) = tops[from] ?: return null
            val y = top + h / 2 + dy
            val before = headings.indices.firstOrNull { j -> (j < from || j >= end) && tops[j]?.let { (t, hh) -> t + hh / 2 > y } == true } ?: headings.size
            return before.takeUnless { it in from..end }
        }
        val target = targetNow()
        val move by androidx.compose.runtime.rememberUpdatedState(onMove)
        var lastTarget by remember { mutableStateOf<Int?>(null) }
        if (target != lastTarget) { if (target != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); lastTarget = target }
        fun drop() {
            val from = dragging; val to = targetNow()
            dragging = null; dy = 0f
            if (from != null && to != null) move(from, to)
        }
        // The lifted section's height: the rows it passes step aside by this much, opening the gap
        // it will land in, so the drop place shows beside the card rather than under it.
        val liftH = dragging?.let { d -> (d until subEnd!!).sumOf { (tops[it]?.second ?: 0f).toDouble() }.toFloat() } ?: 0f
        val still = androidx.compose.ui.platform.LocalInspectionMode.current
        val stacked = androidx.compose.ui.platform.LocalDensity.current.fontScale >= OUTLINE_STACK_FONT_SCALE
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            headings.forEachIndexed { i, h ->
                val lifted = dragging != null && i >= dragging!! && i < subEnd!!
                val from = dragging
                val aside = when {
                    from == null || target == null -> 0f
                    i in target until from -> liftH
                    i in subEnd!! until target -> -liftH
                    else -> 0f
                }
                val shift = if (still) aside else androidx.compose.animation.core.animateFloatAsState(aside, com.daffyderp.rhylotic.core.designsystem.RhyMotion.settle(), label = "aside").value
                if (target == i) DropLine()
                Row(
                    Modifier.fillMaxWidth()
                        .onGloballyPositioned { tops[i] = it.positionInParent().y to it.size.height.toFloat() }
                        // A lifted section rides over the rows it passes, dragged up or down.
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { if (lifted) { translationY = dy; alpha = if (i == dragging) 1f else 0.7f } else translationY = shift }
                        .then(if (i == dragging) Modifier.shadow(6.dp, RhyShapes.control).background(pal.raised, RhyShapes.control) else Modifier)
                        .heightIn(min = 48.dp)
                        .testTag("outline-row-$i")
                        .semantics {
                            selected = i == current
                            customActions = listOf(
                                CustomAccessibilityAction("Move up") { onMoveUp(i); true },
                                CustomAccessibilityAction("Move down") { onMoveDown(i); true },
                            )
                        }
                        .pointerInput(text, i) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); dragging = i; dy = 0f },
                                onDrag = { c, d -> c.consume(); dy += d.y },
                                onDragEnd = ::drop, onDragCancel = { dragging = null; dy = 0f },
                            )
                        }
                        .clickable { onJump(h) }
                        .padding(start = s.gutter + (16 * (h.level - 1)).dp, end = s.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The section the cursor is in carries a short gilt mark, like a bookmark ribbon.
                    Box(Modifier.width(3.dp).size(width = 3.dp, height = 18.dp).background(if (i == current) pal.accent else androidx.compose.ui.graphics.Color.Transparent, RhyShapes.pill))
                    val (style, ink) = outlineHeadingStyle(h.level)
                    val title = @Composable { m: Modifier ->
                        Text(
                            h.title.ifBlank { "Untitled section" }, style = style, color = ink,
                            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = m.testTag("outline-title-$i"),
                        )
                    }
                    val count = @Composable { m: Modifier ->
                        Text(
                            outlineWords(words[i]), style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, onum, tnum"), color = pal.inkSoft,
                            maxLines = 1, softWrap = false, modifier = m.testTag("outline-words-$i"),
                        )
                    }
                    // At large text the count would squeeze the heading, so it goes under it.
                    if (stacked) Column(Modifier.weight(1f).padding(start = s.sm, top = s.xs, bottom = s.xs)) {
                        title(Modifier)
                        count(Modifier.padding(top = s.xxs))
                    } else {
                        title(Modifier.weight(1f).padding(start = s.sm, top = s.xs, bottom = s.xs))
                        count(Modifier.padding(horizontal = s.sm))
                    }
                    Grip(
                        Modifier.semantics { contentDescription = "Drag to move ${h.title}" }
                            .pointerInput(text, i) {
                                detectDragGestures(
                                    onDragStart = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); dragging = i; dy = 0f },
                                    onDrag = { c, d -> c.consume(); dy += d.y },
                                    onDragEnd = ::drop, onDragCancel = { dragging = null; dy = 0f },
                                )
                            },
                    )
                }
            }
            if (target == headings.size) DropLine()
        }
    }
}

/** From this text scale a section's word count goes under its heading instead of beside it. */
private const val OUTLINE_STACK_FONT_SCALE = 1.3f

/**
 * How a heading reads in the outline, by level: the higher the level, the stronger. Parts and
 * chapters (#) in the title cut at 18 sp semibold, scenes (##) at 16 sp medium, deeper levels at
 * 15.5 sp regular in `inkSoft`.
 */
@Composable
internal fun outlineHeadingStyle(level: Int): Pair<androidx.compose.ui.text.TextStyle, androidx.compose.ui.graphics.Color> {
    val pal = Rhy.palette
    val reading = Rhy.type.reading
    return when (level) {
        1 -> reading.copy(fontFamily = com.daffyderp.rhylotic.core.designsystem.RhyFonts.LiterataTitle, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 25.sp) to pal.ink
        2 -> reading.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium, fontSize = 16.sp, lineHeight = 23.sp) to pal.ink
        else -> reading.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, fontSize = 15.5.sp, lineHeight = 22.sp) to pal.inkSoft
    }
}

/** A section's word count as the outline shows it: "33 words" (no break inside), set in small caps. */
fun outlineWords(n: Int): String = if (n == 1) "1\u00A0word" else "%,d\u00A0words".format(java.util.Locale.getDefault(), n)

/** Where a dragged section will land: an accent rule with a dot at its head. */
@Composable
private fun DropLine() {
    val pal = Rhy.palette
    val s = Rhy.spacing
    Canvas(Modifier.fillMaxWidth().padding(horizontal = s.gutter).heightIn(min = 6.dp).testTag("outline-drop")) {
        val y = size.height / 2
        drawCircle(pal.accent, radius = 3.dp.toPx(), center = Offset(3.dp.toPx(), y))
        drawLine(pal.accent, Offset(3.dp.toPx(), y), Offset(size.width, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    }
}

/**
 * A drag handle: six dots in two columns, the mark people know as "hold here and drag" (three
 * rules read as a menu). Drawn in inkFaint, a mark not text.
 */
@Composable
private fun Grip(modifier: Modifier) {
    val ink = Rhy.palette.inkFaint
    Canvas(modifier.size(48.dp).testTag("outline-grip")) {
        val r = 1.6.dp.toPx(); val dx = 3.dp.toPx(); val dy = 5.dp.toPx()
        val cx = size.width / 2; val cy = size.height / 2
        for (col in listOf(-1, 1)) for (row in -1..1) drawCircle(ink, radius = r, center = Offset(cx + col * dx, cy + row * dy))
    }
}
