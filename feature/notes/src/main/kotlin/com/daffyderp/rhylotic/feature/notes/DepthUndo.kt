package com.daffyderp.rhylotic.feature.notes

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

/**
 * An Undo to offer on the screen the person lands on: a note archived from inside it is gone from
 * the screen that could offer Undo, so the notes list (or a place's list) shows it instead.
 */
object DepthUndo {
    class Request(val message: String, val undo: suspend () -> Unit) { val id = System.nanoTime() }

    private val pending = MutableStateFlow<Request?>(null)
    val requests: StateFlow<Request?> = pending.asStateFlow()

    fun post(message: String, undo: suspend () -> Unit) { pending.value = Request(message, undo) }

    /** Taken by the screen that shows it, so it is shown once. */
    fun take(r: Request) { if (pending.value === r) pending.value = null }
}

/** Archives [ids] and offers Undo in [snackbar] (an ink slip, as the trash's): Undo brings them back. */
internal suspend fun archiveWithUndo(notes: com.daffyderp.rhylotic.core.data.NotesRepository, ids: List<String>, message: String, snackbar: androidx.compose.material3.SnackbarHostState) {
    notes.archive(ids)
    val r = snackbar.showSnackbar(message, actionLabel = "Undo", withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long)
    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) notes.unarchive(ids)
}

/** Shows the pending [DepthUndo] request (once) in [snackbar]. */
@androidx.compose.runtime.Composable
internal fun DepthUndoHost(snackbar: androidx.compose.material3.SnackbarHostState) {
    val pending by DepthUndo.requests.collectAsStateCompat()
    androidx.compose.runtime.LaunchedEffect(pending) {
        val r = pending ?: return@LaunchedEffect
        DepthUndo.take(r)
        val res = snackbar.showSnackbar(r.message, actionLabel = "Undo", withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long)
        if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) r.undo()
    }
}

@androidx.compose.runtime.Composable
private fun <T> kotlinx.coroutines.flow.StateFlow<T>.collectAsStateCompat(): androidx.compose.runtime.State<T> = this.collectAsState()
