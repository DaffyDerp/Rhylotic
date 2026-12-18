package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
 * A note's tags. Hand-made tags can be removed; tags written as #words in the
 * text are shown too, marked as coming from the text (edit the text to change them).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagRow(
    explicit: List<String>,
    inline: List<String>,
    known: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val inlineOnly = inline.filter { t -> explicit.none { it.equals(t, ignoreCase = true) } }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        explicit.forEach { tag ->
            InputChip(
                selected = false,
                onClick = { onRemove(tag) },
                label = { Text("#$tag") },
                trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(16.dp)) },
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Tag $tag. Double-tap to remove." },
            )
        }
        inlineOnly.forEach { tag ->
            SuggestionChip(
                onClick = {},
                enabled = false,
                label = { Text("#$tag") },
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Tag $tag, from the text" },
            )
        }
        AssistChip(
            onClick = { adding = true },
            label = { Text("Tag") },
            leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Add a tag" },
        )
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a tag") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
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
                            SuggestionChip(onClick = { onAdd(s) }, label = { Text("#$s") }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { tag?.let(onAdd) }, enabled = tag != null) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
