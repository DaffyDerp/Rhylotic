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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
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

/**
 * The bottom of every top-level screen: a strip of grained paper under a hairline rule, holding
 * the four [Place]s and, optionally, the screen's [primary] action in the middle. The primary is
 * part of the dock's own layout, so it never floats over content: lists only need to end at the
 * dock (Scaffold's bottom padding does that).
 *
 * The current place is inked in the accent under a silk bookmark that hangs from the rule, over a
 * soft pool of the accent wash. The others stay soft ink.
 *
 * Semantics: the places are a selectable group of [Role.Tab]s with the current one selected.
 * They are announced as tabs because Notes, Tasks, Web and Settings are true top-level
 * destinations that each show this same dock (switching keeps you at the top level, it doesn't
 * push a screen). If a screen ever shows the dock while acting as a pushed screen, it must not
 * mark a place current.
 *
 * Labels grow with the font scale. When the widest one no longer fits its share of one row, the
 * dock stacks instead: the primary across the width, then the places two to a row with the icon
 * beside the label. Nothing shrinks, nothing clips.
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
            centre = primary?.let { pr -> { m, stacked, style -> DockPrimaryButton(pr, fan, stacked, style, m) } },
            centreLabel = primary?.label,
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

/** The dock's label: the small-caps meta style. It is in sp, so it grows with the font scale. */
@Composable
internal fun dockLabelStyle(): TextStyle = Rhy.type.meta

internal val DockCellGap = 4.dp
private val DockSidePad = 8.dp
internal val CellPad = 4.dp

/** How a dock's cells are drawn. */
internal enum class DockLook {
    /** One row: icon over label; the current place's bookmark hangs from the dock's rule. */
    Row,
    /** Two to a row (large text): icon beside label. */
    Beside,
    /** Two to a row, when even that is too narrow for a label beside its icon: icon over label. */
    Over,
}

/**
 * Lays out a dock's cells: one row when every label fits (with [centre], labelled [centreLabel],
 * in the middle), otherwise the centre across the width and the cells two to a row. In one row
 * the cells share the width equally when they can; when a long label (Settings, New note) needs
 * more, each cell takes its label's width plus an equal share of what is left. [cell] gets its
 * index, its modifier, its [DockLook] and the label style to use.
 */
