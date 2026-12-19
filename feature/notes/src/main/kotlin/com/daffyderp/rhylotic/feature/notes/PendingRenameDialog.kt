package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.daffyderp.rhylotic.core.data.PendingRename
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Asked at launch for a rename whose links weren't updated (the app was stopped or killed mid-edit). */
@Composable
fun PendingRenameDialog(p: PendingRename, onUpdate: () -> Unit, onKeep: () -> Unit) {
    RhyAlertDialog(
        onDismissRequest = {},
        title = { Text("Update links?") },
        text = {
            Text(
                "Last time, “${p.oldTitle}” was renamed to “${p.newTitle}”. " +
                    (if (p.count == 1) "1 note still links" else "${p.count} notes still link") + " to the old name.",
            )
        },
        confirmButton = { RhyTextButton(onClick = onUpdate) { Text("Update links") } },
        dismissButton = { RhyTextButton(onClick = onKeep) { Text("Keep old links") } },
)
}

/**
 * Checks once per process start for pending renames and asks about each in
 * turn. [shouldCheck] lets the caller make sure this happens only once.
 */
@Composable
fun PendingRenameCheck(shouldCheck: () -> Boolean) {
    val data = dataContainer()
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    var queue by remember { mutableStateOf<List<PendingRename>>(emptyList()) }
    LaunchedEffect(Unit) { if (shouldCheck()) queue = data.notes.pendingRenames() }
    val current = queue.firstOrNull() ?: return
    PendingRenameDialog(
        p = current,
        onUpdate = { scope.launch { data.notes.applyPendingRename(current); queue = queue.drop(1) } },
        onKeep = { scope.launch { data.notes.clearPendingRename(current.noteId); queue = queue.drop(1) } },
    )
}
