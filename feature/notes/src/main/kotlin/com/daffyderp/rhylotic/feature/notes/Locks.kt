@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyCheckbox
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhySwitch
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.runtime.collectAsState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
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
fun LockedGate(title: String, error: String?, fingerprint: Boolean, onUnlock: (CharArray) -> Unit, onFingerprint: () -> Unit, modifier: Modifier = Modifier) =
    PasswordGate(title.ifBlank { "Locked note" }, "This note is locked. Its text is encrypted on this phone.", error, fingerprint, onUnlock, onFingerprint, null, modifier)

/** Over the whole app while "Lock Rhylotic" is on. */
@Composable
fun AppLockGate(error: String?, fingerprint: Boolean, onUnlock: (CharArray) -> Unit, onFingerprint: () -> Unit, onForgot: () -> Unit, modifier: Modifier = Modifier) =
    PasswordGate("Rhylotic is locked", "Enter your lock password to open your notes.", error, fingerprint, onUnlock, onFingerprint, onForgot, modifier)

@Composable
private fun PasswordGate(title: String, message: String, error: String?, fingerprint: Boolean, onUnlock: (CharArray) -> Unit, onFingerprint: () -> Unit, onForgot: (() -> Unit)?, modifier: Modifier) {
    var pw by remember { mutableStateOf("") }
    val submit = { if (pw.isNotEmpty()) { onUnlock(pw.toCharArray()); pw = "" } }
    // A locked door, drawn as an engraving: the padlock, its name, one field and one way in.
    Column(
        // Above the keyboard: it covered the password being typed and Unlock.
        modifier.fillMaxSize().imePadding().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = Rhy.spacing.xl, vertical = Rhy.spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        com.daffyderp.rhylotic.core.designsystem.EngravingArt(com.daffyderp.rhylotic.core.designsystem.Engraving.Padlock, Modifier.size(if (com.daffyderp.rhylotic.core.designsystem.largeText()) 110.dp else 150.dp))
        Spacer(Modifier.size(Rhy.spacing.sm))
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Rhy.palette.ink, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text(message, style = Rhy.type.caption.copy(fontSize = 15.sp, lineHeight = 22.sp), color = Rhy.palette.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Rhy.spacing.xs, bottom = Rhy.spacing.xl).widthIn(max = 320.dp))
        RhyTextField(
            pw, { pw = it }, singleLine = true, label = { Text("Lock password") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            isError = error != null,
            supportingText = { error?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
)
        Spacer(Modifier.size(Rhy.spacing.md))
        RhyButton(onClick = submit, enabled = pw.isNotEmpty(), modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth()) {
            Icon(RhyIcons.Unlock, null, Modifier.size(18.dp)); Text("Unlock")
        }
        if (fingerprint) RhySecondaryButton(onClick = onFingerprint, modifier = Modifier.padding(top = Rhy.spacing.sm).widthIn(max = 360.dp).fillMaxWidth()) {
            Icon(RhyIcons.Fingerprint, null, Modifier.size(18.dp)); Text("Use fingerprint")
        }
        if (onForgot != null) RhyTextButton(onClick = onForgot, modifier = Modifier.padding(top = Rhy.spacing.sm).heightIn(min = 48.dp)) { Text("Forgot it? Use the recovery key") }
    }
}

/**
 * Locking a note. The first time it sets the lock password (asked twice, with a plain warning);
 * after that it asks for the password only if the vault is closed.
 */
@Composable
fun LockDialog(setUp: Boolean, open: Boolean, onLock: (hideTitle: Boolean, password: CharArray?, onResult: (String?) -> Unit) -> Unit, onDismiss: () -> Unit, count: Int = 1) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var hide by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val needsPw = !setUp || !open
    val mismatch = !setUp && again.isNotEmpty() && again != pw
    val ready = !needsPw || (pw.isNotEmpty() && (setUp || (pw == again && pw.length >= 4)))
    RhyAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (!setUp) "Choose a lock password" else if (count == 1) "Lock this note" else "Lock $count notes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                if (!setUp) Text(
                    "Locked notes are encrypted with this password. Nobody can recover it, including Rhylotic: if you forget it, locked notes can't be opened. It goes into backups only as a lock, never as the password.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                else if (!open) Text("Enter your lock password.", style = MaterialTheme.typography.bodyMedium)
                if (needsPw) RhyTextField(pw, { pw = it; error = null }, singleLine = true, label = { Text(if (setUp) "Lock password" else "New lock password") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                if (!setUp) RhyTextField(again, { again = it }, singleLine = true, label = { Text("The same again") }, isError = mismatch,
                    supportingText = { Text(if (mismatch) "The two don't match." else "At least 4 characters.") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Checkbox) { hide = !hide }, verticalAlignment = Alignment.CenterVertically) {
                    RhyCheckbox(hide, null)
                    Column(Modifier.padding(start = Rhy.spacing.sm)) {
                        Text("Hide the title too", style = MaterialTheme.typography.bodyLarge)
                        Text("The list shows “Locked note”, and links to it stop working until it's unlocked.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
        },
        confirmButton = {
            RhyTextButton(enabled = ready, onClick = {
                onLock(hide, if (needsPw) pw.toCharArray() else null) { e -> if (e == null) onDismiss() else error = e }
            }) { Text("Lock") }
        },
        dismissButton = { RhyTextButton(onClick = onDismiss) { Text("Cancel") } },
)
}

/** Settings → Locks: the lock password, its recovery key, fingerprint, and locking the whole app. */
@Composable
fun LockedNotesSection() {
    val data = dataContainer()
    val context = androidx.compose.ui.platform.LocalContext.current
    val locks = data.locks
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val settings by data.settings.settings.collectAsState(initial = null)
    var tick by remember { mutableStateOf(0) } // re-read vault state after changes
    var dialog by remember { mutableStateOf<LockDialogKind?>(null) }
    var afterPassword by remember { mutableStateOf<(() -> Unit)?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val setUp = remember(tick) { locks.isSetUp }
    val bio = remember(tick) { BiometricLock.enabled(locks) }
    val hasRecovery = remember(tick) { locks.hasRecoveryKey }
    val canBio = remember { BiometricLock.available(context) }
    fun withOpenVault(then: () -> Unit) { if (locks.isOpen) then() else { afterPassword = then; dialog = LockDialogKind.PASSWORD } }
    fun turnOnFingerprint() {
        val act = context as? androidx.fragment.app.FragmentActivity ?: return
        BiometricLock.enable(act, locks) { err -> message = err ?: "Fingerprint unlock is on."; tick++ }
    }
    LockedNotesSectionContent(
        setUp = setUp, appLockOn = settings?.appLock == true, fingerprintOn = bio, fingerprintAvailable = canBio, hasRecoveryKey = hasRecovery, message = message,
        onSetUp = { dialog = LockDialogKind.SET_UP },
        onAppLock = { on ->
            scope.launch { data.settings.setAppLock(on) }
            if (on) locks.appLocked.value = false // already inside: don't lock until next time
            message = if (on) "Rhylotic will ask for the lock password when you come back." else "Rhylotic opens without a password."
        },
        onChangePassword = { dialog = LockDialogKind.CHANGE },
        onFingerprint = { on ->
            if (!on) { BiometricLock.disable(locks); message = "Fingerprint unlock is off."; tick++ }
            else withOpenVault(::turnOnFingerprint)
        },
        onLockNow = { locks.close(); message = "Locked notes are locked." },
        onRecoveryKey = { withOpenVault { locks.newRecoveryKey(); tick++ } },
        onForgot = { dialog = LockDialogKind.FORGOT },
    )
    when (dialog) {
        LockDialogKind.SET_UP -> ChooseLockPasswordDialog(
            onChoose = { pw -> locks.setUp(pw); pw.fill(' '); message = "Lock password set."; tick++ },
            onDismiss = { dialog = null },
        )
        LockDialogKind.CHANGE -> ChangeLockPasswordDialog(
            onChange = { current, new ->
                when {
                    !locks.open(current) -> "That isn't the current lock password."
                    !locks.changePassword(new) -> "Couldn't change the password."
                    else -> { message = "Lock password changed."; null }
                }
            },
            onDismiss = { dialog = null },
        )
        LockDialogKind.FORGOT -> ResetWithRecoveryKeyDialog(
            onReset = { key, pw -> if (locks.resetWithRecoveryKey(key, pw)) { message = "New lock password set."; tick++; null } else "That recovery key doesn't fit this lock." },
            onDismiss = { dialog = null },
        )
        LockDialogKind.PASSWORD -> PasswordPrompt(
            title = "Enter your lock password",
            onSubmit = { pw -> if (locks.open(pw)) { dialog = null; afterPassword?.invoke(); afterPassword = null; null } else "That isn't the lock password." },
            onDismiss = { dialog = null; afterPassword = null },
        )
        null -> Unit
    }
}

private enum class LockDialogKind { SET_UP, CHANGE, FORGOT, PASSWORD }

@Composable
fun LockedNotesSectionContent(
    setUp: Boolean, appLockOn: Boolean, fingerprintOn: Boolean, fingerprintAvailable: Boolean, hasRecoveryKey: Boolean, message: String?,
    onSetUp: () -> Unit = {}, onAppLock: (Boolean) -> Unit = {}, onChangePassword: () -> Unit = {}, onFingerprint: (Boolean) -> Unit = {},
    onLockNow: () -> Unit = {}, onRecoveryKey: () -> Unit = {}, onForgot: () -> Unit = {},
) {
    val s = Rhy.spacing
    com.daffyderp.rhylotic.core.designsystem.SettingsCard("Locks") {
        if (!setUp) {
            Text("One lock password locks single notes (from a note's menu) or the whole app. It comes with a recovery key in case you forget it.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = s.xs))
            RhySecondaryButton(onClick = onSetUp, modifier = Modifier.heightIn(min = 48.dp)) { Icon(RhyIcons.Lock, null, Modifier.size(18.dp)); Spacer(Modifier.size(s.xs)); Text("Choose a lock password") }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = s.xs).semantics { liveRegion = LiveRegionMode.Polite }) }
            return@SettingsCard
        }
        Text("Locked notes lock again 30 seconds after you leave Rhylotic.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SwitchRow("Lock Rhylotic", "Ask for the lock password whenever you come back after 30 seconds. Also hides your notes from the recent-apps view.", appLockOn, onAppLock)
        if (fingerprintAvailable) SwitchRow("Unlock with fingerprint", "The password always works too.", fingerprintOn, onFingerprint)
        Spacer(Modifier.size(2.dp))
        com.daffyderp.rhylotic.core.designsystem.RhyCardAction("Lock now", onLockNow, icon = RhyIcons.Lock, supporting = "Locked notes close until the password is given again.")
        // Every row carries an icon, so all the names start on one edge.
        com.daffyderp.rhylotic.core.designsystem.RhyCardAction("New password", onChangePassword, icon = RhyIcons.Password)
        com.daffyderp.rhylotic.core.designsystem.RhyCardAction(if (hasRecoveryKey) "New recovery key" else "Make a recovery key", onRecoveryKey, icon = RhyIcons.Key)
        if (hasRecoveryKey) com.daffyderp.rhylotic.core.designsystem.RhyCardAction("Forgot password?", onForgot, icon = RhyIcons.Unlock, supporting = "Set a new one with the recovery key.")
        if (!hasRecoveryKey) com.daffyderp.rhylotic.core.designsystem.RhyNotice("No recovery key yet: if you forget the password, locked notes can't be opened.", icon = RhyIcons.Warning, tone = com.daffyderp.rhylotic.core.designsystem.NoticeTone.Gilt)
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = s.xs).semantics { liveRegion = LiveRegionMode.Polite }) }
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Switch) { onChange(!on) }.padding(vertical = Rhy.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = Rhy.spacing.sm)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RhySwitch(checked = on, onCheckedChange = null)
    }
}

