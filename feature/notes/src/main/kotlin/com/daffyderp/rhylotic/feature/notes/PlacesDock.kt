package com.daffyderp.rhylotic.feature.notes

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyMotion
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.paperGrain
import com.daffyderp.rhylotic.core.designsystem.pressScale
import com.daffyderp.rhylotic.core.designsystem.reducedMotion
import com.daffyderp.rhylotic.core.designsystem.rememberHaptics

/** Rhylotic's top-level places, in the order the dock shows them. */
enum class Place(val label: String) { Notes("Notes"), Tasks("Tasks"), Web("Web"), Settings("Settings") }

/** Another way to start the dock's primary thing, offered in the fan when its button is held. */
@Stable
class DockWay(
    val label: String,
    val icon: ImageVector,
    /** A short line under the label, for a way whose name alone doesn't say what it offers. */
    val hint: String? = null,
    val start: () -> Unit,
)

/**
 * The dock's primary action: a raised accent button set into the dock itself ("New note" on
 * Notes; Tasks could offer "New task"). Tap runs [onClick]. When [ways] isn't empty a
 * press-and-hold fans them out above the dock, and TalkBack gets each as a custom action and
 * [waysLabel] as the long-press label.
 */
@Stable
class DockPrimary(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
    val ways: List<DockWay> = emptyList(),
    val waysLabel: String = "More ways",
)

/** What New note's chevron (and its long-press, for TalkBack) is called. */
const val NewNoteWaysLabel = "More ways to start a note"

/**
 * The dock's New note: the same button on every place and every screen size, so nobody writes it
 * out by hand. Tap runs [onNew]; the chevron or a hold fans out Voice note, Photo, From template and
 * Quick capture, always in that order and with those words.
 */
fun newNoteDockPrimary(
    onNew: () -> Unit,
    onVoice: () -> Unit,
    onPhoto: () -> Unit,
    onTemplate: () -> Unit,
    onCapture: () -> Unit,
): DockPrimary = DockPrimary(
    label = "New note",
    icon = RhyIcons.Quill,
    onClick = onNew,
    ways = listOf(
        DockWay("Voice note", RhyIcons.Mic, start = onVoice),
        DockWay("Photo", RhyIcons.Camera, start = onPhoto),
        DockWay("From template", RhyIcons.Copy, start = onTemplate),
        // Not a duplicate of Voice and Photo: Capture also reads text or a code from the camera and jots tasks for today.
        DockWay("Quick capture", RhyIcons.Scan, hint = "Scan text or a code, or jot a task", start = onCapture),
    ),
    waysLabel = NewNoteWaysLabel,
)

/**
 * The bottom of every top-level screen: a strip of grained paper under a hairline rule, holding
 * the four [Place]s and, optionally, the screen's [primary] action in the middle. The primary is
 * part of the dock's own layout, so it never floats over content: lists only need to end at the
 * dock (Scaffold's bottom padding does that).
 *
 * The current place is inked in the accent under a silk bookmark that hangs from the top of its
 * cell, centred over it, with a soft pool of the accent behind its icon. The others stay soft ink.
 *
 * Semantics: the places are a selectable group of [Role.Tab]s with the current one selected.
 * They are announced as tabs because Notes, Tasks, Web and Settings are true top-level
 * destinations that each show this same dock (switching keeps you at the top level, it doesn't
 * push a screen). If a screen ever shows the dock while acting as a pushed screen, it must not
 * mark a place current.
 *
 * The strip runs the full width of the window; its contents sit in a centred group at most
 * [DockMaxGroupWidth] wide, symmetric about the centre line, with the primary on that line.
 *
 * Labels grow with the font scale up to 1.3x, then stop (like display type), so at the largest
 * text the dock stays one compact row; from 1.5x the primary drops its visible label to make room.
 * Enlarged labels keep at least 16 dp between neighbours and 12 dp from the screen's edges,
 * stepping down to 1.1x before they give that up.
 * Only if even normal-size labels can't share one row does it stack: the primary across the
 * width, then the places two to a row. Nothing clips.
 */
