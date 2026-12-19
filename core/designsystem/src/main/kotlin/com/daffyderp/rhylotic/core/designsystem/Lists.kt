package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons

/**
 * A group of related rows on one sheet of paper, with an overline label above it (DESIGN.md §6).
 * Rows are parted by space, never by hairlines.
 */
@Composable
fun RhyGroup(
    modifier: Modifier = Modifier,
    label: String? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = Rhy.palette
    Column(modifier.fillMaxWidth()) {
        if (label != null) RhySectionLabel(label, Modifier.padding(start = 6.dp, bottom = 8.dp))
        Column(
            Modifier.fillMaxWidth().raisedSurface(p, RhyShapes.card, color = if (p.dark) p.raised else p.raised).clip(RhyShapes.card).padding(vertical = 6.dp),
            content = content,
        )
        if (footer != null) Text(footer, style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp))
    }
}

/**
 * One row: an optional leading icon, a title with a line of help, and a trailing control or value.
 * The whole row is the touch target when [onClick] is set.
 */
@Composable
fun RhyRow(
    title: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    role: Role? = null,
    titleColor: Color = Rhy.palette.ink,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val wash by animateColorAsState(if (pressed) p.ink.copy(alpha = 0.05f) else Color.Transparent, RhyMotion.snappy(), label = "rowPress")
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(wash)
            .then(if (onClick != null) Modifier.clickable(interaction, indication = null, role = role, onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = p.accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium), color = titleColor)
            if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall, color = p.inkSoft)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            CompositionLocalProvider(LocalContentColor provides p.inkSoft) { trailing() }
        }
    }
}

/** A row that opens somewhere else: a quill-thin chevron at its end. */
@Composable
fun RhyNavRow(title: String, onClick: () -> Unit, modifier: Modifier = Modifier, supporting: String? = null, icon: ImageVector? = null, value: String? = null) {
    RhyRow(title, modifier, supporting, icon, onClick, Role.Button) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (value != null) Text(value, style = Rhy.type.meta, color = Rhy.palette.inkSoft, modifier = Modifier.padding(end = 6.dp))
            Icon(RhyIcons.ChevronRight, contentDescription = null, tint = Rhy.palette.inkFaint, modifier = Modifier.size(18.dp))
        }
    }
}

/** A row with a switch at its end; the whole row toggles it. */
@Composable
fun RhySwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, supporting: String? = null, icon: ImageVector? = null) {
    RhyRow(title, modifier, supporting, icon, onClick = { onCheckedChange(!checked) }, role = Role.Switch) {
        RhySwitch(checked = checked, onCheckedChange = null)
    }
}

/** A compact action for the top bar: accent words, or a small filled pill for the screen's one main action. */
@Composable
fun RhyBarAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, filled: Boolean = false) {
    val p = Rhy.palette
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.minimumInteractiveComponentSize().padding(end = 4.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .defaultMinSize(minHeight = 36.dp)
                .alpha(if (enabled) 1f else 0.4f)
                .pressScale(interaction, 0.95f)
                .clip(RhyShapes.pill)
                .background(if (filled) p.accent else Color.Transparent)
                .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = if (filled) p.onAccent else p.accent, maxLines = 1)
        }
    }
}

/** Tones for [RhyNotice]: the accent (something to do), gilt (a gentle reminder), forest (all well). */
/** A notice's edge and wash. Danger is for something late or at risk; its action stays ink (one accent per screen). */
enum class NoticeTone { Accent, Gilt, Forest, Danger }

/**
 * A notice slip: a paper note with an inked edge, an icon, a line or two, and its one action.
 * Used for every banner (backups due, a pasted link, overdue tasks), never a stock tinted strip.
 */
@Composable
fun RhyNotice(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tone: NoticeTone = NoticeTone.Accent,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null,
    dismissLabel: String = "Dismiss",
) {
    val p = Rhy.palette
    val (edge, wash) = when (tone) {
        NoticeTone.Accent -> p.accent to p.accentWash
        NoticeTone.Gilt -> p.gilt to p.giltWash
        NoticeTone.Forest -> p.forest to p.forestWash
        NoticeTone.Danger -> p.danger to p.dangerWash
    }
    val actionColor = when (tone) { NoticeTone.Accent -> p.accent; NoticeTone.Danger -> p.ink; else -> edge }
    Row(
        modifier
            .fillMaxWidth()
            .raisedSurface(p, RhyShapes.control, color = if (p.dark) p.raised else p.raised)
            .clip(RhyShapes.control)
            .drawBehind {
                drawRect(wash.copy(alpha = if (p.dark) 0.35f else 0.45f))
                drawRect(edge, size = Size(3.dp.toPx(), size.height))
            }
            .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = edge, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
        }
        // At very large text the words get the width and the action sits under them.
        if (largeText()) Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = p.ink)
            if (actionLabel != null && onAction != null) RhyTextButton(onClick = onAction, contentColor = actionColor) { Text(actionLabel) }
        } else {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = p.ink, modifier = Modifier.weight(1f).padding(vertical = 10.dp))
            if (actionLabel != null && onAction != null) RhyTextButton(onClick = onAction, contentColor = actionColor) { Text(actionLabel) }
        }
        if (onDismiss != null) androidx.compose.material3.IconButton(onClick = onDismiss) {
            Icon(RhyIcons.Close, contentDescription = dismissLabel, tint = p.inkSoft, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * A Settings section: its name as an overline, then its contents on one sheet of paper. Every
 * section of Settings uses it, whichever module it comes from.
 */
@Composable
fun SettingsCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = Rhy.palette
    Column(modifier.fillMaxWidth()) {
        RhySectionLabel(title, Modifier.padding(start = 6.dp, bottom = 8.dp))
        Column(
            Modifier.fillMaxWidth().raisedSurface(p, RhyShapes.card).clip(RhyShapes.card).padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/**
 * An action inside a [SettingsCard]: a hairline above, an inked icon, the label, a chevron.
 * Every card's secondary actions use this one shape, so no card mixes pills, outlines and
 * bare text links. [danger] inks it in the warning colour (deleting, wiping).
 */
@Composable
fun RhyCardAction(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    supporting: String? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val p = Rhy.palette
    val ink = if (danger) p.danger else p.ink
    Column(modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f)) {
        RhyRule()
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = if (danger) p.danger else p.accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium), color = ink)
                if (supporting != null) Text(supporting, style = MaterialTheme.typography.bodySmall, color = p.inkSoft)
            }
            Icon(RhyIcons.ChevronRight, contentDescription = null, tint = p.inkFaint, modifier = Modifier.size(18.dp))
        }
    }
}
