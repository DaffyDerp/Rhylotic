package com.daffyderp.rhylotic.feature.notes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyMotion
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.pressScale
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.reducedMotion
import com.daffyderp.rhylotic.core.designsystem.rememberHaptics

/**
 * Whether the primary's fan is open and which way the finger is over. Positions are kept in
 * screen coordinates: the button lives in the activity's window, the fan in its own.
 */
@Stable
internal class DockFanState(open: Boolean) {
    var open by mutableStateOf(open)
    var hovered by mutableStateOf<Int?>(null)
    /** The primary button, for mapping the finger to the screen while it slides. */
    internal var button: LayoutCoordinates? = null
    /** The button's bounds on screen, so the fan can rise from it and the scrim leave it lit. */
    var buttonOnScreen by mutableStateOf<Rect?>(null)
    internal val items = HashMap<Int, Rect>()

    fun close() { open = false; hovered = null }

    /** Which way's row is under [screen], with a little forgiveness around each row. */
    fun wayAt(screen: Offset, slack: Float): Int? =
        items.entries.firstOrNull { (_, r) -> r.inflate(slack).contains(screen) }?.key
}

/**
 * The primary action set into the dock. In the single-row dock it is an accent lozenge with the
 * icon, its label in small caps under it like every other cell; stacked (large text) it is an
 * accent pill across the dock with the label beside the icon. Either way a small raised chevron
 * on the button says that holding it offers more.
 *
 * - Tap: [DockPrimary.onClick] (or, while the fan is open, closes it).
 * - Hold: the fan opens with a tick. Slide onto a way and let go to start it; let go elsewhere
 *   and it closes. Hold and let go without sliding and it stays open for a tap.
 * - TalkBack: every way is a custom action; the long-press opens the fan.
 */
@Composable
internal fun DockPrimaryButton(primary: DockPrimary, fan: DockFanState, stacked: Boolean, labelStyle: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val haptics = rememberHaptics()
    val reduced = reducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val ways = primary.ways
    val currentWays by rememberUpdatedState(ways)
    val slack = with(LocalDensity.current) { 8.dp.toPx() }
    val turn by animateFloatAsState(if (fan.open) 1f else 0f, if (reduced) snap() else RhyMotion.snappy(), label = "primaryTurn")
    val hasMore = ways.isNotEmpty()

    val gesture = if (!hasMore) Modifier else Modifier.pointerInput(fan) {
        awaitEachGesture {
            // Watch before the click handling: a tap is left to it, a hold is ours.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val endedEarly = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var ended = false
                while (!ended) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                    ended = c == null || !c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop
                }
                true
            }
            if (endedEarly != null) return@awaitEachGesture
            if (fan.open) {
                while (true) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                    c.consume()
                    if (!c.pressed) break
                }
                return@awaitEachGesture
            }
            fan.open = true
            haptics.tick()
            var slid = false
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                c.consume()
                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) slid = true
                val screen = fan.button?.takeIf { it.isAttached }?.localToScreen(c.position)
                val over = if (screen != null && slid) fan.wayAt(screen, slack) else null
                if (over != fan.hovered) { fan.hovered = over; if (over != null) haptics.tick() }
                if (!c.pressed) {
                    val chosen = over?.let { currentWays.getOrNull(it) }
                    when {
                        chosen != null -> { fan.close(); chosen.start() }
                        slid -> fan.close()
                        else -> fan.hovered = null
                    }
                    break
                }
            }
        }
    }

    val semantics = Modifier
        .semantics {
            if (hasMore) {
                onLongClick(label = primary.waysLabel) { fan.open = true; true }
                customActions = ways.map { w -> CustomAccessibilityAction(w.label) { fan.close(); w.start(); true } }
                if (fan.open) stateDescription = "Showing more ways"
            }
        }
        .clickable(interaction, indication = null, role = Role.Button) { if (fan.open) fan.close() else primary.onClick() }
        // The visible label is the same words; TalkBack reads the description once.
        .semantics { contentDescription = primary.label }

    val track = Modifier.onGloballyPositioned {
        fan.button = it
        fan.buttonOnScreen = Rect(it.localToScreen(Offset.Zero), it.size.toSize())
    }

    if (!stacked) {
        Column(
            modifier
                .then(track)
                .pressScale(interaction, 0.95f)
                .then(gesture)
                .then(semantics)
                .padding(start = CellPad, end = CellPad, top = DockCellTop, bottom = DockCellBottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .height(DockIconZone)
                    .width(60.dp)
                    .raisedSurface(p, RhyShapes.pill, color = p.accent, lifted = true)
                    .clip(RhyShapes.pill)
                    .drawBehind { inkDrop(p.accent, p.dark) },
                contentAlignment = Alignment.Center,
            ) {
                // The icon a little left of centre, and the chevron after it: "more rises from here".
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    PrimaryGlyph(primary.icon, turn, p.onAccent)
                    if (hasMore) MoreNotch(p.onAccent)
                }
            }
            Text(primary.label, style = labelStyle, color = p.ink, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = DockLabelGap))
        }
    } else {
        Row(
            modifier
                .then(track)
                .heightIn(min = 52.dp)
                .pressScale(interaction, 0.98f)
                .raisedSurface(p, RhyShapes.control, color = p.accent, lifted = true)
                .clip(RhyShapes.control)
                .drawBehind { inkDrop(p.accent, p.dark) }
                .then(gesture)
                .then(semantics)
                .padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PrimaryGlyph(primary.icon, turn, p.onAccent)
            Text(
                primary.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = p.onAccent,
                modifier = Modifier.weight(1f),
            )
            if (hasMore) MoreNotch(p.onAccent, Modifier.size(width = 13.dp, height = 7.dp))
        }
    }
}

