package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons

/**
 * First-time hints (DESIGN.md §6, Hints): a gilt slip that teaches one feature the first time its
 * screen shows, until it is dismissed; then never again (Help → Show tips again brings them back).
 * The app provides the hints already seen and how to remember one; previews and tests that don't
 * get [enabled] false and so show none.
 */
@Immutable
class Hints(val seen: Set<String>, val enabled: Boolean, val markSeen: (String) -> Unit) {
    fun shows(id: String) = enabled && id !in seen

    companion object {
        val None = Hints(emptySet(), enabled = false) {}
    }
}

val LocalHints = staticCompositionLocalOf { Hints.None }

/** The hints' ids, one per feature taught. */
object HintIds {
    const val NOTE_SWIPES = "notes-swipe"
    const val SEARCH_OPERATORS = "search-operators"
    const val TASKS_IN_NOTES = "tasks-in-notes"
    const val MANUSCRIPT_DRAG = "manuscript-drag"
    const val COLLECTION_VIEWS = "collection-views"
    const val HELP_SEARCH = "help-search"
    val all = listOf(NOTE_SWIPES, SEARCH_OPERATORS, TASKS_IN_NOTES, MANUSCRIPT_DRAG, COLLECTION_VIEWS, HELP_SEARCH)
}

/**
 * Shows the hint [id] with [text] unless it has been dismissed. Dismissing hides it at once (it
 * folds away) and remembers it. Draw it inline, in the flow of the screen, never over content.
 */
@Composable
fun FirstTimeHint(id: String, text: String, modifier: Modifier = Modifier) {
    val hints = LocalHints.current
    if (!hints.enabled) return
    // Shown when this screen first draws it unseen; folding away on dismissal even before the store answers.
    var shown by remember(id) { mutableStateOf(id !in hints.seen) }
    AnimatedVisibility(shown && id !in hints.seen, exit = shrinkVertically(RhyMotion.snappy()) + fadeOut(RhyMotion.snappy())) {
        RhyNotice(
            text = text,
            icon = RhyIcons.Lightbulb,
            tone = NoticeTone.Gilt,
            onDismiss = { shown = false; hints.markSeen(id) },
            dismissLabel = "Dismiss tip",
            modifier = modifier.testTag("hint-$id"),
        )
    }
}
