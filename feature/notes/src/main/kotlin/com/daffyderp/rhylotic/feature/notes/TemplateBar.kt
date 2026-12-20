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
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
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

/**
 * Shown above the formatting bar while a template is being edited. An opaque slip (gilt wash over
 * the page), so it reads as its own surface and never as a veil over the note: the note's text ends
 * at its top edge. At large text (from [TemplateBarCompactFontScale]) the explanation, which took
 * three lines at 2.0x, folds into a short "Placeholders" label at the start of the chips' row, and
 * the whole sentence becomes what TalkBack reads for it, so the bar stays one row tall.
 */
@Composable
internal fun TemplateBar(onInsert: (Placeholder) -> Unit, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val compact = androidx.compose.ui.platform.LocalDensity.current.fontScale >= TemplateBarCompactFontScale - 0.001f
    val explain = "Template placeholders, filled in for each new note"
    val slip = p.giltWash.copy(alpha = 0.55f).compositeOver(p.canvas)
    Surface(
        color = slip,
        modifier = modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control).testTag("template-bar"),
    ) {
        Column(Modifier.padding(vertical = Rhy.spacing.xs)) {
            if (!compact) Text(
                explain,
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Rhy.spacing.gutter),
            )
            // Whole chips: the row scrolls, its end fading into the slip while more lie past it.
            val scroll = rememberScrollState()
            MoreEdge(scroll, slip, Modifier.fillMaxWidth(), tag = "template-bar-more") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(scroll).padding(horizontal = Rhy.spacing.gutter).testTag("template-chips"),
            ) {
                if (compact) Text(
                    "Placeholders", style = Rhy.type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = explain },
                )
                for (ph in templatePlaceholders) {
                    RhyActionChip(
                        onClick = { onInsert(ph) },
                        label = { Text(ph.label, maxLines = 1, softWrap = false) },
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = ph.spoken },
                    )
                }
            }
            }
        }
    }
}

/** From this font scale the template bar's explanation folds into the chips' row (see [TemplateBar]). */
internal const val TemplateBarCompactFontScale = 1.3f