@Composable
fun PlacesDock(
    current: Place,
    onPlace: (Place) -> Unit,
    modifier: Modifier = Modifier,
    primary: DockPrimary? = null,
    /** For previews and tests: start with the primary's fan open. */
    initialFanOpen: Boolean = false,
) {
    val fan = remember { DockFanState(initialFanOpen) }
    DockSurface(modifier.testTag("places-dock")) {
        val places = Place.entries
        DockLayout(
            labels = places.map { it.label },
            centre = primary?.let { pr -> { m, stacked, style, showLabel -> DockPrimaryButton(pr, fan, stacked, style, m, showLabel) } },
            centreLabel = primary?.label,
            centreMinWidth = if (primary != null && primary.ways.isNotEmpty()) CentreWithMoreMinWidth else 64.dp,
            group = Modifier.selectableGroup(),
        ) { i, m, look, style ->
            val place = places[i]
            DockCell(
                label = place.label,
                icon = place.icon(),
                look = look,
                style = style,
                selected = place == current,
                onClick = { onPlace(place) },
                modifier = m,
            )
        }
    }
    if (primary != null && primary.ways.isNotEmpty()) DockFan(fan, primary.ways)
}

private fun Place.icon(): ImageVector = when (this) {
    Place.Notes -> RhyIcons.Note
    Place.Tasks -> RhyIcons.Tasks
    Place.Web -> NotesBarIcons.Constellation
    Place.Settings -> RhyIcons.Settings
}

// ------------------------------------------------------------------ Shared dock parts

/** The dock's paper: page colour, grain, a hairline on top, the gesture-bar inset below. */
@Composable
internal fun DockSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = Rhy.palette
    val rule = p.inkFaint.copy(alpha = if (p.dark) 0.30f else 0.26f)
    Column(
        modifier
            .fillMaxWidth()
            .background(p.page)
            .paperGrain(p, vignette = false)
            .drawBehind { drawLine(rule, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.navigationBars),
        content = content,
    )
}

/** The dock's label: the small-caps meta style. It is in sp, so it grows with the font scale (up to [DockLabelMaxScale]). */
@Composable
internal fun dockLabelStyle(): TextStyle = Rhy.type.meta

/** Between cells in the stacked looks. In one row the cells touch: each cell's own [CellPad] keeps labels apart. */
internal val DockCellGap = 2.dp
private val DockSidePad = 4.dp
internal val CellPad = 3.dp

/**
 * The widest the dock's contents get. The paper strip always runs the full width of the window,
 * but its cells sit in a centred group no wider than this, so on a tablet (or a phone in
 * landscape) the places stay a compact set instead of drifting ~200 dp apart.
 *
 * Why 480 dp: at the tablet label scale (1.2x, up to the 1.3x cap) the five cells need about
 * 380-420 dp at their natural widths, so 480 dp still gives every label air; and neighbours sit
 * about 96 dp apart, close to a large phone's ~85 dp, so the eye and thumb travel people know from
 * a phone carry over and the dock reads as one object. Every place draws the same group, so given
 * the same primary its places sit at the same x on every place at any window width.
 */
internal val DockMaxGroupWidth = 480.dp

/**
 * Dock labels grow with the font scale up to this, like display type: past it the dock would eat
 * the screen (at 2.0 a stacked dock took a quarter of a small phone). 1.3x small caps are still
 * well above the size most people read them at.
 */
internal const val DockLabelMaxScale = 1.3f

/** On a tablet the dock's labels start a little larger: at the default 12.5sp they read as a whisper on a big screen. */
internal const val DockTabletLabelScale = 1.2f

/**
 * From this font scale the primary drops its visible label (its icon, its content description and
 * its 48 dp target stay), so the room goes to the places' labels, which keep growing with the text.
 */
internal const val DockCompactCentreFontScale = 1.5f

