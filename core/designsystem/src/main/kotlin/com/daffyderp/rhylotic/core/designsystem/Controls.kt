package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// ------------------------------------------------------------------ Buttons (DESIGN.md §6)

/**
 * The primary action: accent fill with a soft top sheen and a darker bottom edge, like a pressed
 * leather label. Pressing sinks it a dp. One per screen at most.
 */
@Composable
fun RhyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Rhy.palette.accent,
    contentColor: Color = Rhy.palette.onAccent,
    compact: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val sink by animateFloatAsState(if (pressed) 1f else 0f, RhyMotion.snappy(), label = "sink")
    val p = Rhy.palette
    Row(
        modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = if (compact) 44.dp else 52.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .graphicsLayer { translationY = sink * 1.dp.toPx() }
            .clip(RhyShapes.control)
            .drawBehind {
                val r = CornerRadius(14.dp.toPx())
                drawRoundRect(lerp(color, Color.Black, 0.22f), cornerRadius = r)
                drawRoundRect(
                    Brush.verticalGradient(listOf(lerp(color, Color.White, if (p.dark) 0.10f else 0.08f), color)),
                    size = Size(size.width, size.height - (1.5f - sink).dp.toPx()),
                    cornerRadius = r,
                )
                if (pressed) drawRoundRect(Color.Black.copy(alpha = 0.06f), cornerRadius = r)
            }
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 18.dp else 22.dp, vertical = if (compact) 9.dp else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = MaterialTheme.typography.labelLarge.letterSpacing),
        ) { content() }
    }
}

/** A secondary action: a raised paper button with the soft shadow, in ink. */
@Composable
fun RhySecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = Rhy.palette.ink,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val p = Rhy.palette
    Row(
        modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .pressScale(interaction, 0.97f)
            .raisedSurface(p, RhyShapes.control)
            .clip(RhyShapes.control)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor, LocalTextStyle provides MaterialTheme.typography.labelLarge) { content() }
    }
}

/**
 * A quiet action: text in the accent; pressing lays a wash behind it. Dialog actions use these.
 * The accent marks a screen's one primary action (DESIGN.md §3, "One accent"): pass
 * `contentColor = Rhy.palette.ink` for secondary actions. In a dialog's dismiss slot it is ink by default.
 */
@Composable
fun RhyTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = if (LocalDismissSlot.current) Rhy.palette.ink else Rhy.palette.accent,
    content: @Composable RowScope.() -> Unit,
) {
    // A dialog's confirming action is its one primary: an inked pill rather than a text link,
    // so every dialog has the same clear "this one" (RhyAlertDialog marks the slot).
    if (LocalConfirmSlot.current) {
        RhyButton(onClick, modifier.heightIn(min = 44.dp), enabled = enabled, color = contentColor, contentColor = if (contentColor == Rhy.palette.danger) Rhy.palette.onDanger else Rhy.palette.onAccent, compact = true, content = content)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val wash by animateColorAsState(if (pressed) contentColor.copy(alpha = 0.12f) else Color.Transparent, RhyMotion.snappy(), label = "wash")
    Row(
        modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 44.dp)
            .minimumInteractiveComponentSize()
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RhyShapes.control)
            .background(wash)
            .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides contentColor,
            LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        ) { content() }
    }
}

// ------------------------------------------------------------------ Chips

/**
 * A choice chip: a recessed pill at rest; chosen, it fills with the accent wash and a small ink dot
 * springs in before the label. 36dp tall, 48dp to the touch.
 */
@Composable
fun RhyChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val p = Rhy.palette
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) p.accentWash else p.sunken, RhyMotion.snappy(), label = "chipFill")
    val ink by animateColorAsState(if (selected) p.accentDeep else p.ink, RhyMotion.snappy(), label = "chipInk")
    Box(modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .heightIn(min = 36.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .pressScale(interaction, 0.96f)
                .clip(RhyShapes.pill)
                .background(fill)
                .toggleable(selected, interaction, indication = null, enabled = enabled, role = Role.Checkbox) { haptics.tick(); onClick() }
                .padding(start = if (leadingIcon != null || selected) 12.dp else 16.dp, end = if (trailingIcon != null) 10.dp else 16.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides ink, LocalTextStyle provides MaterialTheme.typography.labelLarge) {
                if (leadingIcon != null) Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { leadingIcon() }
                else AnimatedVisibility(selected, enter = scaleIn(RhyMotion.lively()) + fadeIn(), exit = scaleOut(RhyMotion.snappy()) + fadeOut()) {
                    Box(Modifier.size(6.dp).background(p.accent, RhyShapes.pill))
                }
                label()
                if (trailingIcon != null) Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { trailingIcon() }
            }
        }
    }
}

