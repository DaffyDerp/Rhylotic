package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

/** Centered message used for every empty, error and first-run state, so they share one calm voice. */
@Composable
fun MessageState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val s = Rhy.spacing
    Box(modifier.fillMaxSize().padding(s.xxl), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(s.md),
            modifier = Modifier.widthIn(max = 360.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction) { Text(actionLabel) }
            }
        }
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // Previews and screenshot tests get a still frame: an endless animation never lets them settle.
        if (LocalInspectionMode.current) {
            CircularProgressIndicator(progress = { 0.7f }, strokeWidth = 2.dp, modifier = Modifier.size(28.dp).semantics { contentDescription = "Loading" })
        } else {
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp).semantics { contentDescription = "Loading" })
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
