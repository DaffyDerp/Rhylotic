@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyRule
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhySheet
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.model.BuiltInTemplates
import com.daffyderp.rhylotic.core.model.NoteTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The template picker as plain content, so it can be screenshotted outside a sheet. */
@Composable
fun TemplatePickerContent(
    yours: List<NoteTemplate>,
    starters: List<NoteTemplate>,
    onUse: (NoteTemplate) -> Unit,
    onEdit: (NoteTemplate) -> Unit,
    onCopyStarter: (NoteTemplate) -> Unit,
    onNewTemplate: () -> Unit,
    initialQuery: String = "",
) {
    val s = Rhy.spacing
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val mine = remember(yours, query) { yours.filter { it.matches(query) } }
    val groups = remember(starters, query) { starters.filter { it.matches(query) }.groupBy { it.category } }
    Column(Modifier.padding(horizontal = s.gutter)) {
        // The heading and its button share a line, wrapping at large text sizes.
        androidx.compose.foundation.layout.FlowRow(verticalArrangement = Arrangement.Center, horizontalArrangement = Arrangement.spacedBy(s.sm)) {
            Text("Start from a template", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f, fill = true).align(Alignment.CenterVertically).semantics { heading() })
            RhySecondaryButton(onClick = onNewTemplate, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(RhyIcons.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(s.xs)); Text("Template")
            }
        }
        RhyTextField(
            query, { query = it }, singleLine = true,
            placeholder = { Text("Find a template") },
            leadingIcon = { Icon(RhyIcons.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth().padding(vertical = s.sm),
)
        LazyColumn(Modifier.heightIn(max = 560.dp)) {
            if (mine.isNotEmpty()) {
                item(key = "h-yours") { SectionLabel("Your templates") }
                items(mine, key = { "y" + it.id }) { t ->
                    TemplateRow(t, onUse) { IconButton(onClick = { onEdit(t) }) { Icon(RhyIcons.Quill, contentDescription = "Edit template ${t.name}") } }
                }
            } else if (query.isBlank()) {
                item(key = "yours-empty") {
                    Text(
                        "Templates you make live in the Templates folder. Copy a starter below to change it, or save any note as a template from its menu.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = s.sm),
                    )
                }
            }
            for ((category, list) in groups) {
                item(key = "h-$category") { SectionLabel(category) }
                items(list, key = { "s" + it.id }) { t ->
                    TemplateRow(t, onUse) { IconButton(onClick = { onCopyStarter(t) }) { Icon(RhyIcons.Copy, contentDescription = "Copy ${t.name} to your templates") } }
                }
            }
            if (mine.isEmpty() && groups.isEmpty()) {
                item(key = "none") {
                    Text("No template matches “${query.trim()}”.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = s.lg))
                }
            }
            item(key = "end") { Spacer(Modifier.size(s.xl)) }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(), style = Rhy.type.overline, color = Rhy.palette.inkSoft,
        modifier = Modifier.padding(top = Rhy.spacing.lg, bottom = Rhy.spacing.sm).semantics { heading() },
    )
}

/**
 * A template as an index card: a raised paper card with the red head rule and faint
 * ruling of a library card, the name in Literata and what it is for in italic.
 */
@Composable
private fun TemplateRow(t: NoteTemplate, onUse: (NoteTemplate) -> Unit, trailing: @Composable () -> Unit) {
    val p = Rhy.palette
    val shape = com.daffyderp.rhylotic.core.designsystem.RhyShapes.card
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
            .raisedSurface(p, shape, color = p.page)
            .clip(shape)
            .drawBehind {
                val head = 38.dp.toPx()
                val gap = 22.dp.toPx()
                var y = head + gap
                while (y < size.height - 4.dp.toPx()) {
                    drawLine(p.inkFaint.copy(alpha = 0.18f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1f)
                    y += gap
                }
                drawLine(p.accent.copy(alpha = 0.55f), androidx.compose.ui.geometry.Offset(0f, head), androidx.compose.ui.geometry.Offset(size.width, head), 1.5f)
            }
            .heightIn(min = 64.dp)
            .clickable(onClickLabel = "Make a note from ${t.name}") { onUse(t) },
    ) {
        Column(Modifier.weight(1f).padding(start = 16.dp, top = 8.dp, bottom = 10.dp)) {
            Text(t.name, style = MaterialTheme.typography.titleMedium, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (t.description.isNotBlank()) {
                Text(
                    t.description, style = Rhy.type.caption.copy(lineHeight = 22.sp), color = p.inkSoft,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 9.dp),
                )
            }
        }
        trailing()
    }
}

/** Asks a template's `{{ask:…}}` questions before the note is made. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateQuestionsDialog(template: NoteTemplate, onCreate: (Map<String, String>) -> Unit, onDismiss: () -> Unit) {
    val answers = remember(template) { mutableStateMapOf<String, String>() }
    val questions = remember(template) { template.questions }
    androidx.compose.material3.BasicAlertDialog(onDismissRequest = onDismiss) {
        TemplateQuestionsCard(template.name, questions, answers, onCreate = { onCreate(answers.toMap()) }, onDismiss = onDismiss)
    }
}

/** The dialog's face, separate from its window so screenshots can render it directly. */
@Composable
fun TemplateQuestionsCard(name: String, questions: List<String>, answers: MutableMap<String, String>, onCreate: () -> Unit, onDismiss: () -> Unit) {
    val s = Rhy.spacing
    androidx.compose.material3.Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp) {
        Column(Modifier.padding(s.xl), verticalArrangement = Arrangement.spacedBy(s.md)) {
            Text(name, style = MaterialTheme.typography.headlineSmall)
            Text("Fill these in, or leave any blank.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            questions.forEachIndexed { i, q ->
                RhyTextField(
                    value = answers[q].orEmpty(), onValueChange = { answers[q] = it },
                    label = { Text(q) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (i == questions.lastIndex) ImeAction.Done else ImeAction.Next),
                    keyboardActions = KeyboardActions(onDone = { onCreate() }),
                    modifier = Modifier.fillMaxWidth(),
)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                RhyTextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp), contentColor = Rhy.palette.ink) { Text("Cancel") }
                RhyTextButton(onClick = onCreate, modifier = Modifier.heightIn(min = 48.dp)) { Text("Create note") }
            }
        }
    }
}