/** The accent fill with a soft top sheen and a darker foot, like the primary button. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.inkDrop(accent: Color, dark: Boolean) {
    drawRect(Brush.verticalGradient(listOf(lerp(accent, Color.White, if (dark) 0.12f else 0.10f), accent, lerp(accent, Color.Black, 0.12f))))
}

/** The icon, turning into a close mark while the fan is open (tapping then puts the fan away). */
@Composable
private fun PrimaryGlyph(icon: androidx.compose.ui.graphics.vector.ImageVector, turn: Float, tint: Color) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(22.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp).graphicsLayer { alpha = 1f - turn; rotationZ = -40f * turn })
        if (turn > 0.01f) Icon(RhyIcons.Close, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp).graphicsLayer { alpha = turn; rotationZ = 40f * (1f - turn) })
    }
}

/** A tiny raised chevron: "more rises from here". */
@Composable
private fun MoreNotch(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 9.dp, height = 5.dp)) {
        val path = Path().apply { moveTo(0f, size.height); lineTo(size.width / 2, 0f); lineTo(size.width, size.height) }
        drawPath(path, tint.copy(alpha = 0.8f), style = Stroke(1.3.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Puts the fan's window over the whole app window, anchored to its foot (the dock's side). */
private object WholeWindow : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
        IntOffset(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0))
}

/**
 * The fan: in a window of its own over the whole app window (on a tablet too, over both panes), a
 * strong warm scrim with the primary button left lit, and the ways on paper slips rising from it.
 * A tap on the scrim closes it; back closes it.
 */
@Composable
internal fun DockFan(fan: DockFanState, ways: List<DockWay>) {
    val reduced = reducedMotion()
    val shown by animateFloatAsState(if (fan.open) 1f else 0f, if (reduced) snap() else RhyMotion.settle(), label = "fanScrim")
    androidx.activity.compose.BackHandler(enabled = fan.open) { fan.close() }
    if (!fan.open && shown <= 0.01f) return
    // Always a real window, even under inspection (screenshot tests): inline, a popup would be
    // squeezed into the dock's cell, and the fan must cover the whole window, both panes included.
    val inspecting = androidx.compose.ui.platform.LocalInspectionMode.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides false) {
        Popup(popupPositionProvider = WholeWindow, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides inspecting) { FanWindow(fan, ways, shown) }
        }
    }
}

