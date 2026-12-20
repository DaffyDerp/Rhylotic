package com.daffyderp.rhylotic.feature.notes

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Undo for whatever was just done, on the ink slip: [message] with Undo for ten seconds; [undo]
 * runs if it is tapped. One slip at a time: a new one takes the place of the one showing (whose
 * change then stands), so a second action never waits behind the first's slip.
 */
suspend fun SnackbarHostState.offerUndo(message: String, undo: () -> Unit): Boolean {
    currentSnackbarData?.dismiss()
    val r = showSnackbar(message, actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Long)
    if (r == SnackbarResult.ActionPerformed) undo()
    return r == SnackbarResult.ActionPerformed
}

/** A plain report on the slip ("Exported 3 notes"), replacing any slip showing. */
suspend fun SnackbarHostState.tell(message: String) {
    currentSnackbarData?.dismiss()
    showSnackbar(message, withDismissAction = true)
}

/**
 * Deletions that can't be taken back once done (Delete for good, Empty trash, Clear list): the
 * things go from the screen at once but are deleted only when their Undo has passed, the next
 * deletion is made, or the screen goes. [hidden] is what the screen leaves out meanwhile.
 */
class PendingDeletes internal constructor(private val appScope: CoroutineScope, private val commit: suspend (List<String>) -> Unit) {
    val hidden = mutableStateListOf<String>()

    /** Hides [ids] and offers Undo; deletes them for good when the slip goes without it. */
    suspend fun offer(snackbar: SnackbarHostState, ids: List<String>, message: String) {
        snackbar.currentSnackbarData?.dismiss()
        hidden += ids
        val r = snackbar.showSnackbar(message, actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Long)
        if (r == SnackbarResult.ActionPerformed) hidden.removeAll(ids.toSet()) else flush(ids)
    }

    /** Deletes [ids] (all still hidden, when null) for good, on the app's scope so leaving the screen can't stop it. */
    fun flush(ids: List<String>? = null) {
        val go = (ids ?: hidden.toList()).filter { it in hidden }
        if (go.isEmpty()) return
        hidden.removeAll(go.toSet())
        appScope.launch { commit(go) }
    }
}

/** [PendingDeletes] for one screen: whatever is still waiting when the screen goes is deleted then. */
@Composable
fun rememberPendingDeletes(commit: suspend (List<String>) -> Unit): PendingDeletes {
    val data = dataContainer()
    val latest = rememberUpdatedState(commit)
    val pending = remember { PendingDeletes(data.appScope) { latest.value(it) } }
    DisposableEffect(pending) { onDispose { pending.flush() } }
    return pending
}

/**
 * An Undo the notes list offers for something done on another screen: a note moved to the trash
 * from its own page lands back on the list, and the list's slip offers to bring it back.
 */
object ListUndo {
    data class Trashed(val ids: List<String>, val title: String)

    val offers = MutableStateFlow<Trashed?>(null)

    fun trashed(id: String, title: String) { offers.value = Trashed(listOf(id), title) }
}
