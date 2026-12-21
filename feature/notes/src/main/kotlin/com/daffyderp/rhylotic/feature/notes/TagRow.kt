package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyActionChip
import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/**
 * A note's tags, as chips emitted into the editor header's row (after the note's settings): hand-made tags
 * can be removed; tags written as #words in the text are shown too, marked as coming from the
 * text (edit the text to change them); then Tag, to add one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagChips(
    explicit: List<String>,
    inline: List<String>,
    known: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val inlineOnly = inline.filter { t -> explicit.none { it.equals(t, ignoreCase = true) } }
    explicit.forEach { tag ->
        RhyChip(
            selected = false,
            onClick = { onRemove(tag) },
            label = { Text("#$tag", maxLines = 1, softWrap = false) },
            trailingIcon = { Icon(RhyIcons.Close, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Tag $tag. Double-tap to remove." },
        )
    }
    inlineOnly.forEach { tag ->
        RhyActionChip(
            onClick = {},
            enabled = false,
            label = { Text("#$tag", maxLines = 1, softWrap = false) },
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Tag $tag, from the text" },
        )
    }
    // Tag, set as the settings chips are (a sunken pill, small capitals), so it packs beside them.
    Chip(onClick = { adding = true }, label = "Add a tag", tag = "editor-add-tag") {
        Icon(RhyIcons.Add, contentDescription = null, tint = Rhy.palette.inkSoft, modifier = Modifier.size(16.dp))
        Text("Tag", style = Rhy.type.meta, color = Rhy.palette.inkSoft, maxLines = 1, softWrap = false)
    }
    if (adding) {
        AddTagDialog(
            suggestions = known.filter { k -> (explicit + inline).none { it.equals(k, ignoreCase = true) } },
            onAdd = { onAdd(it); adding = false },
            onDismiss = { adding = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddTagDialog(suggestions: List<String>, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val tag = normalizeTag(text)
    val matching = suggestions.filter { text.isBlank() || it.contains(text.trim().trimStart('#'), ignoreCase = true) }.take(8)
    RhyAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RhyTextField(
                    value = text, onValueChange = { text = it }, singleLine = true,
                    label = { Text("Tag") }, prefix = { Text("#") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { tag?.let(onAdd) }),
                    supportingText = { if (text.isNotBlank() && tag == null) Text("Use letters or numbers") },
                    modifier = Modifier.fillMaxWidth(),
)
                if (matching.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        matching.forEach { s ->
                            RhyActionChip(onClick = { onAdd(s) }, label = { Text("#$s") }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { RhyTextButton(onClick = { tag?.let(onAdd) }, enabled = tag != null) { Text("Add") } },
        dismissButton = { RhyTextButton(onClick = onDismiss) { Text("Cancel") } },
)
}
