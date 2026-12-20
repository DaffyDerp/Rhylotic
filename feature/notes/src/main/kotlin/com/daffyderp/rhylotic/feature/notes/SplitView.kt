package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy

/**
 * Two notes at once: side by side where there is room (a tablet, a phone on its side: 600 dp and
 * wider), one above the other on a phone held upright. Each half is the whole note page, with its
 * own Write and Read, menu and Back; Back in one half closes it and leaves the other note open on
 * its own ([onClose] with the note that stays). A link followed in a half opens in that half.
 */
@Composable
fun SplitNotesScreen(
    first: String,
    second: String,
    onClose: (stays: String) -> Unit,
    onShowInWeb: (String) -> Unit = {},
    onOpenAttachments: (String) -> Unit = {},
    onQuickSwitch: () -> Unit = {},
) {
    var a by rememberSaveable { mutableStateOf(first) }
    var b by rememberSaveable { mutableStateOf(second) }
    val p = Rhy.palette
    BoxWithConstraints(Modifier.fillMaxSize().testTag("split-view")) {
        val sideBySide = maxWidth >= 600.dp
        val pane: @Composable (id: String, other: String, open: (String) -> Unit, m: Modifier) -> Unit = { id, other, open, m ->
            Box(m.testTag("split-pane")) {
                key(id) {
                    EditorScreen(
                        noteId = id, isNew = false,
                        onBack = { onClose(other) },
                        // The other half's note stays put; this half follows the link (or, to the other's note, closes).
                        onOpenNote = { next -> if (next == other) onClose(other) else open(next) },
                        onCreateNote = { next -> open(next) },
                        onShowInWeb = { onShowInWeb(id) },
                        onOpenAttachments = { onOpenAttachments(id) },
                        onQuickSwitch = onQuickSwitch,
                    )
                }
            }
        }
        if (sideBySide) Row(Modifier.fillMaxSize()) {
            pane(a, b, { a = it }, Modifier.weight(1f).fillMaxHeight())
            Box(Modifier.width(1.dp).fillMaxHeight().background(p.inkFaint.copy(alpha = 0.35f))) // faint-ok: the gutter's rule
            pane(b, a, { b = it }, Modifier.weight(1f).fillMaxHeight())
        } else Column(Modifier.fillMaxSize()) {
            // Stacked, the upper note doesn't reach the navigation bar or the keyboard, and the lower one doesn't reach the status bar.
            pane(a, b, { a = it }, Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.navigationBars.union(WindowInsets.ime)))
            Box(Modifier.height(1.dp).fillMaxWidth().background(p.inkFaint.copy(alpha = 0.35f))) // faint-ok: the gutter's rule
            pane(b, a, { b = it }, Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.statusBars))
        }
    }
}