/** First lock password from Settings. */
@Composable
fun ChooseLockPasswordDialog(onChoose: (CharArray) -> Unit, onDismiss: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val mismatch = again.isNotEmpty() && again != pw
    RhyAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a lock password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                Text("Locked notes are encrypted with it. Next you'll get a recovery key: keep it somewhere safe, because nothing else can open locked notes if the password is forgotten.", style = MaterialTheme.typography.bodyMedium)
                RhyTextField(pw, { pw = it }, singleLine = true, label = { Text("Lock password") }, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                RhyTextField(again, { again = it }, singleLine = true, label = { Text("The same again") }, isError = mismatch,
                    supportingText = { Text(if (mismatch) "The two don't match." else "At least 4 characters.") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { RhyTextButton(enabled = pw.length >= 4 && pw == again, onClick = { onChoose(pw.toCharArray()); onDismiss() }) { Text("Set password") } },
        dismissButton = { RhyTextButton(onClick = onDismiss) { Text("Cancel") } },
)
}

/** Shows a just-made recovery key once, wherever the lock password was chosen. */
@Composable
fun RecoveryKeyPrompt() {
    val locks = dataContainer().locks
    val key by locks.freshRecoveryKey.collectAsState()
    key?.let { RecoveryKeyDialog(it, onDone = { locks.freshRecoveryKey.value = null }) }
}

@Composable
fun RecoveryKeyDialog(key: String, onDone: () -> Unit) {
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    RhyAlertDialog(
        onDismissRequest = {}, // it must be acknowledged: this is the only time it's shown
        title = { Text("Your recovery key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                Text("If you forget the lock password, this key sets a new one. It's shown only now. Write it down or keep it in a password manager, away from this phone.", style = MaterialTheme.typography.bodyMedium)
                // Cut out of the dialog in the page colour with a rule, like a slip of paper to copy from.
                androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.background, shape = MaterialTheme.shapes.medium,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        // 13 groups: rows of 4, 4 and 5 keep the block even instead of leaving one group alone.
                        key.split('-').let { g -> listOf(g.take(4), g.drop(4).take(4), g.drop(8)) }.filter { it.isNotEmpty() }.joinToString("\n") { it.joinToString(" ") },
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(Rhy.spacing.md).fillMaxWidth().semantics { contentDescription = "Recovery key: " + key.replace("-", " ").toCharArray().joinToString(" ") },
                    )
                }
                RhySecondaryButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(key)); copied = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (copied) "Copied" else "Copy")
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Checkbox) { saved = !saved }, verticalAlignment = Alignment.CenterVertically) {
                    RhyCheckbox(saved, null); Text("I've kept it somewhere safe", Modifier.padding(start = Rhy.spacing.sm), style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = { RhyTextButton(enabled = saved, onClick = onDone) { Text("Done") } },
)
}

