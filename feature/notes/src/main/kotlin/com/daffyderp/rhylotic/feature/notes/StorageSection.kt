package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.StorageReport
import com.daffyderp.rhylotic.core.designsystem.Rhy
import kotlinx.coroutines.launch

/** "38.2 MB", "640 KB", "12 bytes". */
fun sizeText(bytes: Long): String = when {
    bytes < 1024 -> if (bytes == 1L) "1 byte" else "$bytes bytes"
    bytes < 1024 * 1024 -> "%.0f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / 1048576.0)
    else -> "%.2f GB".format(bytes / 1073741824.0)
}

/** Settings → Storage. */
@Composable
fun StorageSection(onOpenAttachments: () -> Unit = {}) {
    val data = dataContainer()
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf<StorageReport?>(null) }
    var checked by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var askPassword by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { report = data.storage.report() }
    // Deleting waits ten seconds for its Undo (in the card: Settings has no slip), or until Settings closes.
    var waiting by remember { mutableStateOf<List<String>?>(null) }
    val deleting = rememberPendingDeletes { ids ->
        val n = data.storage.deleteUnused(ids)
        report = data.storage.report(); checked = false
        message = if (n == 1) "Deleted 1 unused attachment." else "Deleted $n unused attachments."
    }
    LaunchedEffect(waiting) { val ids = waiting ?: return@LaunchedEffect; kotlinx.coroutines.delay(UNDO_MS); deleting.flush(ids); waiting = null }
    StorageSectionContent(
        report = report, checked = checked, message = message,
        undoable = waiting?.let { if (it.size == 1) "Deleting 1 unused attachment." else "Deleting ${it.size} unused attachments." },
        onUndo = { waiting?.let { deleting.hidden.removeAll(it.toSet()) }; waiting = null },
        onOpenAttachments = onOpenAttachments,
        onCheck = { scope.launch { report = data.storage.report(); checked = true; message = null } },
        // Locked notes closed: their pictures can't be told from unused ones until the password opens them.
        onUnlock = { askPassword = true },
        onDelete = {
            val ids = report?.unused?.map { it.id }.orEmpty()
            deleting.hidden += ids
            waiting = ids
        },
    )
    if (askPassword) PasswordPrompt(
        title = "Enter your lock password",
        onSubmit = { pw ->
            if (data.locks.open(pw)) {
                askPassword = false
                scope.launch { report = data.storage.report(); checked = true; message = null }
                null
            } else "That isn't the lock password."
        },
        onDismiss = { askPassword = false },
    )
}

@Composable
fun StorageSectionContent(report: StorageReport?, checked: Boolean, message: String?, onCheck: () -> Unit = {}, onDelete: () -> Unit = {}, onOpenAttachments: () -> Unit = {}, onUnlock: () -> Unit = {}, undoable: String? = null, onUndo: () -> Unit = {}) {
    val s = Rhy.spacing
    var confirm by remember { mutableStateOf(false) }
    com.daffyderp.rhylotic.core.designsystem.SettingsCard("Storage") {
        Text(
            report?.let { r ->
                "${plural(r.notes, "note")}" + (if (r.trashed > 0) " (and ${r.trashed} in the trash)" else "") +
                    " · ${plural(r.attachments, "attachment")}, ${sizeText(r.attachmentBytes)} · notes database ${sizeText(r.databaseBytes)}"
            } ?: "Counting…",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = s.xs),
        )
        com.daffyderp.rhylotic.core.designsystem.RhyCardAction(
            "Attachments", onOpenAttachments, icon = com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Attach,
            supporting = "See, open, rename and delete pictures, recordings and files, and the notes that use them.",
            modifier = Modifier.testTag("storage-attachments"),
        )
        if (report != null && report.attachments > 0) {
            com.daffyderp.rhylotic.core.designsystem.RhyCardAction("Find unused attachments", onCheck, icon = com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Search, supporting = "Pictures and files no note uses any more.")
            val result = when {
                undoable != null -> undoable
                message != null -> message
                !checked -> null
                report.lockedUnchecked > 0 -> "Locked notes are closed, so the pictures in them can't be told from unused ones. Enter the lock password to check them too."
                report.unused.isEmpty() -> "Every attachment is used by a note, a trashed note or a saved version."
                else -> "${plural(report.unused.size, "attachment")} no note uses, ${sizeText(report.unusedBytes)}."
            }
            result?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = s.xs).semantics { liveRegion = LiveRegionMode.Polite }) }
            if (undoable != null) {
                com.daffyderp.rhylotic.core.designsystem.RhyCardAction("Undo", onUndo, icon = com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Undo, modifier = Modifier.testTag("storage-undo"))
            } else if (checked && message == null && report.lockedUnchecked > 0) {
                com.daffyderp.rhylotic.core.designsystem.RhyCardAction("Enter the lock password", onUnlock, icon = com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Unlock)
            }
            if (undoable == null && checked && message == null && report.lockedUnchecked == 0 && report.unused.isNotEmpty()) {
                com.daffyderp.rhylotic.core.designsystem.RhyCardAction("Delete them", { confirm = true }, icon = com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons.Delete, danger = true)
            }
        }
    }
    if (confirm && report != null) RhyAlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete ${plural(report.unused.size, "unused attachment")}?") },
        text = { Text("${sizeText(report.unusedBytes)} freed. No note, trashed note or saved version uses them. Backups made before now still hold them.") },
        confirmButton = { RhyTextButton(onClick = { confirm = false; onDelete() }, contentColor = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.danger) { Text("Delete") } },
        dismissButton = { RhyTextButton(onClick = { confirm = false }) { Text("Keep them") } },
)
}

/** How long a deletion in Settings waits for its Undo. */
private const val UNDO_MS = 10_000L

private fun plural(n: Int, word: String) = "%,d %s".format(n, if (n == 1) word else word + "s")