/** An action chip: a raised paper pill that does something when tapped (as opposed to choosing). */
@Composable
fun RhyActionChip(
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    /** What a tap does, as TalkBack says it ("Use glad"), and other things it can do. */
    onClickLabel: String? = null,
    actions: List<androidx.compose.ui.semantics.CustomAccessibilityAction> = emptyList(),
) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .heightIn(min = 36.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .pressScale(interaction, 0.96f)
                .raisedSurface(p, RhyShapes.pill, color = p.page)
                .clip(RhyShapes.pill)
                .then(if (actions.isEmpty()) Modifier else Modifier.semantics { customActions = actions })
                .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
                .padding(start = if (leadingIcon != null) 12.dp else 16.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompositionLocalProvider(LocalContentColor provides p.ink, LocalTextStyle provides MaterialTheme.typography.labelLarge) {
                if (leadingIcon != null) Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) { leadingIcon() }
                label()
            }
        }
    }
}

// ------------------------------------------------------------------ Checkbox and switch

/**
 * The ink-tick checkbox: a soft square drawn in ink. Ticking draws the stroke like a pen, with a
 * small overshoot and a blot where the nib lifts, plus a tick of haptics.
 */
@Composable
fun RhyCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** The box's side; a note's tasks size it to their text (as the editor draws it). */
    boxSize: androidx.compose.ui.unit.Dp = 22.dp,
) {
    val p = Rhy.palette
    val haptics = rememberHaptics()
    val progress by animateFloatAsState(if (checked) 1f else 0f, if (checked) RhyMotion.lively() else RhyMotion.snappy(), label = "tick")
    val fill by animateColorAsState(if (checked) p.accentWash else Color.Transparent, RhyMotion.snappy(), label = "boxFill")
    val box by animateColorAsState(if (checked) p.accent else p.inkSoft, RhyMotion.snappy(), label = "boxInk")
    val toggle = if (onCheckedChange != null) Modifier.toggleable(checked, remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.Checkbox) {
        if (it) haptics.tick(); onCheckedChange(it)
    } else Modifier.semantics { role = Role.Checkbox }
    val path = remember { Path() }
    val seg = remember { Path() }
    val measure = remember { PathMeasure() }
    Box(modifier.minimumInteractiveComponentSize().then(toggle).alpha(if (enabled) 1f else 0.4f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(boxSize)) {
            val s = size.minDimension
            val u = s / 22f // drawn on a 22-unit square, so a larger box keeps its proportions
            val stroke = 1.5f * u
            val r = CornerRadius(6f * u)
            drawRoundRect(fill, cornerRadius = r)
            drawRoundRect(box, topLeft = Offset(stroke / 2, stroke / 2), size = Size(s - stroke, s - stroke), cornerRadius = r, style = Stroke(stroke))
            if (progress > 0.001f) {
                path.reset()
                path.moveTo(s * 0.24f, s * 0.53f)
                path.cubicTo(s * 0.33f, s * 0.60f, s * 0.38f, s * 0.67f, s * 0.43f, s * 0.75f)
                path.cubicTo(s * 0.55f, s * 0.52f, s * 0.68f, s * 0.36f, s * 0.86f, s * 0.20f)
                measure.setPath(path, false)
                seg.reset()
                val len = measure.length * progress.coerceIn(0f, 1.08f).coerceAtMost(1f)
                measure.getSegment(0f, len, seg, true)
                drawPath(seg, p.ink, style = Stroke(2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                if (progress > 0.96f) {
                    val end = measure.getPosition(measure.length)
                    drawCircle(p.ink, radius = 1.35f * u * ((progress - 0.96f) / 0.04f).coerceIn(0f, 1f), center = end)
                }
            }
        }
    }
}

/**
 * An ink-and-ivory toggle: on, ink fills the recessed track from the thumb outward ([switchOnColor]).
 * Not the accent: a switch is a setting, and the accent is kept for the screen's one primary action
 * (DESIGN.md §3, "One accent"). The ink track reaches 3:1 against the off track and the card in every
 * theme; the thumb reaches 3:1 against the lit track ([switchThumbColor]).
 */
@Composable
fun RhySwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val p = Rhy.palette
    val haptics = rememberHaptics()
    val t by animateFloatAsState(if (checked) 1f else 0f, RhyMotion.settle(), label = "switch")
    val toggle = if (onCheckedChange != null) Modifier.toggleable(checked, remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.Switch) {
        haptics.tick(); onCheckedChange(it)
    } else Modifier.semantics { role = Role.Switch }
    Box(modifier.minimumInteractiveComponentSize().then(toggle).alpha(if (enabled) 1f else 0.4f), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(width = 50.dp, height = 30.dp).drawBehind {
                val h = size.height
                drawRoundRect(p.sunken, cornerRadius = CornerRadius(h / 2))
                val x = h / 2 + (size.width - h) * t
                if (t > 0.01f) drawRoundRect(switchOnColor(p).copy(alpha = t), size = Size(x + h / 2, h), cornerRadius = CornerRadius(h / 2))
                drawCircle(Color.Black.copy(alpha = if (p.dark) 0.35f else 0.14f), radius = h / 2 - 3.dp.toPx(), center = Offset(x, h / 2 + 1.dp.toPx()))
                drawCircle(lerp(switchThumbColor(p, false), switchThumbColor(p, true), t), radius = h / 2 - 3.dp.toPx(), center = Offset(x, h / 2))
            },
        )
    }
}