/** Forgotten lock password: the recovery key, then a new password twice. [onReset] returns an error, or null when done. */
@Composable
fun ResetWithRecoveryKeyDialog(onReset: (String, CharArray) -> String?, onDismiss: () -> Unit) {
    var key by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val mismatch = again.isNotEmpty() && again != pw
    RhyAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Use the recovery key") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                RhyTextField(key, { key = it; error = null }, label = { Text("Recovery key") }, minLines = 2,
                    supportingText = { Text("Spaces, dashes and capitals don't matter.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth())
                RhyTextField(pw, { pw = it }, singleLine = true, label = { Text("New lock password") }, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                RhyTextField(again, { again = it }, singleLine = true, label = { Text("The same again") }, isError = mismatch,
                    supportingText = { Text(if (mismatch) "The two don't match." else "Locked notes stay as they are.") },
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
        },
        confirmButton = { RhyTextButton(enabled = key.isNotBlank() && pw.length >= 4 && pw == again, onClick = { val e = onReset(key, pw.toCharArray()); if (e == null) onDismiss() else error = e }) { Text("Set password") } },
        dismissButton = { RhyTextButton(onClick = onDismiss) { Text("Cancel") } },
)
}

/** Current password, then the new one twice. [onChange] returns an error message, or null when done. */
@Composable
fun ChangeLockPasswordDialog(onChange: (CharArray, CharArray) -> String?, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val ready = current.isNotEmpty() && new.length >= 4 && new == again
    RhyAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Change lock password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                for ((label, value, set) in listOf(Triple("Current password", current) { v: String -> current = v }, Triple("New password", new) { v: String -> new = v }, Triple("New password again", again) { v: String -> again = v })) {
                    RhyTextField(value, { set(it); error = null }, singleLine = true, label = { Text(label) }, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                }
                Text(if (again.isNotEmpty() && again != new) "The new passwords don't match." else "Locked notes stay as they are; only the lock on them changes.",
                    style = MaterialTheme.typography.bodySmall, color = if (again.isNotEmpty() && again != new) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { RhyTextButton(enabled = ready, onClick = { val e = onChange(current.toCharArray(), new.toCharArray()); if (e == null) onDismiss() else error = e }) { Text("Change") } },
        dismissButton = { RhyTextButton(onClick = onDismiss) { Text("Cancel") } },
)
}

@Composable
fun PasswordPrompt(title: String, onSubmit: (CharArray) -> String?, onDismiss: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    RhyAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            RhyTextField(pw, { pw = it; error = null }, singleLine = true, label = { Text("Lock password") }, isError = error != null,
                supportingText = { error?.let { Text(it) } }, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { RhyTextButton(enabled = pw.isNotEmpty(), onClick = { error = onSubmit(pw.toCharArray()) }) { Text("OK") } },
        dismissButton = { RhyTextButton(onClick = onDismiss) { Text("Cancel") } },
)
}
