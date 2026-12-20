package com.daffyderp.rhylotic.feature.notes

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * An Undo to offer on the screen the person lands on: a note archived from inside it is gone from
 * the screen that could offer Undo, so the notes list (or a place's list) shows it instead.
 */
object DepthUndo {
    /** [listOnly]: offered only on the notes list (a smart folder deleted from its own place, which is gone). */
    class Request(val message: String, val listOnly: Boolean = false, val undo: suspend () -> Unit) { val id = System.nanoTime() }

    private val pending = MutableStateFlow<Request?>(null)
    val requests: StateFlow<Request?> = pending.asStateFlow()

    fun post(message: String, listOnly: Boolean = false, undo: suspend () -> Unit) { pending.value = Request(message, listOnly, undo) }

    /** Taken by the screen that shows it, so it is shown once. */
    fun take(r: Request) { if (pending.value === r) pending.value = null }
}

/** Archives [ids] and offers Undo in [snackbar] (an ink slip, as the trash's): Undo brings them back. */
internal suspend fun archiveWithUndo(notes: com.daffyderp.rhylotic.core.data.NotesRepository, ids: List<String>, message: String, snackbar: androidx.compose.material3.SnackbarHostState) {
    notes.archive(ids)
    val r = snackbar.showSnackbar(message, actionLabel = "Undo", withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long)
    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) notes.unarchive(ids)
}

/** Shows each pending [DepthUndo] request (once) in [snackbar]; the place screens leave list-only ones to the list. */
@androidx.compose.runtime.Composable
internal fun DepthUndoHost(snackbar: androidx.compose.material3.SnackbarHostState, isList: Boolean = true) {
    // Keyed on the host, not the request: taking the request must not cancel the snackbar it shows.
    androidx.compose.runtime.LaunchedEffect(snackbar, isList) {
        DepthUndo.requests.collect { r ->
            if (r == null || (r.listOnly && !isList)) return@collect
            DepthUndo.take(r)
            val res = snackbar.showSnackbar(r.message, actionLabel = "Undo", withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long)
            if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) r.undo()
        }
    }
}
