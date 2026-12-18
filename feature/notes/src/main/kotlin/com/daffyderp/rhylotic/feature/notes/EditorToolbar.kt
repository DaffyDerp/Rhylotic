package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.FormatBold
import androidx.compose.material.icons.outlined.FormatItalic
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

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
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier.fillMaxWidth()) {
        Column {
            if (linkQuery != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    if (suggestions.isEmpty()) {
                        Text(
                            if (linkQuery.isBlank()) "Type a note's name" else "No note called “$linkQuery” yet; it will be created when you tap the link",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.heightIn(min = 48.dp).padding(vertical = 14.dp),
                        )
                    }
                    suggestions.forEach { title ->
                        SuggestionChip(
                            onClick = { onPickSuggestion(title) },
                            label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp)) {
                ToolbarAction.entries.forEach { a ->
                    IconButton(onClick = { onAction(a) }) { Icon(a.icon, contentDescription = a.label) }
                }
            }
        }
    }
}

enum class ToolbarAction(val label: String, val icon: ImageVector) {
    BOLD("Bold", Icons.Outlined.FormatBold),
    ITALIC("Italic", Icons.Outlined.FormatItalic),
    HEADING("Heading", Icons.Outlined.Title),
    BULLETS("Bulleted list", Icons.AutoMirrored.Outlined.FormatListBulleted),
    TASK("Checkbox", Icons.Outlined.CheckBox),
    LINK("Link to a note", Icons.Outlined.Link),
    TAG("Tag", Icons.Outlined.Tag),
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