/** The fan's window: the scrim with the button left lit, and the card of ways rising from it. */
@Composable
private fun FanWindow(fan: DockFanState, ways: List<DockWay>, shown: Float) {
    val p = Rhy.palette
    val reduced = reducedMotion()
    var origin by remember { mutableStateOf<Offset?>(null) }
    val density = LocalDensity.current
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.localToScreen(Offset.Zero) }) {
        val hole = fan.buttonOnScreen?.let { b -> origin?.let { o -> b.translate(-o) } }
        // Paper: a deep warm brown at half strength. Dark themes: nearly black, a little stronger.
        val scrim = if (p.dark) Color.Black.copy(alpha = 0.66f) else p.shadow.copy(alpha = 0.55f)
        val holePad = with(density) { 6.dp.toPx() }
        val holeRadius = with(density) { 18.dp.toPx() }
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = shown.coerceIn(0f, 1f) }
                .then(if (fan.open) Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close", role = Role.Button) { fan.close() } else Modifier)
                .testTag("dock-fan-scrim"),
        ) {
            if (hole == null) drawRect(scrim)
            else clipPath(Path().apply { addRoundRect(RoundRect(hole.inflate(holePad), CornerRadius(holeRadius))) }, ClipOp.Difference) { drawRect(scrim) }
        }
        if (hole != null) {
            val gap = with(density) { 14.dp.roundToPx() }
            val margin = with(density) { 16.dp.roundToPx() }
            // One sheet of paper holding the ways, so nothing behind shows between them.
            val sheet by animateFloatAsState(if (fan.open) 1f else 0f, if (reduced) snap() else spring(dampingRatio = 0.78f, stiffness = 520f), label = "fanSheet")
            Column(
                Modifier
                    .layout { m, c ->
                        val placeable = m.measure(c.copy(minWidth = 0, minHeight = 0, maxWidth = (c.maxWidth - margin * 2).coerceAtLeast(0)))
                        layout(c.maxWidth, c.maxHeight) {
                            val x = (hole.center.x - placeable.width / 2f).toInt().coerceIn(margin, (c.maxWidth - margin - placeable.width).coerceAtLeast(margin))
                            val y = (hole.top - holePad - gap - placeable.height).toInt().coerceAtLeast(margin)
                            placeable.place(x, y)
                        }
                    }
                    .graphicsLayer {
                        alpha = sheet.coerceIn(0f, 1f)
                        val sc = 0.92f + 0.08f * sheet.coerceIn(0f, 1.1f)
                        scaleX = sc; scaleY = sc
                        translationY = (1f - sheet.coerceIn(0f, 1f)) * 18.dp.toPx()
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .width(IntrinsicSize.Max)
                    .raisedSurface(p, RhyShapes.card, color = p.raised, lifted = true)
                    .clip(RhyShapes.card)
                    .padding(6.dp)
                    .testTag("dock-fan"),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Listed top to bottom; the first way sits nearest the button.
                for (i in ways.indices.reversed()) {
                    val way = ways[i]
                    val t by animateFloatAsState(
                        if (fan.open) 1f else 0f,
                        when {
                            reduced -> snap()
                            fan.open -> spring(dampingRatio = 0.74f, stiffness = 700f - 110f * i)
                            else -> RhyMotion.snappy()
                        },
                        label = "fanWay$i",
                    )
                    val rise = with(density) { (10.dp * (i + 1)).toPx() }
                    FanRow(
                        way = way,
                        hovered = fan.hovered == i,
                        enabled = fan.open,
                        onClick = { fan.close(); way.start() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { if (fan.open) fan.items[i] = Rect(it.localToScreen(Offset.Zero), it.size.toSize()) }
                            .graphicsLayer {
                                translationY = (1f - t.coerceIn(0f, 1.2f)) * rise
                                alpha = t.coerceIn(0f, 1f)
                            },
                    )
                }
            }
        }
    }
}

/** A way in the fan: its icon and its name in the dock's small capitals; a wash under the finger. */
@Composable
private fun FanRow(way: DockWay, hovered: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val wash by androidx.compose.animation.animateColorAsState(if (hovered) p.accentWash else Color.Transparent, RhyMotion.snappy(), label = "fanHover")
    val ink = if (hovered) p.accentDeep else p.ink
    Row(
        modifier
            .heightIn(min = 52.dp)
            .clip(RhyShapes.control)
            .background(wash)
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, end = 22.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(way.icon, contentDescription = null, tint = if (hovered) p.accent else p.inkSoft, modifier = Modifier.size(22.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(way.label, style = dockLabelStyle().copy(fontSize = 14.sp, lineHeight = 20.sp), color = ink)
            if (way.hint != null) {
                Text(way.hint, style = Rhy.type.caption.copy(fontSize = 13.sp, lineHeight = 18.sp), color = p.inkSoft)
            }
        }
    }
}