/** Opens the picker, asks any questions, makes the note and hands back its id and cursor. */
class TemplateFlow internal constructor(private val open: () -> Unit) {
    fun show() = open()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberTemplateFlow(folderId: () -> String?, onOpenNote: (id: String, cursor: Int?) -> Unit, onEditTemplate: (String) -> Unit): TemplateFlow {
    val data = dataContainer()
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    var sheet by rememberSaveable { mutableStateOf(false) }
    var asking by remember { mutableStateOf<NoteTemplate?>(null) }
    fun create(t: NoteTemplate, answers: Map<String, String>) {
        scope.launch {
            val (id, cursor) = data.templates.createFrom(t, answers, folderId())
            onOpenNote(id, cursor)
        }
    }
    if (sheet) {
        val yours by data.templates.yours.collectAsState(initial = emptyList())
        RhySheet(onDismissRequest = { sheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            TemplatePickerContent(
                yours = yours, starters = BuiltInTemplates.all,
                onUse = { t -> sheet = false; if (t.questions.isEmpty()) create(t, emptyMap()) else asking = t },
                onEdit = { t -> sheet = false; onEditTemplate(t.id) },
                onCopyStarter = { t -> sheet = false; scope.launch { onEditTemplate(data.templates.copyStarter(t)) } },
                onNewTemplate = { sheet = false; scope.launch { onEditTemplate(data.templates.newTemplate()) } },
            )
        }
    }
    asking?.let { t ->
        TemplateQuestionsDialog(t, onCreate = { a -> asking = null; create(t, a) }, onDismiss = { asking = null })
    }
    return remember { TemplateFlow { sheet = true } }
}
