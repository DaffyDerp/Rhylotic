package com.daffyderp.rhylotic.feature.notes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyFab
import com.daffyderp.rhylotic.core.designsystem.RhyMotion
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.reducedMotion
import com.daffyderp.rhylotic.core.designsystem.rememberHaptics

/** The New note button's height, and the room it keeps from the bar and the screen edge. */
internal val NewNoteButtonHeight = 56.dp
internal val NewNoteButtonMargin = 16.dp

/** One of the other ways to start a note, offered in the fan above the New note button. */
@Stable
class NewNoteWay(val label: String, val icon: ImageVector, val start: () -> Unit)

/** Whether the fan is open and which way the finger is over, plus where things are for the slide. */
@Stable
internal class NewNoteFan(open: Boolean) {
    var open by mutableStateOf(open)
    var hovered by mutableStateOf<Int?>(null)
    internal var button: LayoutCoordinates? = null
    internal val items = HashMap<Int, Rect>()

    fun close() { open = false; hovered = null }

    /** Which way's row is under [root], with a little forgiveness around each row. */
    fun wayAt(root: Offset, slack: Float): Int? =
        items.entries.firstOrNull { (_, r) -> r.inflate(slack).contains(root) }?.key
}

/**
 * The layer that holds the New note button: it floats at the bottom end, [bottom] above the
 * screen's foot (the bar's height), and a press-and-hold fans the other ways to start a note
 * above it over a soft scrim.
 *
 * - Tap: a new note.
 * - Hold: the fan opens with a tick. Slide onto a way and let go to start it (a tick as each
 *   way is reached); let go anywhere else and it closes. Hold and let go without sliding and the
 *   fan stays open for a tap; a tap outside closes it.
 * - TalkBack: every way is a custom action on the button, and its long-press opens the fan.
 */
