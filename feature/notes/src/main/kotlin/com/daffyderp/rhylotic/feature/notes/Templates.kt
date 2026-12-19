@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.notes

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
            OutlinedButton(onClick = onNewTemplate, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(s.xs)); Text("Template")
            }
        }
        OutlinedTextField(
            query, { query = it }, singleLine = true,
            placeholder = { Text("Find a template") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth().padding(vertical = s.sm),
        )
        LazyColumn(Modifier.heightIn(max = 560.dp)) {
            if (mine.isNotEmpty()) {
                item(key = "h-yours") { SectionLabel("Your templates") }
                items(mine, key = { "y" + it.id }) { t ->
                    TemplateRow(t, onUse) { IconButton(onClick = { onEdit(t) }) { Icon(Icons.Outlined.Edit, contentDescription = "Edit template ${t.name}") } }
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
                    TemplateRow(t, onUse) { IconButton(onClick = { onCopyStarter(t) }) { Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy ${t.name} to your templates") } }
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
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.padding(top = Rhy.spacing.lg, bottom = Rhy.spacing.xs).semantics { heading() },
    )
}

@Composable
private fun TemplateRow(t: NoteTemplate, onUse: (NoteTemplate) -> Unit, trailing: @Composable () -> Unit) {
    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = "Make a note from ${t.name}") { onUse(t) },
        ) {
            Column(Modifier.weight(1f).padding(vertical = Rhy.spacing.sm)) {
                Text(t.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t.description.isNotBlank()) {
                    Text(t.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            trailing()
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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
                OutlinedTextField(
                    value = answers[q].orEmpty(), onValueChange = { answers[q] = it },
                    label = { Text(q) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (i == questions.lastIndex) ImeAction.Done else ImeAction.Next),
                    keyboardActions = KeyboardActions(onDone = { onCreate() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
                TextButton(onClick = onCreate, modifier = Modifier.heightIn(min = 48.dp)) { Text("Create note") }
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
        ModalBottomSheet(onDismissRequest = { sheet = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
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
