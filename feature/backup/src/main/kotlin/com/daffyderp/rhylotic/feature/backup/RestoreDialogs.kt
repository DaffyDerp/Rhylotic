package com.daffyderp.rhylotic.feature.backup

import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.net.Uri
import java.text.DateFormat
import java.util.Date

class RestoreActions(
    val onPassword: (Uri, CharArray) -> Unit = { _, _ -> },
    val onConfirm: () -> Unit = {},
    val onUndo: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** One dialog per restore step; nothing is shown when idle. */
@Composable
fun RestoreDialogs(step: RestoreStep, actions: RestoreActions) {
    when (step) {
        RestoreStep.Idle -> Unit
        RestoreStep.Reading -> Working("Reading the backup…")
        RestoreStep.Restoring -> Working("Restoring…")
        is RestoreStep.NeedsPassword -> PasswordPrompt(step, actions)
        is RestoreStep.Summary -> SummaryDialog(step, actions)
        is RestoreStep.Restored -> RhyAlertDialog(
            onDismissRequest = actions.onDismiss,
            title = { Text("Restored") },
            text = {
                Text(
                    "Rhylotic now holds the ${count(step.notes, "note")} from the backup." +
                        if (step.canUndo) " Your previous notes were saved first; Undo brings them back." else "",
                )
            },
            confirmButton = { RhyTextButton(onClick = actions.onDismiss) { Text("Done") } },
            dismissButton = { if (step.canUndo) RhyTextButton(onClick = actions.onUndo) { Text("Undo restore") } },
)
        RestoreStep.Undone -> RhyAlertDialog(
            onDismissRequest = actions.onDismiss,
            title = { Text("Restore undone") },
            text = { Text("Your notes are back exactly as they were before the restore.") },
            confirmButton = { RhyTextButton(onClick = actions.onDismiss) { Text("Done") } },
)
        is RestoreStep.Failed -> RhyAlertDialog(
            onDismissRequest = actions.onDismiss,
            title = { Text("Couldn't restore") },
            text = { Text(step.message) },
            confirmButton = { RhyTextButton(onClick = actions.onDismiss) { Text("OK") } },
)
    }
}

@Composable
private fun SummaryDialog(step: RestoreStep.Summary, actions: RestoreActions) {
    val b = step.snapshot
    val trashed = b.notes.size - b.activeNoteCount
    RhyAlertDialog(
        onDismissRequest = actions.onDismiss,
        title = { Text("Restore this backup?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Made " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(b.createdAt)) +
                        (if (b.appVersion.isNotBlank()) " by Rhylotic ${b.appVersion}" else ""),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    listOfNotNull(
                        count(b.activeNoteCount, "note"),
                        if (trashed > 0) "$trashed in the trash" else null,
                        count(b.folders.size, "folder"),
                        if (b.versions.isNotEmpty()) count(b.versions.size, "earlier version") else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "This replaces everything in Rhylotic. Your current ${count(step.currentNotes, "note")} are saved first, so you can undo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { RhyTextButton(onClick = actions.onConfirm) { Text("Replace and restore") } },
        dismissButton = { RhyTextButton(onClick = actions.onDismiss) { Text("Cancel") } },
)
}

@Composable
private fun PasswordPrompt(step: RestoreStep.NeedsPassword, actions: RestoreActions) {
    var pw by rememberSaveable(step.error) { mutableStateOf("") }
    RhyAlertDialog(
        onDismissRequest = actions.onDismiss,
        title = { Text("This backup has a password") },
        text = {
            RhyTextField(
                value = pw, onValueChange = { pw = it }, label = { Text("Password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                isError = step.error != null,
                supportingText = { step.error?.let { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
)
        },
        confirmButton = { RhyTextButton(onClick = { actions.onPassword(step.uri, pw.toCharArray()) }, enabled = pw.isNotEmpty()) { Text("Open") } },
        dismissButton = { RhyTextButton(onClick = actions.onDismiss) { Text("Cancel") } },
)
}

@Composable
private fun Working(text: String) {
    RhyAlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (LocalInspectionMode.current) CircularProgressIndicator(progress = { 0.7f }, modifier = Modifier.size(24.dp))
                else CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Text(text)
            }
        },
)
}

private fun count(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
