package com.daffyderp.rhylotic.feature.notes

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyMotion
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.paperGrain
import com.daffyderp.rhylotic.core.designsystem.pressScale
import com.daffyderp.rhylotic.core.designsystem.rememberHaptics

/** The places the notes bar leads to. Notes is where the bar lives, so it is always the current one. */
enum class NotesPlace(val label: String) { Notes("Notes"), Tasks("Tasks"), Web("Web"), Settings("Settings") }

/**
 * The bottom of the notes screen: a strip of paper with a hairline rule on top and four labelled
 * places. The current one is inked in the accent on a faint wash; the rest stay soft. Each is a
 * full-height target (56dp and up), and labels shrink a little rather than clip at large text.
 */
@Composable
fun NotesBottomBar(
    current: NotesPlace,
    onSelect: (NotesPlace) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = Rhy.palette
    val rule = p.inkFaint.copy(alpha = if (p.dark) 0.28f else 0.22f)
    Column(
        modifier
            .fillMaxWidth()
            .background(p.page)
            .paperGrain(p, vignette = false)
            .drawBehind { drawLine(rule, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("notes-bottom-bar"),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (place in NotesPlace.entries) {
                BarItem(
                    label = place.label,
                    icon = place.icon(),
                    selected = place == current,
                    onClick = { onSelect(place) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun NotesPlace.icon(): ImageVector = when (this) {
    NotesPlace.Notes -> RhyIcons.Note
    NotesPlace.Tasks -> RhyIcons.Tasks
    NotesPlace.Web -> NotesBarIcons.Constellation
    NotesPlace.Settings -> RhyIcons.Settings
}

@Composable
private fun BarItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val haptics = rememberHaptics()
    val interaction = remember { MutableInteractionSource() }
    val ink by animateColorAsState(if (selected) p.accent else p.inkSoft, RhyMotion.snappy(), label = "barInk")
    val wash by animateColorAsState(if (selected) p.accentWash.copy(alpha = if (p.dark) 0.7f else 0.6f) else Color.Transparent, RhyMotion.snappy(), label = "barWash")
    Column(
        modifier
            .heightIn(min = 56.dp)
            .pressScale(interaction, 0.96f)
            .clip(RhyShapes.control)
            .background(wash)
            .selectable(selected, interaction, indication = null, role = Role.Tab) { if (!selected) haptics.tick(); onClick() }
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
        FitLabel(label, Rhy.type.meta, ink)
    }
}

/**
 * One line of label that never clips or breaks inside a word: at very large text it steps its
 * size down until it fits the space it has (and never grows past the style's own size).
 */
@Composable
internal fun FitLabel(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val max = constraints.maxWidth
        val fitted = remember(text, style, max, density) {
            var s = style
            var steps = 0
            while (steps < 14 && max > 0 && measurer.measure(text, s, maxLines = 1, softWrap = false).size.width > max) {
                s = s.copy(fontSize = s.fontSize * 0.92f, lineHeight = s.lineHeight * 0.92f)
                steps++
            }
            s
        }
        Text(text, style = fitted, color = color, maxLines = 1, softWrap = false, textAlign = TextAlign.Center)
    }
}
