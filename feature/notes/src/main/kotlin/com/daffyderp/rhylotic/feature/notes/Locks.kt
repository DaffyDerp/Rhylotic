package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy

/** In place of a locked note's text until the vault is opened. */
@Composable
fun LockedGate(title: String, error: String?, fingerprint: Boolean, onUnlock: (CharArray) -> Unit, onFingerprint: () -> Unit, modifier: Modifier = Modifier) {
    var pw by remember { mutableStateOf("") }
    val submit = { if (pw.isNotEmpty()) { onUnlock(pw.toCharArray()); pw = "" } }
    Column(modifier.fillMaxSize().padding(Rhy.spacing.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        Spacer(Modifier.size(Rhy.spacing.md))
        Text(title.ifBlank { "Locked note" }, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text("This note is locked. Its text is encrypted on this phone.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Rhy.spacing.xs, bottom = Rhy.spacing.lg))
        OutlinedTextField(
            pw, { pw = it }, singleLine = true, label = { Text("Lock password") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            isError = error != null,
            supportingText = { error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
            if (fingerprint) OutlinedButton(onClick = onFingerprint, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Outlined.Fingerprint, null, Modifier.size(18.dp)); Spacer(Modifier.size(Rhy.spacing.xs)); Text("Fingerprint")
            }
            Button(onClick = submit, enabled = pw.isNotEmpty(), modifier = Modifier.heightIn(min = 48.dp)) { Text("Unlock") }
        }
    }
}

/**
 * Locking a note. The first time it sets the lock password (asked twice, with a plain warning);
 * after that it asks for the password only if the vault is closed.
 */
@Composable
fun LockDialog(setUp: Boolean, open: Boolean, onLock: (hideTitle: Boolean, password: CharArray?, onResult: (String?) -> Unit) -> Unit, onDismiss: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var hide by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val needsPw = !setUp || !open
    val mismatch = !setUp && again.isNotEmpty() && again != pw
    val ready = !needsPw || (pw.isNotEmpty() && (setUp || (pw == again && pw.length >= 4)))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (setUp) "Lock this note" else "Choose a lock password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                if (!setUp) Text(
                    "Locked notes are encrypted with this password. Nobody can recover it, including Rhylotic: if you forget it, locked notes can't be opened. It goes into backups only as a lock, never as the password.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                else if (!open) Text("Enter your lock password.", style = MaterialTheme.typography.bodyMedium)
                if (needsPw) OutlinedTextField(pw, { pw = it; error = null }, singleLine = true, label = { Text(if (setUp) "Lock password" else "New lock password") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                if (!setUp) OutlinedTextField(again, { again = it }, singleLine = true, label = { Text("The same again") }, isError = mismatch,
                    supportingText = { Text(if (mismatch) "The two don't match." else "At least 4 characters.") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Checkbox) { hide = !hide }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(hide, null)
                    Column(Modifier.padding(start = Rhy.spacing.sm)) {
                        Text("Hide the title too", style = MaterialTheme.typography.bodyLarge)
                        Text("The list shows “Locked note”, and links to it stop working until it's unlocked.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = {
                onLock(hide, if (needsPw) pw.toCharArray() else null) { e -> if (e == null) onDismiss() else error = e }
            }) { Text("Lock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Settings → Locked notes. Shown once a lock password exists. */
@Composable
fun LockedNotesSection() {
    val data = dataContainer()
    val context = androidx.compose.ui.platform.LocalContext.current
    val locks = data.locks
    if (!locks.isSetUp) return
    var tick by remember { mutableStateOf(0) } // re-read vault state after changes
    var changing by remember { mutableStateOf(false) }
    var askForFingerprint by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val bio = remember(tick) { BiometricLock.enabled(locks) }
    val canBio = remember { BiometricLock.available(context) }
    fun turnOnFingerprint() {
        val act = context as? androidx.fragment.app.FragmentActivity ?: return
        BiometricLock.enable(act, locks) { err -> message = err ?: "Fingerprint unlock is on."; tick++ }
    }
    LockedNotesSectionContent(
        fingerprintOn = bio, fingerprintAvailable = canBio, message = message,
        onChangePassword = { changing = true },
        onFingerprint = { on ->
            if (!on) { BiometricLock.disable(locks); message = "Fingerprint unlock is off."; tick++ }
            else if (locks.isOpen) turnOnFingerprint() else askForFingerprint = true
        },
        onLockNow = { locks.close(); message = "Locked notes are locked." },
    )
    if (changing) ChangeLockPasswordDialog(
        onChange = { current, new ->
            when {
                !locks.open(current) -> "That isn't the current lock password."
                !locks.changePassword(new) -> "Couldn't change the password."
                else -> { message = "Lock password changed."; null }
            }
        },
        onDismiss = { changing = false },
    )
    if (askForFingerprint) PasswordPrompt(
        title = "Enter your lock password", onSubmit = { pw -> if (locks.open(pw)) { askForFingerprint = false; turnOnFingerprint(); null } else "That isn't the lock password." },
        onDismiss = { askForFingerprint = false },
    )
}

@Composable
fun LockedNotesSectionContent(fingerprintOn: Boolean, fingerprintAvailable: Boolean, message: String?, onChangePassword: () -> Unit, onFingerprint: (Boolean) -> Unit, onLockNow: () -> Unit) {
    val s = Rhy.spacing
    Column(Modifier.padding(top = s.lg)) {
        Text("Locked notes", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
        Text("They lock again 30 seconds after you leave Rhylotic.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (fingerprintAvailable) Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Switch) { onFingerprint(!fingerprintOn) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Unlock with fingerprint", style = MaterialTheme.typography.bodyLarge)
                Text("The password always works too.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.Switch(checked = fingerprintOn, onCheckedChange = null)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
            OutlinedButton(onClick = onChangePassword, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("New password", maxLines = 1) }
            OutlinedButton(onClick = onLockNow, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp)); Spacer(Modifier.size(s.xs)); Text("Lock now", maxLines = 1) }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = s.xs).semantics { liveRegion = LiveRegionMode.Polite }) }
    }
}

/** Current password, then the new one twice. [onChange] returns an error message, or null when done. */
@Composable
fun ChangeLockPasswordDialog(onChange: (CharArray, CharArray) -> String?, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val ready = current.isNotEmpty() && new.length >= 4 && new == again
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change lock password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                for ((label, value, set) in listOf(Triple("Current password", current) { v: String -> current = v }, Triple("New password", new) { v: String -> new = v }, Triple("New password again", again) { v: String -> again = v })) {
                    OutlinedTextField(value, { set(it); error = null }, singleLine = true, label = { Text(label) }, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                }
                Text(if (again.isNotEmpty() && again != new) "The new passwords don't match." else "Locked notes stay as they are; only the lock on them changes.",
                    style = MaterialTheme.typography.bodySmall, color = if (again.isNotEmpty() && again != new) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { TextButton(enabled = ready, onClick = { val e = onChange(current.toCharArray(), new.toCharArray()); if (e == null) onDismiss() else error = e }) { Text("Change") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun PasswordPrompt(title: String, onSubmit: (CharArray) -> String?, onDismiss: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(pw, { pw = it; error = null }, singleLine = true, label = { Text("Lock password") }, isError = error != null,
                supportingText = { error?.let { Text(it) } }, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(enabled = pw.isNotEmpty(), onClick = { error = onSubmit(pw.toCharArray()) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