/**
 * Room each enlarged label keeps on either side in one row: neighbours stay at least 16 dp apart,
 * and with the dock's 4 dp side padding the outer labels sit at least 12 dp from the screen's edge.
 * At 2.0x on a 360 dp phone the labels at 1.3x left WEB and SETTINGS 9 dp apart and SETTINGS 7 dp
 * from the edge: they read as a clump, and the edge one as cut off.
 */
internal val DockLabelClearance = 8.dp

/**
 * Enlarged labels step down to this before their [DockLabelClearance] is given up. Why 1.1x and
 * not 1.15x: on a 360 dp phone at 2.0x, New note's split button (two 48 dp targets, 96 dp) sits on
 * the axis, leaving each half 128 dp; WEB and SETTINGS, centred under their icons, need their
 * widths plus 32 dp (8 dp beside each label). At 1.15x that is about 133 dp, at 1.1x about 127.
 */
internal const val DockRoomyFloorScale = 1.1f

/** How a dock's cells are drawn. */
internal enum class DockLook {
    /** One row: icon over label; the current place's bookmark hangs from the dock's rule. */
    Row,
    /** Two to a row (only when even the smallest labels can't share one row): icon beside label. */
    Beside,
    /** Two to a row, when even that is too narrow for a label beside its icon: icon over label. */
    Over,
}

/**
 * Lays out a dock's cells, in a group at most [DockMaxGroupWidth] wide centred in the dock: one
 * row when every label fits (with [centre], labelled [centreLabel], at least [centreMinWidth]
 * wide, in the middle), otherwise the centre across the width and the cells two to a row. [cell]
 * gets its index, its modifier, its [DockLook] and the label style to use; [centre] gets its
 * modifier, whether it is stacked, the label style and whether to show its label.
 *
 * With a centre, the row is symmetric about the dock's centre line, so the centre sits on it:
 * - Mirrored: the cells pair up from the outside in (first with last, second with second-last),
 *   each pair as wide as its wider label needs. This is the look at normal text sizes.
 * - Balanced: when mirrored pairs don't fit (large text), each half is as wide as the wider half
 *   needs, the cells within a half taking their labels' widths. The centre stays on the axis.
 * Spare width is shared equally. Without a centre, cells share the width equally when they can,
 * otherwise take their labels' widths plus an equal share of the rest.
 *
 * Labels follow the font scale but stop growing at [DockLabelMaxScale]; if even that doesn't fit
 * one row, they step down (never below the normal size) until it does. Enlarged labels first try
 * to keep [DockLabelClearance] around them, stepping down to [DockRoomyFloorScale] for it. From
 * [DockCompactCentreFontScale] the centre drops its label, so its width goes to the places. On a
 * tablet labels start at [DockTabletLabelScale]. The chosen scale is provided as the dock's font
 * scale, so text styles stay in sp and measure the same way everywhere inside it.
 */
