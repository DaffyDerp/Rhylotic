package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyActionChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.daffyderp.rhylotic.core.designsystem.Rhy

/** A placeholder button: its label, what it inserts, and where the caret lands. */
internal data class Placeholder(val label: String, val text: String, val caretFromEnd: Int = 0, val spoken: String)

internal val templatePlaceholders = listOf(
    Placeholder("Date", "{{date}}", spoken = "Insert today's date"),
    Placeholder("YYYY-MM-DD", "{{date:YYYY-MM-DD}}", spoken = "Insert the date as year, month, day"),
    Placeholder("Time", "{{time}}", spoken = "Insert the time"),
    Placeholder("Title", "{{title}}", spoken = "Insert the new note's title"),
    Placeholder("Cursor", "{{cursor}}", spoken = "Mark where the cursor starts"),
    Placeholder("Question…", "{{ask:}}", caretFromEnd = 2, spoken = "Insert a question to ask when the note is made"),
)

/** Shown above the formatting bar while a template is being edited. */
@Composable
internal fun TemplateBar(onInsert: (Placeholder) -> Unit, modifier: Modifier = Modifier) {
    Surface(color = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.giltWash.copy(alpha = 0.55f), modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control)) {
        Column(Modifier.padding(vertical = Rhy.spacing.xs)) {
            Text(
                "Template placeholders, filled in for each new note",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Rhy.spacing.gutter),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Rhy.spacing.gutter),
            ) {
                for (p in templatePlaceholders) {
                    RhyActionChip(
                        onClick = { onInsert(p) },
                        label = { Text(p.label) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = p.spoken },
)
                }
            }
        }
    }
}
