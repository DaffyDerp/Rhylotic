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
import androidx.compose.foundation.layout.offset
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
 * icon, its label in small caps under it like every other cell, and beside it a small raised
 * paper seal with a chevron: "more rises from here". Stacked (only when even normal-size labels
 * can't share a row) it is an accent pill across the dock, the label beside the icon and the
 * chevron at its end.
 *
 * - Tap the lozenge (or its label): [DockPrimary.onClick] (or, while the fan is open, closes it).
 * - Tap the chevron: the fan opens (its own 48dp target, named [DockPrimary.waysLabel]); again closes it.
 * - Hold the lozenge: the fan opens with a tick. Slide onto a way and let go to start it; let go
 *   elsewhere and it closes. Hold and let go without sliding and it stays open for a tap.
 * - While the fan is open the icon turns to a close mark and the label reads "Close".
 * - TalkBack: every way is a custom action; the long-press opens the fan; the chevron is a button.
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
    val label = if (fan.open) PrimaryCloseLabel else primary.label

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
        .semantics { contentDescription = label }
        .testTag("dock-primary")

    // The hold gesture maps the finger from this node's coordinates to the screen, and the fan's
    // scrim leaves the whole primary (lozenge, seal and label) lit.
    val track = Modifier.onGloballyPositioned {
        fan.button = it
        fan.buttonOnScreen = Rect(it.localToScreen(Offset.Zero), it.size.toSize())
    }
    val more: @Composable (Modifier) -> Unit = { m ->
        MoreButton(fan, primary.waysLabel, turn, stacked, m) { haptics.tick() }
    }

    if (!stacked) {
        Box(modifier.then(track)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .pressScale(interaction, 0.95f)
                    .then(gesture)
                    .then(semantics)
                    .padding(start = CellPad, end = CellPad, top = DockCellTop, bottom = DockCellBottom),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The lozenge left of centre, so it and the seal beside it sit centred as one.
                Box(Modifier.height(DockIconZone).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .offset(x = if (hasMore) -(SealSize + SealGap) / 2 else 0.dp)
                            .height(DockIconZone)
                            .width(LozengeWidth)
                            .raisedSurface(p, RhyShapes.pill, color = p.accent, lifted = true)
                            .clip(RhyShapes.pill)
                            .drawBehind { inkDrop(p.accent, p.dark) },
                        contentAlignment = Alignment.Center,
                    ) { PrimaryGlyph(primary.icon, turn, p.onAccent) }
                }
                Text(label, style = labelStyle, color = p.ink, maxLines = 1, softWrap = false, modifier = Modifier.padding(top = DockLabelGap))
            }
            if (hasMore) {
                // Its own 48dp target, centred on the seal; drawn last, so it takes touches over the lozenge's cell.
                more(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(x = (LozengeWidth + SealGap) / 2, y = (DockCellTop + DockIconZone / 2 - 24.dp).coerceAtLeast(0.dp))
                        .size(48.dp),
                )
            }
        }
    } else {
        Row(
            modifier
                .then(track)
                .heightIn(min = 52.dp)
                .pressScale(interaction, 0.98f)
                .raisedSurface(p, RhyShapes.control, color = p.accent, lifted = true)
                .clip(RhyShapes.control)
                .drawBehind { inkDrop(p.accent, p.dark) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp)
                    .then(gesture)
                    .then(semantics)
                    .padding(start = 18.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PrimaryGlyph(primary.icon, turn, p.onAccent)
                // The dock's own Literata small caps, in the pill's ink: one family across the dock.
                Text(label, style = labelStyle, color = p.onAccent, modifier = Modifier.weight(1f))
            }
            if (hasMore) more(Modifier.size(52.dp))
        }
    }
}

/** What the primary's label reads while its fan is open. */
internal const val PrimaryCloseLabel = "Close"

private val LozengeWidth = 52.dp
private val SealSize = 26.dp
private val SealGap = 4.dp

/**
 * The "more ways" chevron as a button of its own: a small raised paper seal beside the lozenge
 * (or the end of the stacked pill), its chevron pointing up while closed and down while open.
 */