@Composable
internal fun DockLayout(
    labels: List<String>,
    centre: (@Composable (Modifier, stacked: Boolean, style: TextStyle, showLabel: Boolean) -> Unit)? = null,
    centreLabel: String? = null,
    centreMinWidth: Dp = CentreMinWidth,
    group: Modifier = Modifier,
    cell: @Composable (index: Int, modifier: Modifier, look: DockLook, style: TextStyle) -> Unit,
) {
    val base = dockLabelStyle()
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val tablet = LocalConfiguration.current.smallestScreenWidthDp >= 600
    val compactCentre = density.fontScale >= DockCompactCentreFontScale - 0.001f
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = DockSidePad), contentAlignment = Alignment.TopCenter) {
        val groupWidth = minOf(maxWidth, DockMaxGroupWidth)
        val hasCentre = centre != null
        val half = labels.size / 2
        val centreMin = with(density) { centreMinWidth.roundToPx() }
        val pad = with(density) { (CellPad * 2).roundToPx() }
        val roomy = with(density) { (DockLabelClearance * 2).roundToPx() }
        val total = with(density) { groupWidth.roundToPx() }
        val gridCell = (groupWidth - DockCellGap) / 2
        val besideAvail = with(density) { (gridCell - BesideStart - CellPad - 22.dp - BesideGap).roundToPx() }
        val overAvail = with(density) { (gridCell - CellPad * 2).roundToPx() }
        val shownCentreLabel = if (hasCentre && !compactCentre) centreLabel else null
        val plan = remember(labels, shownCentreLabel, hasCentre, base, total, besideAvail, overAvail, density, tablet, centreMin) {
            planDock(measurer, density, tablet, base, labels, hasCentre, shownCentreLabel, centreMin, pad, roomy, total, besideAvail, overAvail)
        }
        val style = plan.style
        CompositionLocalProvider(LocalDensity provides Density(density.density, plan.scale)) {
            if (plan.look == DockLook.Row) {
                val w = plan.widths.map { with(density) { it.toDp() } }
                Row(
                    Modifier.width(groupWidth).height(IntrinsicSize.Min).testTag("dock-group").then(group),
                ) {
                    var k = 0
                    for (i in labels.indices) {
                        if (centre != null && i == half) centre(Modifier.width(w[k++]).fillMaxHeight(), false, style, !compactCentre)
                        cell(i, Modifier.width(w[k++]), plan.look, style)
                    }
                }
            } else {
                Column(Modifier.width(groupWidth).padding(top = 8.dp, bottom = 4.dp).testTag("dock-group")) {
                    if (centre != null) centre(Modifier.fillMaxWidth().padding(bottom = 4.dp), true, style, true)
                    Column(group) {
                        for (row in labels.indices.chunked(2)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DockCellGap)) {
                                for (i in row) cell(i, Modifier.weight(1f), plan.look, style)
                                if (row.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Chooses the dock's look, label style and label scale (see [DockLayout]). Widths are in px. */
private fun planDock(
    measurer: TextMeasurer,
    density: Density,
    tablet: Boolean,
    base: TextStyle,
    labels: List<String>,
    hasCentre: Boolean,
    centreLabel: String?,
    centreMin: Int,
    pad: Int,
    roomy: Int,
    total: Int,
    besideAvail: Int,
    overAvail: Int,
): DockPlan {
    val tight = base.copy(letterSpacing = 0.02.em)
    val fs = density.fontScale
    val floor = minOf(fs, 1f)
    val want = maxOf(minOf(fs, DockLabelMaxScale), if (tablet) DockTabletLabelScale else 0f)
    val scales = buildList {
        var s = want
        while (s > floor + 0.001f) { add(s); s -= 0.05f }
        add(floor)
    }
    fun width(l: String, st: TextStyle, s: Float) =
        measurer.measure(l, st, maxLines = 1, softWrap = false, density = Density(density.density, s)).size.width
    // At one scale: mirrored pairs, then balanced halves, each label given [p] px of room around it.
    fun row(s: Float, p: Int): DockPlan? {
        for (balanced in listOf(false, true)) for (st in listOf(base, tight)) {
            if (balanced && !hasCentre) continue
            val need = labels.map { width(it, st, s) + p }
            val widths = if (!hasCentre) plainRow(need, total) else {
                val c = maxOf(centreMin, centreLabel?.let { width(it, st, s) + p } ?: 0)
                if (balanced) balancedRow(need, c, total) else mirroredRow(need, c, total)
            }
            if (widths != null) return DockPlan(DockLook.Row, st, s, widths)
        }
        return null
    }
    // Enlarged labels (large text, a tablet's) keep [DockLabelClearance] on each side, so
    // neighbours stay at least twice that apart and the outer ones clear the screen's edge; they
    // step down as far as [DockRoomyFloorScale] to keep it before the room is allowed to shrink.
    if (want > 1f + 0.001f) for (s in scales) {
        if (s < minOf(want, DockRoomyFloorScale) - 0.001f) break
        row(s, roomy)?.let { return it }
    }
    // Then, largest labels first, the cells' own padding only.
    for (s in scales) row(s, pad)?.let { return it }
    fun grid(st: TextStyle, avail: Int) = labels.all { width(it, st, want) <= avail }
    listOf(base, tight).firstOrNull { grid(it, besideAvail) }?.let { return DockPlan(DockLook.Beside, it, want) }
    return DockPlan(DockLook.Over, listOf(base, tight).firstOrNull { grid(it, overAvail) } ?: tight, want)
}

/** Cells without a centre: equal widths when every label fits that, else each its need plus an equal share of the rest. */
internal fun plainRow(need: List<Int>, total: Int): List<Int>? {
    val equal = total / need.size
    if (need.all { it <= equal }) return List(need.size) { equal }
    val spare = total - need.sum()
    return if (spare >= 0) need.map { it + spare / need.size } else null
}

/**
 * The row with a centre of width [c] in the middle of [need] (the places' least widths, in
 * order), cells mirrored in pairs (first and last as wide as the wider of them, and so on). The
 * result has the centre in the middle; the centre takes any odd pixel, so both halves are equal.
 */
internal fun mirroredRow(need: List<Int>, c: Int, total: Int): List<Int>? {
    val n = need.size
    val half = n / 2
    val pairs = List(half) { k -> maxOf(need[k], need[n - 1 - k]) }
    val count = n + 1
    val equal = total / count
    val side: List<Int> = if (pairs.all { it <= equal } && c <= equal) List(half) { equal } else {
        val spare = total - 2 * pairs.sum() - c
        if (spare < 0) return null
        pairs.map { it + spare / count }
    }
    return side + (total - 2 * side.sum()) + side.reversed()
}

/**
 * The row with a centre of width [c] in the middle, each half as wide as the wider half's labels
 * need: the centre stays on the axis though the cells are not mirrored (large text).
 */
internal fun balancedRow(need: List<Int>, c: Int, total: Int): List<Int>? {
    val n = need.size
    val half = n / 2
    val left = need.take(half)
    val right = need.drop(half)
    val h = maxOf(left.sum(), right.sum())
    val spare = total - 2 * h - c
    if (spare < 0) return null
    val count = n + 1
    fun fill(cells: List<Int>): List<Int> {
        val extra = h - cells.sum()
        val each = cells.map { it + extra / cells.size + spare / count }.toMutableList()
        each[each.lastIndex] += extra - (extra / cells.size) * cells.size
        return each
    }
    val l = fill(left)
    val r = fill(right)
    return l + (total - l.sum() - r.sum()) + r
}

private class DockPlan(val look: DockLook, val style: TextStyle, val scale: Float, val widths: List<Int> = emptyList())

/** The primary's lozenge and its cell padding: the least the centre cell can be. */
private val CentreMinWidth = 64.dp

/**
 * A primary with more ways: two 48 dp targets side by side (the split button's main part left of
 * the centre line, its chevron right of it).
 */
internal val CentreWithMoreMinWidth = 96.dp

private val BesideStart = 14.dp
private val BesideGap = 8.dp

/**
 * One cell of a dock: an icon and its small-caps label, laid out by [look]. With [selected]
 * non-null it is a place ([Role.Tab]); otherwise an action ([Role.Button]) in [tint].
 */
@Composable
internal fun DockCell(
    label: String,
    icon: ImageVector,
    look: DockLook,
    style: TextStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    tint: Color = Rhy.palette.inkSoft,
    onClickLabel: String? = null,
) {
    val p = Rhy.palette
    val haptics = rememberHaptics()
    val reduced = reducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val on = selected == true
    val ink by animateColorAsState(if (on) p.accent else tint, RhyMotion.snappy(), label = "dockInk")
    val mark by animateFloatAsState(if (on) 1f else 0f, if (reduced) snap() else RhyMotion.lively(), label = "dockMark")
    // The pool is the accent itself, thinly: the wash colour alone vanished on Paper.
    val pool = p.accent.copy(alpha = if (p.dark) 0.20f else 0.11f)
    val ribbon = p.accent
    val action = if (selected != null) {
        Modifier.selectable(on, interaction, indication = null, role = Role.Tab) { if (!on) haptics.tick(); onClick() }
    } else {
        Modifier.clickable(interaction, indication = null, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
    }
    val drawMark = Modifier.drawBehind {
        if (mark <= 0.01f) return@drawBehind
        // A soft pool of the accent behind the icon, like lamplight on paper: no pill, no edge.
        val iconCentre = when (look) {
            DockLook.Beside -> Offset((BesideStart + 11.dp).toPx(), size.height / 2)
            DockLook.Over -> Offset(size.width / 2, 8.dp.toPx() + 11.dp.toPx())
            DockLook.Row -> Offset(size.width / 2, (DockCellTop + DockIconZone / 2).toPx())
        }
        val r = 30.dp.toPx()
        drawCircle(
            Brush.radialGradient(listOf(pool.copy(alpha = pool.alpha * mark), pool.copy(alpha = 0.5f * pool.alpha * mark), Color.Transparent), center = iconCentre, radius = r),
            radius = r, center = iconCentre,
        )
        drawDockBookmark(ribbon, size.width / 2, mark)
    }
    when (look) {
        DockLook.Beside -> Row(
            modifier
                .heightIn(min = 48.dp)
                .pressScale(interaction, 0.97f)
                .clip(RhyShapes.control)
                .then(drawMark)
                .then(action)
                .padding(start = BesideStart, end = CellPad, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BesideGap),
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
            Text(label, style = style, color = ink, maxLines = 1, softWrap = false)
        }
        DockLook.Over -> Column(
            modifier
                .heightIn(min = 48.dp)
                .pressScale(interaction, 0.97f)
                .clip(RhyShapes.control)
                .then(drawMark)
                .then(action)
                .padding(start = CellPad, end = CellPad, top = 8.dp, bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DockLabelGap),
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
            Text(label, style = style, color = ink, textAlign = TextAlign.Center)
        }
        DockLook.Row -> Column(
            modifier
                .pressScale(interaction, 0.96f)
                .then(drawMark)
                .then(action)
                .padding(start = CellPad, end = CellPad, top = DockCellTop, bottom = DockCellBottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.height(DockIconZone), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
            }
            Text(label, style = style, color = ink, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = DockLabelGap))
        }
    }
}

/** The height every single-row cell gives its icon, so the primary's lozenge and the places' icons share a centre line and the labels share a baseline. */
internal val DockIconZone: Dp = 34.dp
internal val DockCellTop = 6.dp
internal val DockLabelGap = 4.dp
internal val DockCellBottom = 8.dp

/** The silk bookmark's size: wide and long enough to read as a marker of the cell at any scale, ending just above the icon. */
internal val BookmarkWidth: Dp = 16.dp
internal val BookmarkLength: Dp = 12.dp
private val BookmarkNotch: Dp = 4.dp

/**
 * The current place's silk bookmark, hanging from the top edge of its cell (the dock's rule, in one
 * row), centred on [cx]: a strip of the accent with a soft sheen and a swallowtail notch.
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDockBookmark(ribbon: Color, cx: Float, grow: Float = 1f) {
    val w = BookmarkWidth.toPx(); val h = BookmarkLength.toPx() * grow; val notch = BookmarkNotch.toPx() * grow
    val path = Path().apply {
        moveTo(cx - w / 2, 0f); lineTo(cx + w / 2, 0f); lineTo(cx + w / 2, h); lineTo(cx, h - notch); lineTo(cx - w / 2, h); close()
    }
    val shade = Brush.horizontalGradient(
        listOf(lerp(ribbon, Color.Black, 0.22f), ribbon, lerp(ribbon, Color.White, 0.16f), ribbon, lerp(ribbon, Color.Black, 0.12f)),
        startX = cx - w / 2, endX = cx + w / 2,
    )
    drawPath(path, shade)
}