/**
 * The colour of a switch's track when on: ink. A setting is not the screen's primary action, so never
 * the accent, and it must not look like it either: gilt sat too near the accent in Lamplight (brass
 * beside amber), so Settings read as all amber. Ink is far from every theme's accent and reaches well
 * over 3:1 against the off track and the card.
 */
fun switchOnColor(p: RhyPalette): Color = p.ink

/**
 * The thumb: ivory, raised on Paper's dark ink track; on a dark theme's pale ink track an ivory thumb
 * would melt in, so there it turns to the page's dark, and "on" reads at a glance (3:1 or more).
 */
fun switchThumbColor(p: RhyPalette, on: Boolean): Color = when {
    !p.dark -> p.raised
    on -> p.page
    else -> lerp(p.ink, p.raised, 0.15f)
}

/** A radio dot in ink: an outline ring, with the accent dot springing in when chosen. */
@Composable
fun RhyRadio(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val p = Rhy.palette
    val dot by animateFloatAsState(if (selected) 1f else 0f, RhyMotion.lively(), label = "radio")
    val click = if (onClick != null) Modifier.clickable(remember { MutableInteractionSource() }, indication = null, enabled = enabled, role = Role.RadioButton, onClick = onClick) else Modifier
    Box(modifier.minimumInteractiveComponentSize().then(click).alpha(if (enabled) 1f else 0.4f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(20.dp)) {
            drawCircle(if (selected) p.accent else p.inkSoft, radius = size.minDimension / 2 - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
            if (dot > 0f) drawCircle(p.accent, radius = 4.5.dp.toPx() * dot)
        }
    }
}

/** A row of mutually exclusive choices on one recessed track; the chosen one is a raised tile. */
@Composable
fun <T> RhySegmented(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    label: (T) -> String,
    modifier: Modifier = Modifier,
) {
    val p = Rhy.palette
    val haptics = rememberHaptics()
    Row(modifier.sunkenSurface(p, RhyShapes.control).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (o in options) {
            val on = o == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp)
                    .then(if (on) Modifier.raisedSurface(p, androidx.compose.foundation.shape.RoundedCornerShape(11.dp)) else Modifier)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(11.dp))
                    .toggleable(on, remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { if (!on) { haptics.tick(); onSelect(o) } }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.material3.Text(
                    label(o),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) p.ink else p.inkSoft,
                    maxLines = 2,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Progress and sliders

/**
 * Progress as an ink line drawn along a faint rule. With [progress] null it is a short stroke that
 * travels the rule (a still stroke in previews and tests).
 */
@Composable
fun RhyProgressBar(progress: Float?, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val still = androidx.compose.ui.platform.LocalInspectionMode.current || reducedMotion()
    val travel = if (progress == null && !still) {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "progress")
        t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.FastOutSlowInEasing)), label = "travel").value
    } else 0.3f
    val shown by animateFloatAsState(progress ?: 0f, RhyMotion.settle(), label = "progressValue")
    Canvas(modifier.fillMaxWidthCompat().size(height = 4.dp, width = 0.dp).semantics {
        if (progress != null) progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(progress, 0f..1f)
    }) {
        val y = size.height / 2
        drawLine(p.inkFaint.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), cap = StrokeCap.Round)
        if (progress != null) {
            drawLine(p.accent, Offset(0f, y), Offset(size.width * shown, y), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        } else {
            val w = size.width * 0.28f
            val x = -w + (size.width + w) * travel
            drawLine(p.accent, Offset(x.coerceAtLeast(0f), y), Offset((x + w).coerceAtMost(size.width), y), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

private fun Modifier.fillMaxWidthCompat() = this.fillMaxWidth()

/** A small waiting mark: three ink dots breathing in turn. For buttons, dialogs and rows. */
@Composable
fun RhyInkDots(modifier: Modifier = Modifier, color: Color = Rhy.palette.ink) {
    val still = androidx.compose.ui.platform.LocalInspectionMode.current || reducedMotion()
    val phase = if (still) 0.33f else {
        val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "dots")
        t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1200, easing = androidx.compose.animation.core.LinearEasing)), label = "phase").value
    }
    Row(modifier.semantics { contentDescription = "Working" }, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0..2) {
            val local = ((phase - i * 0.18f) % 1f + 1f) % 1f
            val a = 0.25f + 0.75f * kotlin.math.max(0f, 1f - kotlin.math.abs(local - 0.25f) * 4f)
            Box(Modifier.size(6.dp).background(color.copy(alpha = a), RhyShapes.pill))
        }
    }
}