@Composable
private fun MoreButton(fan: DockFanState, description: String, turn: Float, stacked: Boolean, modifier: Modifier, onOpen: () -> Unit) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .pressScale(interaction, 0.9f)
            .clickable(interaction, indication = null, role = Role.Button) { if (fan.open) fan.close() else { fan.open = true; onOpen() } }
            .semantics {
                contentDescription = description
                if (fan.open) stateDescription = "Showing more ways"
            }
            .testTag("dock-more"),
        contentAlignment = Alignment.Center,
    ) {
        if (stacked) {
            // On the pill: a hairline divider and the chevron in the pill's ink.
            Box(Modifier.fillMaxSize().drawBehind {
                drawLine(p.onAccent.copy(alpha = 0.35f), Offset(0f, size.height * 0.25f), Offset(0f, size.height * 0.75f), strokeWidth = 1.dp.toPx())
            })
            MoreNotch(p.onAccent, turn, Modifier.size(width = 13.dp, height = 7.dp))
        } else {
            Box(
                Modifier
                    .size(SealSize)
                    .raisedSurface(p, RhyShapes.pill, color = p.raised, lifted = true)
                    .clip(RhyShapes.pill),
                contentAlignment = Alignment.Center,
            ) { MoreNotch(p.accent, turn, Modifier.size(width = 11.dp, height = 6.dp)) }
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

/** A small chevron: "more rises from here". It turns over (pointing down) as the fan opens. */
@Composable
private fun MoreNotch(tint: Color, turn: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.graphicsLayer { rotationZ = 180f * turn }) {
        val path = Path().apply { moveTo(0f, size.height); lineTo(size.width / 2, 0f); lineTo(size.width, size.height) }
        drawPath(path, tint, style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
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

/**
 * The fan's window: the scrim with the button left lit, and the ways as a small hand of index
 * cards rising from it, each tilted a little and nudged off the line like cards fanned from the
 * thumb. The first way sits nearest the button. Each card springs up from the button in turn;
 * with reduced motion they are simply there.
 */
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
            val spacing = with(density) { FanCardSpacing.roundToPx() }
            val cardMax = with(density) { 320.dp.roundToPx() }
            androidx.compose.ui.layout.Layout(
                content = {
                    for (i in ways.indices) {
                        val way = ways[i]
                        FanCard(
                            way = way,
                            index = i,
                            hovered = fan.hovered == i,
                            open = fan.open,
                            reduced = reduced,
                            onClick = { fan.close(); way.start() },
                            // Recorded before the card's own tilt and rise, so slide-to-choose sees where it settles.
                            track = Modifier.onGloballyPositioned { if (fan.open) fan.items[i] = Rect(it.localToScreen(Offset.Zero), it.size.toSize()) },
                        )
                    }
                },
                modifier = Modifier.fillMaxSize().testTag("dock-fan"),
            ) { measurables, c ->
                // One width for every card (the widest one's), so the hand reads as one set.
                val widest = measurables.maxOfOrNull { it.maxIntrinsicWidth(c.maxHeight) } ?: 0
                val w = widest.coerceAtMost(minOf(cardMax, (c.maxWidth - margin * 2).coerceAtLeast(0)))
                val placeables = measurables.map { it.measure(androidx.compose.ui.unit.Constraints(minWidth = w, maxWidth = w, maxHeight = c.maxHeight)) }
                layout(c.maxWidth, c.maxHeight) {
                    var bottom = (hole.top - holePad - gap).toInt()
                    placeables.forEachIndexed { i, pl ->
                        val nudge = FanNudge[i % FanNudge.size].roundToPx()
                        val x = (hole.center.x - pl.width / 2f + nudge).toInt().coerceIn(margin, (c.maxWidth - margin - pl.width).coerceAtLeast(margin))
                        val y = (bottom - pl.height).coerceAtLeast(margin)
                        pl.place(x, y)
                        bottom = y - spacing
                    }
                }
            }
        }
    }
}

/** Each card's tilt (degrees) and sideways nudge, nearest the button first: a loosely fanned hand, not a menu. */
private val FanTilt = floatArrayOf(-1.8f, 2.0f, -1.2f, 2.6f)
private val FanNudge = listOf(0.dp, 10.dp, (-8).dp, 6.dp)
private val FanCardSpacing = 10.dp

/**
 * A way in the fan, as an index card: raised paper with a faint red margin rule, the icon left of
 * the rule, the name in the dock's small capitals and its hint in italic to the right. Under the
 * finger it lifts and takes the accent wash.
 */
@Composable
private fun FanCard(way: DockWay, index: Int, hovered: Boolean, open: Boolean, reduced: Boolean, onClick: () -> Unit, track: Modifier) {
    val p = Rhy.palette
    val density = LocalDensity.current
    val t = remember { androidx.compose.animation.core.Animatable(if (open && reduced) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(open, reduced) {
        when {
            reduced -> t.snapTo(if (open) 1f else 0f)
            open -> { kotlinx.coroutines.delay(index * 45L); t.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 380f)) }
            else -> t.animateTo(0f, androidx.compose.animation.core.tween(110))
        }
    }
    val lift by animateFloatAsState(if (hovered) 1f else 0f, if (reduced) snap() else RhyMotion.snappy(), label = "fanLift")
    val wash by androidx.compose.animation.animateColorAsState(if (hovered) p.accentWash else p.raised, RhyMotion.snappy(), label = "fanHover")
    val ink = if (hovered) p.accentDeep else p.ink
    val tilt = FanTilt[index % FanTilt.size]
    val rise = with(density) { (64.dp * (index + 1)).toPx() }
    val rule = p.accent.copy(alpha = if (p.dark) 0.45f else 0.30f)
    Row(
        track
            .graphicsLayer {
                val k = t.value
                alpha = k.coerceIn(0f, 1f)
                // From the button: lower, smaller, more tilted; then up into the hand.
                translationY = (1f - k) * rise
                rotationZ = tilt * (1f + 2.5f * (1f - k)) * (1f - 0.6f * lift)
                val sc = (0.72f + 0.28f * k) * (1f + 0.035f * lift)
                scaleX = sc; scaleY = sc
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .heightIn(min = 56.dp)
            .raisedSurface(p, RhyShapes.card, color = wash, lifted = true)
            .clip(RhyShapes.card)
            .drawBehind {
                val x = (FanCardStart + 22.dp + FanCardRuleGap).toPx()
                drawLine(rule, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.dp.toPx())
            }
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = open, role = Role.Button, onClick = onClick)
            .padding(start = FanCardStart, end = 22.dp, top = 10.dp, bottom = 10.dp)
            .testTag("dock-fan-card"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(FanCardRuleGap * 2),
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

private val FanCardStart = 14.dp
private val FanCardRuleGap = 12.dp
