package com.daffyderp.rhylotic.feature.backup

import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhySwitch
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.daffyderp.rhylotic.core.designsystem.Rhy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class BackupActions(
    val onBackUpNow: () -> Unit = {},
    val onChooseFolder: () -> Unit = {},
    val onAutoDaily: (Boolean) -> Unit = {},
    val onSetPassword: (String?) -> Unit = {},
    /** Null hides the Restore button. */
    val onRestore: (() -> Unit)? = null,
)

/** Settings section for backups. Owns the pickers and calls into [manager]. */
@Composable
fun BackupSection(manager: BackupManager) {
    val context = LocalContext.current
    val settings by manager.prefs.settings.collectAsState(initial = BackupSettings())
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var enableAutoAfterPick by remember { mutableStateOf(false) }

    fun run(block: suspend () -> String) {
        scope.launch {
            busy = true
            status = runCatching { block() }.getOrElse { it.message ?: "Something went wrong." }
            busy = false
        }
    }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) { enableAutoAfterPick = false; return@rememberLauncherForActivityResult }
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val name = DocumentFile.fromTreeUri(context, uri)?.name
        scope.launch {
            manager.prefs.setFolder(uri.toString(), name)
            if (enableAutoAfterPick) { manager.prefs.setAutoDaily(true); manager.schedule(true) }
            enableAutoAfterPick = false
            status = "Backups will be saved in “${name ?: "the chosen folder"}”."
        }
    }
    val restore = remember(manager) { RestoreController(manager, scope) }
    val restoreStep by restore.step.collectAsState()
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) restore.picked(uri)
    }
    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) run { manager.backupToUri(uri); "Backup saved." }
    }

    BackupSectionContent(
        settings = settings,
        status = status,
        busy = busy,
        actions = BackupActions(
            onBackUpNow = {
                if (settings.folderUri != null) run { "Saved “${manager.backupToFolder()}”." }
                else scope.launch { createFile.launch(manager.suggestedFileName()) }
            },
            onChooseFolder = { pickFolder.launch(null) },
            onAutoDaily = { on ->
                if (on && settings.folderUri == null) { enableAutoAfterPick = true; pickFolder.launch(null) }
                else scope.launch { manager.prefs.setAutoDaily(on); manager.schedule(on) }
            },
            onSetPassword = { pw -> scope.launch { manager.setPassword(pw); status = if (pw == null) "Password removed. New backups won't be protected." else "Password set. New backups are protected." } },
            onRestore = { pickBackup.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
        ),
    )
    RestoreDialogs(
        step = restoreStep,
        actions = RestoreActions(
            onPassword = restore::password,
            onConfirm = restore::confirm,
            onUndo = restore::undo,
            onDismiss = restore::dismiss,
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupSectionContent(settings: BackupSettings, status: String?, busy: Boolean, actions: BackupActions) {
    val s = Rhy.spacing
    var passwordDialog by rememberSaveable { mutableStateOf(false) }
    com.daffyderp.rhylotic.core.designsystem.SettingsCard("Backups") {
        Text(
            when {
                settings.lastError != null -> "The last automatic backup didn't work: ${settings.lastError}"
                settings.lastBackupAt != null -> "Last backup " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(settings.lastBackupAt))
                else -> "No backups yet. A backup is a zip of all your notes, as Markdown plus a full copy for restoring."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (settings.lastError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.sm)) {
            RhyButton(onClick = actions.onBackUpNow, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (busy) "Backing up…" else "Back up now") }
            actions.onRestore?.let { restore ->
                RhySecondaryButton(onClick = restore, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) { Text("Restore…") }
            }
        }
        // A status line, not an action: inkSoft (DESIGN.md §3, "One accent": the accent is Back up now's alone).
        if (status != null) Text(status, style = MaterialTheme.typography.bodySmall, color = Rhy.palette.inkSoft, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })

        SettingRow(
            title = "Backup folder",
            value = settings.folderName?.ifBlank { null } ?: if (settings.folderUri != null) "Chosen folder" else "Not chosen. Back up now asks where to save.",
            action = if (settings.folderUri == null) "Choose" else "Change",
            onAction = actions.onChooseFolder,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .toggleable(value = settings.autoDaily, role = Role.Switch, onValueChange = actions.onAutoDaily),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Back up every day", style = MaterialTheme.typography.titleMedium)
                Text("Keeps the last 7 days in the backup folder.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RhySwitch(checked = settings.autoDaily, onCheckedChange = null)
        }
        SettingRow(
            title = "Password",
            value = if (settings.hasPassword) "New backups are protected with a password." else "Off. Anyone with the file can read it.",
            action = if (settings.hasPassword) "Change" else "Set",
            onAction = { passwordDialog = true },
        )
    }
    if (passwordDialog) {
        PasswordDialog(
            hasPassword = settings.hasPassword,
            onDismiss = { passwordDialog = false },
            onSet = { actions.onSetPassword(it); passwordDialog = false },
            onRemove = { actions.onSetPassword(null); passwordDialog = false },
        )
    }
}

@Composable
private fun SettingRow(title: String, value: String, action: String, onAction: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // A secondary action, so ink: the card's one accent is Back up now.
        RhyTextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp), contentColor = Rhy.palette.ink) { Text(action) }
    }
}

@Composable
private fun PasswordDialog(hasPassword: Boolean, onDismiss: () -> Unit, onSet: (String) -> Unit, onRemove: () -> Unit) {
    var pw by rememberSaveable { mutableStateOf("") }
    var again by rememberSaveable { mutableStateOf("") }
    val ok = pw.length >= MIN_PASSWORD && pw == again
    RhyAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (hasPassword) "Change backup password" else "Protect backups with a password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "If you forget this password, backups made with it can't be opened. Rhylotic can't recover it.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                RhyTextField(pw, { pw = it }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                RhyTextField(again, { again = it }, label = { Text("Type it again") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    isError = again.isNotEmpty() && again != pw,
                    supportingText = { if (pw.isNotEmpty() && pw.length < MIN_PASSWORD) Text("At least $MIN_PASSWORD characters") else if (again.isNotEmpty() && again != pw) Text("The passwords don't match") })
            }
        },
        confirmButton = { RhyTextButton(onClick = { onSet(pw) }, enabled = ok) { Text("Save") } },
        dismissButton = {
            Row {
                if (hasPassword) RhyTextButton(onClick = onRemove, contentColor = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.danger) { Text("Remove") }
                RhyTextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
)
}

/** Long enough to resist guessing when combined with 600,000 PBKDF2 iterations. */
private const val MIN_PASSWORD = 8
