package com.daffyderp.rhylotic.feature.backup

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import kotlinx.coroutines.launch

/** When the notes list reminds about backups: gently, rarely, and never on an empty notebook. */
object BackupNudgeRule {
    const val DAY = 86_400_000L
    /** Two weeks without a backup is when losing the phone starts to cost real work. */
    const val STALE_DAYS = 14
    /** A dismissal quiets it for as long again. */
    const val QUIET_DAYS = 14

    enum class Kind { NEVER, STALE, FAILING }

    fun kind(s: BackupSettings, now: Long, quietUntil: Long, notes: Int): Kind? = when {
        notes == 0 || now < quietUntil -> null
        s.lastError != null && s.autoDaily -> Kind.FAILING
        s.lastBackupAt == null -> Kind.NEVER
        now - s.lastBackupAt > STALE_DAYS * DAY -> Kind.STALE
        else -> null
    }

    fun message(kind: Kind, s: BackupSettings, now: Long): String = when (kind) {
        Kind.NEVER -> "Your notes live only on this phone. A backup keeps them safe."
        Kind.FAILING -> "The daily backup didn't work: ${s.lastError}"
        Kind.STALE -> "Last backup ${ago(now - (s.lastBackupAt ?: now))}."
    }

    fun ago(ms: Long): String {
        val days = (ms / DAY).toInt()
        return when { days < 21 -> "$days days ago"; days < 60 -> "${days / 7} weeks ago"; days < 730 -> "${days / 30} months ago"; else -> "${days / 365} years ago" }
    }
}

/**
 * The reminder line at the top of the notes list. "Back up now" backs up at once when a folder
 * is set, otherwise opens Settings where backups are set up.
 */
@Composable
fun BackupNudge(manager: BackupManager, notes: Int, onOpenSettings: () -> Unit) {
    val settings by manager.prefs.settings.collectAsState(initial = null)
    val quiet by manager.prefs.nudgeQuietUntil.collectAsState(initial = Long.MAX_VALUE)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }
    val s = settings ?: return
    val now = System.currentTimeMillis()
    val kind = BackupNudgeRule.kind(s, now, quiet, notes)
    BackupNudgeContent(
        message = done ?: kind?.let { BackupNudgeRule.message(it, s, now) },
        action = if (done != null) null else if (busy) "Backing up…" else "Back up now",
        onAction = {
            if (s.folderUri == null) onOpenSettings()
            else if (!busy) scope.launch {
                busy = true
                done = runCatching { manager.backupToFolder(); "Backed up to ${s.folderName ?: "your folder"}." }.getOrElse { "Backup failed: ${it.message ?: "unknown error"}" }
                busy = false
            }
        },
        onDismiss = { done = null; scope.launch { manager.prefs.quietNudge(now + BackupNudgeRule.QUIET_DAYS * BackupNudgeRule.DAY) } },
    )
}

@Composable
fun BackupNudgeContent(message: String?, action: String?, onAction: () -> Unit, onDismiss: () -> Unit) {
    AnimatedVisibility(message != null) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.xs)
                .background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.medium).padding(start = Rhy.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
            if (com.daffyderp.rhylotic.core.designsystem.largeText()) {
                // At very large text the message gets the width and the button sits under it.
                androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(horizontal = Rhy.spacing.sm, vertical = Rhy.spacing.sm)) {
                    Text(message.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    if (action != null) TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) { Text(action) }
                }
            } else {
                Text(message.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f).padding(horizontal = Rhy.spacing.sm, vertical = Rhy.spacing.sm))
                if (action != null) TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) { Text(action) }
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, contentDescription = "Dismiss backup reminder", tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        }
    }
}
