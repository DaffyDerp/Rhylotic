package com.daffyderp.rhylotic.feature.backup

import android.net.Uri
import com.daffyderp.rhylotic.core.data.backup.BackupException
import com.daffyderp.rhylotic.core.data.backup.BackupSnapshot
import com.daffyderp.rhylotic.core.data.backup.PasswordRequired
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Where the restore flow is. Each step maps to one dialog. */
sealed interface RestoreStep {
    data object Idle : RestoreStep
    data object Reading : RestoreStep
    data class NeedsPassword(val uri: Uri, val error: String? = null) : RestoreStep
    /** What the chosen backup holds, and how many notes would be replaced. */
    data class Summary(val uri: Uri, val snapshot: BackupSnapshot, val currentNotes: Int) : RestoreStep
    data object Restoring : RestoreStep
    data class Restored(val notes: Int, val canUndo: Boolean) : RestoreStep
    data object Undone : RestoreStep
    data class Failed(val message: String) : RestoreStep
}

/**
 * Restore, step by step: pick a file → (password) → summary → confirm →
 * safety copy + restore → offer undo. Kept free of UI so it can be tested.
 */
class RestoreController(private val manager: BackupManager, private val scope: CoroutineScope) {
    private val _step = MutableStateFlow<RestoreStep>(RestoreStep.Idle)
    val step: StateFlow<RestoreStep> = _step.asStateFlow()

    fun picked(uri: Uri) = read(uri, null)

    fun password(uri: Uri, password: CharArray) = read(uri, password)

    private fun read(uri: Uri, password: CharArray?) {
        _step.value = RestoreStep.Reading
        scope.launch {
            _step.value = try {
                RestoreStep.Summary(uri, manager.inspect(uri, password), manager.currentNoteCount())
            } catch (e: PasswordRequired) {
                RestoreStep.NeedsPassword(uri)
            } catch (e: BackupException) {
                if (password != null && e.message?.contains("password") == true) RestoreStep.NeedsPassword(uri, e.message)
                else RestoreStep.Failed(e.message ?: "Couldn't read that backup.")
            } catch (e: Exception) {
                RestoreStep.Failed("Couldn't read that file.")
            }
        }
    }

    fun confirm() {
        val summary = _step.value as? RestoreStep.Summary ?: return
        _step.value = RestoreStep.Restoring
        scope.launch {
            _step.value = try {
                manager.restore(summary.snapshot)
                RestoreStep.Restored(summary.snapshot.activeNoteCount, manager.canUndoRestore())
            } catch (e: Exception) {
                RestoreStep.Failed("The restore didn't finish, so nothing was changed. ${e.message.orEmpty()}".trim())
            }
        }
    }

    fun undo() {
        _step.value = RestoreStep.Restoring
        scope.launch {
            _step.value = try {
                manager.undoRestore()
                RestoreStep.Undone
            } catch (e: Exception) {
                RestoreStep.Failed(e.message ?: "Couldn't undo the restore.")
            }
        }
    }

    fun dismiss() { _step.value = RestoreStep.Idle }
}