@Composable
internal fun DockLayout(
    labels: List<String>,
    centre: (@Composable (Modifier, stacked: Boolean, style: TextStyle) -> Unit)? = null,
    centreLabel: String? = null,
    group: Modifier = Modifier,
    cell: @Composable (index: Int, modifier: Modifier, look: DockLook, style: TextStyle) -> Unit,
) {
    val base = dockLabelStyle()
    val tight = base.copy(letterSpacing = 0.02.em)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = DockSidePad)) {
        val hasCentre = centre != null
        val half = labels.size / 2
        // The row's labels in order, the centre's in the middle.
        val rowLabels = if (hasCentre) labels.take(half) + (centreLabel ?: "") + labels.drop(half) else labels
        val centreMin = with(density) { (CentreMinWidth).roundToPx() }
        val pad = with(density) { (CellPad * 2).roundToPx() }
        val total = with(density) { (maxWidth - DockCellGap * (rowLabels.size - 1)).roundToPx() }
        val gridCell = (maxWidth - DockCellGap) / 2
        val besideAvail = with(density) { (gridCell - BesideStart - CellPad - 22.dp - BesideGap).roundToPx() }
        val overAvail = with(density) { (gridCell - CellPad * 2).roundToPx() }
        val plan = remember(rowLabels, base, total, besideAvail, overAvail, density) {
            fun widths(s: TextStyle) = rowLabels.mapIndexed { i, l ->
                val w = measurer.measure(l, s, maxLines = 1, softWrap = false).size.width + pad
                if (hasCentre && i == half) maxOf(w, centreMin) else w
            }
            fun row(s: TextStyle): List<Int>? {
                val need = widths(s)
                val equal = total / rowLabels.size
                if (need.all { it <= equal }) return List(rowLabels.size) { equal }
                val spare = total - need.sum()
                return if (spare >= 0) need.map { it + spare / rowLabels.size } else null
            }
            fun grid(s: TextStyle, avail: Int) = labels.all { measurer.measure(it, s, maxLines = 1, softWrap = false).size.width <= avail }
            listOf(base, tight).firstNotNullOfOrNull { s -> row(s)?.let { DockPlan(DockLook.Row, s, it) } }
                ?: listOf(base, tight).firstOrNull { grid(it, besideAvail) }?.let { DockPlan(DockLook.Beside, it) }
                ?: DockPlan(DockLook.Over, listOf(base, tight).firstOrNull { grid(it, overAvail) } ?: tight)
        }
        val style = plan.style
        if (plan.look == DockLook.Row) {
            val w = plan.widths.map { with(density) { it.toDp() } }
            Row(Modifier.fillMaxWidth().then(group), horizontalArrangement = Arrangement.spacedBy(DockCellGap)) {
                var k = 0
                for (i in labels.indices) {
                    if (centre != null && i == half) centre(Modifier.width(w[k++]), false, style)
                    cell(i, Modifier.width(w[k++]), plan.look, style)
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
                if (centre != null) centre(Modifier.fillMaxWidth().padding(bottom = 4.dp), true, style)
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

private class DockPlan(val look: DockLook, val style: TextStyle, val widths: List<Int> = emptyList())

/** The primary's lozenge (60dp) and its cell padding: the least the centre cell can be. */
private val CentreMinWidth = 68.dp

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
    val pool = p.accentWash
    val ribbon = p.accent
    val action = if (selected != null) {
        Modifier.selectable(on, interaction, indication = null, role = Role.Tab) { if (!on) haptics.tick(); onClick() }
    } else {
        Modifier.clickable(interaction, indication = null, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
    }
    val beside = look == DockLook.Beside
    val drawMark = Modifier.drawBehind {
        if (mark <= 0.01f) return@drawBehind
        // A soft pool of the wash behind the icon, like lamplight on paper: no pill, no edge.
        val iconCentre = when (look) {
            DockLook.Beside -> Offset((BesideStart + 11.dp).toPx(), size.height / 2)
            DockLook.Over -> Offset(size.width / 2, 8.dp.toPx() + 11.dp.toPx())
            DockLook.Row -> Offset(size.width / 2, (DockCellTop + DockIconZone / 2).toPx())
        }
        val r = 32.dp.toPx()
        drawCircle(
            Brush.radialGradient(listOf(pool.copy(alpha = mark), pool.copy(alpha = 0.45f * mark), Color.Transparent), center = iconCentre, radius = r),
            radius = r, center = iconCentre,
        )
        val shade = Brush.horizontalGradient(listOf(lerp(ribbon, Color.Black, 0.18f), ribbon, lerp(ribbon, Color.White, 0.14f), ribbon))
        if (look == DockLook.Row) {
            // The silk bookmark hanging from the dock's top edge over the current place.
            val w = 12.dp.toPx(); val h = 7.dp.toPx() * mark
            val cx = iconCentre.x
            val path = Path().apply {
                moveTo(cx - w / 2, 0f); lineTo(cx + w / 2, 0f); lineTo(cx + w / 2, h); lineTo(cx, h - 3.dp.toPx() * mark); lineTo(cx - w / 2, h); close()
            }
            drawPath(path, shade)
        } else {
            // Stacked cells don't touch the rule: the bookmark lies along the cell's leading edge instead.
            val h = 18.dp.toPx() * mark; val w = 3.dp.toPx()
            drawRoundRect(ribbon, topLeft = Offset(0f, size.height / 2 - h / 2), size = androidx.compose.ui.geometry.Size(w, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2))
        }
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
