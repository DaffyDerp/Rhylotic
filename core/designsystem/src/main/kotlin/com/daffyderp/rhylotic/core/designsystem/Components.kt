package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Every empty, error and first-run state: a small engraved illustration, a Literata line and one
 * sentence in italics (DESIGN.md §6). The illustration follows the icon's subject, or [art].
 */
@Composable
fun MessageState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    art: Engraving? = null,
    /** A tip that teaches the next step (DESIGN.md §6, Empty states that teach): shown under the body. */
    tip: String? = null,
) {
    val s = Rhy.spacing
    val p = Rhy.palette
    // In a short space at large text (a small phone at 2.0 under a top bar, chips and a bottom
    // bar) the engraving shrinks and the margins tighten, so the state's own button stays on screen.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val tight = largeText() && maxHeight < 460.dp
        Box(Modifier.fillMaxSize().padding(horizontal = s.xxl, vertical = if (tight) s.sm else s.xl), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(s.md),
            modifier = Modifier.widthIn(max = 340.dp).verticalScroll(rememberScrollState()),
        ) {
            EngravingArt(art ?: engravingFor(icon), Modifier.size(if (tight) 72.dp else if (largeText()) 120.dp else 168.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = p.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                body,
                style = Rhy.type.caption.copy(fontSize = 15.sp, lineHeight = 22.sp),
                color = p.inkSoft,
                textAlign = TextAlign.Center,
            )
            if (tip != null) RhyTip(tip)
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(s.xs))
                RhySecondaryButton(onClick = onAction) { Text(actionLabel) }
            }
        }
        }
    }
}

/**
 * A tip in an empty state: a lightbulb and one sentence on a faint gilt slip with a gilt rule down
 * its edge, so it reads as an aside, not a second heading. Text in ink at 4.5:1 on the slip.
 */
@Composable
fun RhyTip(text: String, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    Row(
        modifier
            .background(p.giltWash.copy(alpha = if (p.dark) 0.45f else 0.6f), RhyShapes.small)
            .drawBehind { drawRect(p.gilt, size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height)) }
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)
            .testTag("empty-tip"),
        verticalAlignment = Alignment.Top,
    ) {
        androidx.compose.material3.Icon(com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Lightbulb, contentDescription = null, tint = p.gilt, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, style = Rhy.type.caption.copy(fontSize = 14.sp, lineHeight = 20.sp), color = p.ink)
    }
}

/** Which engraving suits a state, from the icon it was given. */
fun engravingFor(icon: ImageVector): Engraving = when (icon.name.removePrefix("Rhy.")) {
    "Search", "SearchOff", "FilterOff" -> Engraving.Magnifier
    "Delete", "DeleteForever", "Restore" -> Engraving.Basket
    "Web" -> Engraving.Constellation
    "Sprout" -> Engraving.Seedling
    "Tasks", "Checkbox", "CheckCircle", "Calendar", "History" -> Engraving.Ledger
    "Lock", "Unlock", "Fingerprint" -> Engraving.Padlock
    "Error", "Warning", "CloudOff" -> Engraving.Lantern
    "Quill", "Note", "Mic", "Archive", "BackupRestore" -> Engraving.Inkwell
    else -> Engraving.OpenBook
}

/** Waiting: an hourglass engraving and three ink dots that breathe in turn. */
@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val p = Rhy.palette
    Box(modifier.fillMaxSize().semantics { contentDescription = "Loading" }, contentAlignment = Alignment.Center) {
        // Previews and screenshot tests get a still frame: an endless animation never lets them settle.
        val still = LocalInspectionMode.current || reducedMotion()
        val phase = if (still) 0.33f else {
            val t = rememberInfiniteTransition(label = "loading")
            t.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "dots").value
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0..2) {
                val local = ((phase - i * 0.18f) % 1f + 1f) % 1f
                val a = 0.25f + 0.75f * kotlin.math.max(0f, 1f - kotlin.math.abs(local - 0.25f) * 4f)
                Box(Modifier.size(7.dp).background(p.ink.copy(alpha = a), RhyShapes.pill))
            }
        }
    }
}

/** Selected chips everywhere use the primary (moss/sage) container, never the rust accent, which reads as a warning. */
@Composable
fun rhyFilterChipColors() = androidx.compose.material3.FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

/**
 * Top app bar height that grows with the system text size, so large titles (and a subtitle under
 * them) aren't clipped. 64dp at normal sizes, about 102dp at the largest (font scale 2.0).
 */
@androidx.compose.runtime.Composable
fun rhyBarHeight(): androidx.compose.ui.unit.Dp {
    val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale
    return if (fs <= 1.15f) 64.dp else (64f * (0.4f + 0.6f * fs)).dp
}

/** True at very large text sizes, where rows of text and buttons should stack instead of squeezing. */
@androidx.compose.runtime.Composable
fun largeText(): Boolean = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