@Composable
internal fun NewNoteLayer(
    ways: List<NewNoteWay>,
    onCreateNote: () -> Unit,
    expanded: Boolean,
    bottom: Dp,
    modifier: Modifier = Modifier,
    initiallyOpen: Boolean = false,
) {
    val fan = remember { NewNoteFan(initiallyOpen) }
    val p = Rhy.palette
    val reduced = reducedMotion()
    val haptics = rememberHaptics()
    val shown by animateFloatAsState(if (fan.open) 1f else 0f, if (reduced) snap() else RhyMotion.settle(), label = "fanScrim")
    androidx.activity.compose.BackHandler(enabled = fan.open) { fan.close() }

    Box(modifier.fillMaxSize()) {
        if (fan.open || shown > 0.01f) {
            // The scrim: warm and soft in Paper, deeper in the dark themes. A tap on it closes the fan.
            val scrim = (if (p.dark) Color.Black else p.shadow).copy(alpha = if (p.dark) 0.52f else 0.28f)
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = shown.coerceIn(0f, 1f) }
                    .background(scrim)
                    .then(
                        if (fan.open) Modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close", role = Role.Button) { fan.close() }
                        else Modifier,
                    )
                    .testTag("new-note-scrim"),
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .padding(start = NewNoteButtonMargin, end = NewNoteButtonMargin, bottom = bottom + NewNoteButtonMargin),
            horizontalAlignment = Alignment.End,
        ) {
            if (fan.open || shown > 0.01f) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("new-note-fan")) {
                    // Listed top to bottom; the first way in the list sits nearest the button.
                    for (i in ways.indices.reversed()) {
                        val way = ways[i]
                        val t by animateFloatAsState(
                            if (fan.open) 1f else 0f,
                            when {
                                reduced -> snap()
                                fan.open -> spring(dampingRatio = 0.66f, stiffness = 620f - 110f * i)
                                else -> RhyMotion.snappy()
                            },
                            label = "fanWay$i",
                        )
                        val rise = with(androidx.compose.ui.platform.LocalDensity.current) { (28.dp * (i + 1)).toPx() }
                        FanRow(
                            way = way,
                            hovered = fan.hovered == i,
                            enabled = fan.open,
                            onClick = { fan.close(); way.start() },
                            modifier = Modifier
                                .onGloballyPositioned { if (fan.open) fan.items[i] = it.boundsInRoot() }
                                .graphicsLayer {
                                    val k = t.coerceIn(0f, 1.2f)
                                    translationY = (1f - k) * rise
                                    alpha = t.coerceIn(0f, 1f)
                                    val sc = 0.86f + 0.14f * k
                                    scaleX = sc; scaleY = sc
                                    transformOrigin = TransformOrigin(1f, 1f)
                                },
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            NewNoteButton(
                fan = fan,
                ways = ways,
                expanded = expanded,
                onCreateNote = onCreateNote,
                onOpen = { haptics.tick() },
                onHover = { haptics.tick() },
            )
        }
    }
}

/** The ink-drop button itself, with the hold-and-slide gesture and the accessibility actions. */
@Composable
private fun NewNoteButton(
    fan: NewNoteFan,
    ways: List<NewNoteWay>,
    expanded: Boolean,
    onCreateNote: () -> Unit,
    onOpen: () -> Unit,
    onHover: () -> Unit,
) {
    val currentWays by rememberUpdatedState(ways)
    val open by rememberUpdatedState(onOpen)
    val hover by rememberUpdatedState(onHover)
    val slack = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    RhyFab(
        // Tapping while the fan is open puts it away; otherwise it starts a note.
        onClick = { if (fan.open) fan.close() else onCreateNote() },
        icon = RhyIcons.Quill,
        text = "New note",
        expanded = expanded || fan.open,
        modifier = Modifier
            .semantics {
                onLongClick(label = "More ways to start a note") { fan.open = true; true }
                customActions = ways.map { w -> CustomAccessibilityAction(w.label) { fan.close(); w.start(); true } }
            }
            .onGloballyPositioned { fan.button = it }
            .pointerInput(fan) {
                awaitEachGesture {
                    // Watch before the button's own click handling: a tap is left to it, a hold is ours.
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // Ends early on a lift (a tap), a lost pointer, or a move past the slop (not a hold).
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
                        // Already open (held again): treat as a plain hold, nothing more to do.
                        while (true) {
                            val e = awaitPointerEvent(PointerEventPass.Initial)
                            val c = e.changes.firstOrNull { it.id == down.id } ?: break
                            c.consume()
                            if (!c.pressed) break
                        }
                        return@awaitEachGesture
                    }
                    fan.open = true
                    open()
                    var slid = false
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        c.consume()
                        if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) slid = true
                        val root = fan.button?.takeIf { it.isAttached }?.localToRoot(c.position)
                        val over = if (root != null && slid) fan.wayAt(root, slack) else null
                        if (over != fan.hovered) { fan.hovered = over; if (over != null) hover() }
                        if (!c.pressed) {
                            val chosen = over?.let { currentWays.getOrNull(it) }
                            when {
                                chosen != null -> { fan.close(); chosen.start() }
                                slid -> fan.close()
                                // A plain hold: the fan stays open for a tap.
                                else -> fan.hovered = null
                            }
                            break
                        }
                    }
                }
            },
    )
}

/** A way in the fan: its label on a paper slip, then its icon in a small round button. */
@Composable
private fun FanRow(way: NewNoteWay, hovered: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val lift by animateFloatAsState(if (hovered) 1f else 0f, RhyMotion.snappy(), label = "fanHover")
    Row(
        modifier
            .heightIn(min = 48.dp)
            .clickable(remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .graphicsLayer { val s = 1f + 0.04f * lift; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(1f, 0.5f) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .widthIn(max = 260.dp)
                .raisedSurface(p, RhyShapes.pill, color = if (hovered) p.accentWash else p.raised, lifted = true)
                .padding(horizontal = 16.dp, vertical = 9.dp),
        ) {
            Text(
                way.label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = if (hovered) p.accentDeep else p.ink,
            )
        }
        // Centred on the New note button's round end: 4dp in from its edge.
        Box(
            Modifier
                .padding(end = 4.dp)
                .size(48.dp)
                .raisedSurface(p, RhyShapes.pill, color = if (hovered) p.accent else p.raised, lifted = true),
            contentAlignment = Alignment.Center,
        ) {
            Icon(way.icon, contentDescription = null, tint = if (hovered) p.onAccent else p.ink, modifier = Modifier.size(22.dp))
        }
    }
}
