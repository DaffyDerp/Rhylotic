package com.daffyderp.rhylotic.feature.backup

import androidx.compose.runtime.remember
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.daffyderp.rhylotic.core.data.importer.Libraries2Package

class ImportActions(
    val onPassword: (Uri, CharArray) -> Unit = { _, _ -> },
    val onConfirm: () -> Unit = {},
    val onDismiss: () -> Unit = {},
    val onStartUnlock: () -> Unit = {},
    val onUnlock: (secret: String, isRecoveryKey: Boolean, rhyloticPassword: CharArray?) -> Unit = { _, _, _ -> },
)

@Composable
fun ImportDialogs(step: ImportStep, actions: ImportActions) {
    when (step) {
        ImportStep.Idle -> Unit
        ImportStep.Reading -> Busy("Reading the Libraries 2 file…")
        ImportStep.Importing -> Busy("Bringing your notes across…")
        is ImportStep.NeedsPassword -> {
            var pw by rememberSaveable(step.error) { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = actions.onDismiss,
                title = { Text("This Libraries 2 backup has a password") },
                text = {
                    OutlinedTextField(
                        value = pw, onValueChange = { pw = it }, label = { Text("Password") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        isError = step.error != null, supportingText = { step.error?.let { Text(it) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                confirmButton = { TextButton(onClick = { actions.onPassword(step.uri, pw.toCharArray()) }, enabled = pw.isNotEmpty()) { Text("Open") } },
                dismissButton = { TextButton(onClick = actions.onDismiss) { Text("Cancel") } },
            )
        }
        is ImportStep.Preview -> {
            val p = step.preview
            AlertDialog(
                onDismissRequest = actions.onDismiss,
                title = { Text("Import from Libraries 2?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            listOfNotNull(
                                plural(p.notes, "note"),
                                if (p.trashedNotes > 0) "${p.trashedNotes} of them in the trash" else null,
                                plural(p.folders, "folder"),
                                if (p.attachments > 0) plural(p.attachments, "attachment") else null,
                                if (p.versions > 0) plural(p.versions, "earlier version") else null,
                                if (p.templates > 0) plural(p.templates, "template") else null,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            if (step.pkg.kind == Libraries2Package.Kind.BACKUP) "From a Libraries 2 backup." else "From a Libraries 2 Markdown export.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (p.alreadyImported > 0) {
                            Text(
                                "${plural(p.alreadyImported, "note")} came across before. They're updated only if they changed in Libraries 2 and you haven't edited them here.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (p.lockedNotes > 0 || p.encryptedAttachments > 0) {
                            Text(
                                listOfNotNull(
                                    if (p.lockedNotes > 0) "${plural(p.lockedNotes, "locked note")} can't be read without Libraries 2's PIN, so they'll be listed, not imported." else null,
                                    if (p.encryptedAttachments > 0) "${plural(p.encryptedAttachments, "locked attachment")} will be skipped." else null,
                                ).joinToString(" "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("Your existing Rhylotic notes stay as they are.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                confirmButton = { TextButton(onClick = actions.onConfirm) { Text("Import") } },
                dismissButton = { TextButton(onClick = actions.onDismiss) { Text("Cancel") } },
            )
        }
        is ImportStep.Done -> {
            val r = step.report
            AlertDialog(
                onDismissRequest = actions.onDismiss,
                title = { Text("Imported") },
                text = {
                    Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            listOfNotNull(
                                "${plural(r.added, "new note")}",
                                if (r.updated > 0) "${r.updated} updated" else null,
                                if (r.unchanged > 0) "${r.unchanged} already up to date" else null,
                                if (r.attachments > 0) plural(r.attachments, "attachment") else null,
                                if (r.versions > 0) plural(r.versions, "earlier version") else null,
                                if (r.templates > 0) "${plural(r.templates, "template")} in Templates" else null,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (r.lockedSkipped.isNotEmpty()) {
                            Text("Not imported because they're locked in Libraries 2:", style = MaterialTheme.typography.bodyMedium)
                            r.lockedSkipped.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                            Text(
                                if (step.lockedToOpen > 0) "Your Libraries 2 PIN can bring them across, locked again in Rhylotic."
                                else "Unlock them in Libraries 2 and export again to bring them across.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (r.encryptedVersionsSkipped > 0) {
                            Text("${plural(r.encryptedVersionsSkipped, "earlier version")} saved while “encrypt everything” was on couldn't be read and stayed behind.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (r.encryptedAttachmentsSkipped > 0) {
                            Text("${plural(r.encryptedAttachmentsSkipped, "locked attachment")} skipped.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                confirmButton = { TextButton(onClick = actions.onDismiss) { Text("Done") } },
                dismissButton = if (step.lockedToOpen > 0) ({ TextButton(onClick = actions.onStartUnlock) { Text("Unlock with PIN") } }) else null,
            )
        }
        is ImportStep.UnlockLocked -> UnlockLockedDialog(step, actions)
        ImportStep.Unlocking -> AlertDialog(
            onDismissRequest = {}, confirmButton = {},
            text = { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text("  Opening the Libraries 2 vault…") } },
        )
        is ImportStep.UnlockedDone -> AlertDialog(
            onDismissRequest = actions.onDismiss,
            title = { Text(if (step.count > 0) "Locked notes brought across" else "Nothing could be opened") },
            text = {
                Text(
                    if (step.count > 0) "${plural(step.count, "locked note")} came across and ${if (step.count == 1) "is" else "are"} locked again in Rhylotic. Open them with your Rhylotic lock password." +
                        (if (step.count < step.asked) " ${step.asked - step.count} couldn't be opened (they may have been damaged in Libraries 2)." else "")
                    else "The PIN opened the vault, but none of the locked notes could be read.",
                )
            },
            confirmButton = { TextButton(onClick = actions.onDismiss) { Text("Done") } },
        )
        is ImportStep.Failed -> AlertDialog(
            onDismissRequest = actions.onDismiss,
            title = { Text("Couldn't import") },
            text = { Text(step.message) },
            confirmButton = { TextButton(onClick = actions.onDismiss) { Text("OK") } },
        )
    }
}

@Composable
private fun Busy(text: String) {
    AlertDialog(
        onDismissRequest = {}, confirmButton = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                if (LocalInspectionMode.current) CircularProgressIndicator(progress = { 0.7f }, modifier = Modifier.size(24.dp))
                else CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Text(text)
            }
        },
    )
}

private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

@Composable
private fun UnlockLockedDialog(step: ImportStep.UnlockLocked, actions: ImportActions) {
    var secret by remember { mutableStateOf("") }
    var recovery by remember { mutableStateOf(false) }
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val needsPw = !step.rhyloticSetUp || !step.rhyloticOpen
    val pwOk = when { !step.rhyloticSetUp -> pw.length >= 4 && pw == again; !step.rhyloticOpen -> pw.isNotEmpty(); else -> true }
    AlertDialog(
        onDismissRequest = actions.onDismiss,
        title = { Text("Unlock ${plural(step.count, "locked note")}") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    secret, { secret = it }, singleLine = true,
                    label = { Text(if (recovery) "Libraries 2 recovery key" else "Libraries 2 PIN") },
                    visualTransformation = if (recovery) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = if (recovery) KeyboardType.Ascii else KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { recovery = !recovery; secret = "" }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (recovery) "Use the PIN instead" else "Forgot the PIN? Use the recovery key")
                }
                if (needsPw) {
                    Text(
                        if (!step.rhyloticSetUp) "They'll be locked again in Rhylotic. Choose a Rhylotic lock password; it can't be recovered, so keep it safe."
                        else "Enter your Rhylotic lock password to lock them again.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(pw, { pw = it }, singleLine = true, label = { Text("Rhylotic lock password") }, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                    if (!step.rhyloticSetUp) OutlinedTextField(again, { again = it }, singleLine = true, label = { Text("The same again") }, isError = again.isNotEmpty() && again != pw,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                }
                step.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = secret.isNotBlank() && pwOk, onClick = { actions.onUnlock(secret, recovery, if (needsPw) pw.toCharArray() else null) }) { Text("Unlock") }
        },
        dismissButton = { TextButton(onClick = actions.onDismiss) { Text("Not now") } },
    )
}