/** A slider with a brass bead on an engraved rule; the accent fills the travelled part. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RhySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    androidx.compose.material3.Slider(
        value = value, onValueChange = onValueChange, modifier = modifier, enabled = enabled,
        valueRange = valueRange, steps = steps, onValueChangeFinished = onValueChangeFinished,
        interactionSource = interaction,
        thumb = {
            Box(
                Modifier.size(22.dp).drawBehind {
                    drawCircle(Color.Black.copy(alpha = if (p.dark) 0.4f else 0.16f), radius = size.minDimension / 2, center = Offset(size.width / 2, size.height / 2 + 1.dp.toPx()))
                    drawCircle(Brush.radialGradient(listOf(lerp(p.gilt, Color.White, 0.35f), p.gilt, lerp(p.gilt, Color.Black, 0.25f)), center = Offset(size.width * 0.38f, size.height * 0.35f), radius = size.minDimension * 0.7f), radius = size.minDimension / 2)
                },
            )
        },
        track = { state ->
            Canvas(Modifier.fillMaxWidthCompat().size(height = 6.dp, width = 0.dp)) {
                val y = size.height / 2
                val f = ((state.value - state.valueRange.start) / (state.valueRange.endInclusive - state.valueRange.start)).coerceIn(0f, 1f)
                drawLine(p.inkFaint.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(p.accent, Offset(0f, y), Offset(size.width * f, y), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
            }
        },
    )
}

/** True inside RhyAlertDialog's confirm slot: a RhyTextButton there draws as the primary pill. */
internal val LocalConfirmSlot = androidx.compose.runtime.staticCompositionLocalOf { false }

/** True inside RhyAlertDialog's dismiss slot: a RhyTextButton there is ink, not accent, so the confirm pill is the only accent. */
internal val LocalDismissSlot = androidx.compose.runtime.staticCompositionLocalOf { false }
