package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyActionChip
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag

/**
 * Formatting above the keyboard while editing. When a `[[` link is being
 * typed, matching note titles appear above the buttons.
 */
@Composable
internal fun EditorToolbar(
    linkQuery: String?,
    suggestions: List<String>,
    onPickSuggestion: (String) -> Unit,
    onAction: (ToolbarAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The tools on the dock's paper, the full width, under the text rather than floating over it.
    val p = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    Box(modifier.fillMaxWidth().testTag("editor-toolbar")) {
        Column(Modifier.fillMaxWidth()) {
            if (linkQuery != null) {
                // Whole titles, never cut short: the row scrolls, its end fading while more lie past it.
                val scroll = rememberScrollState()
                MoreEdge(scroll, p.page, Modifier.readingColumn(), tag = "link-suggestions-more") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 4.dp).testTag("link-suggestions"),
                ) {
                    if (suggestions.isEmpty()) {
                        Text(
                            if (linkQuery.isBlank()) "Type a note's name" else "No note called “$linkQuery” yet; it will be created when you tap the link",
                            style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.caption,
                            color = p.inkSoft,
                            modifier = Modifier.heightIn(min = 48.dp).padding(vertical = 14.dp),
                        )
                    }
                    suggestions.forEach { title ->
                        RhyActionChip(
                            onClick = { onPickSuggestion(title) },
                            label = { Text(title, maxLines = 1, softWrap = false) },
                            modifier = Modifier.heightIn(min = 48.dp),
)
                    }
                }
                }
                RhyRule()
            }
            // As wide as the text column at most, and centred under it: on a tablet the tools stay
            // together under the words; the strip they sit on runs the full width.
            Row(
                Modifier.readingColumn().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp).testTag("format-tools"),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ToolbarAction.entries.forEach { a ->
                    IconButton(onClick = { onAction(a) }) { Icon(a.icon, contentDescription = a.label, tint = p.ink) }
                }
            }
        }
    }
}

enum class ToolbarAction(val label: String, val icon: ImageVector) {
    BOLD("Bold", RhyIcons.Bold),
    ITALIC("Italic", RhyIcons.Italic),
    HEADING("Heading", RhyIcons.Title),
    BULLETS("Bulleted list", RhyIcons.List),
    TASK("Checkbox", RhyIcons.Checkbox),
    LINK("Link to a note", RhyIcons.Link),
    TAG("Tag", RhyIcons.Tag),
    ;

    fun apply(e: Edit): Edit = when (this) {
        BOLD -> MarkdownEditing.wrap(e, "**")
        ITALIC -> MarkdownEditing.wrap(e, "_")
        HEADING -> MarkdownEditing.cycleHeading(e)
        BULLETS -> MarkdownEditing.toggleList(e, "- ")
        TASK -> MarkdownEditing.toggleList(e, "- [ ] ")
        LINK -> MarkdownEditing.link(e)
        TAG -> Edit(e.text.substring(0, e.start) + "#" + e.text.substring(e.end), e.start + 1)
    }
}
