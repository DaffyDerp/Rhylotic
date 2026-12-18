package com.daffyderp.rhylotic.feature.backup

import android.content.Context
import android.net.Uri
import com.daffyderp.rhylotic.core.data.backup.BackupException
import com.daffyderp.rhylotic.core.data.backup.PasswordRequired
import com.daffyderp.rhylotic.core.data.importer.ImportPreview
import com.daffyderp.rhylotic.core.data.importer.ImportReport
import com.daffyderp.rhylotic.core.data.importer.Libraries2Importer
import com.daffyderp.rhylotic.core.data.importer.Libraries2Package
import com.daffyderp.rhylotic.core.data.importer.Libraries2Reader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ImportStep {
    data object Idle : ImportStep
    data object Reading : ImportStep
    data class NeedsPassword(val uri: Uri, val error: String? = null) : ImportStep
    data class Preview(val pkg: Libraries2Package, val preview: ImportPreview) : ImportStep
    data object Importing : ImportStep
    data class Done(val report: ImportReport) : ImportStep
    data class Failed(val message: String) : ImportStep
}

/** Import from Libraries 2, step by step: pick → (password) → preview → import → report. */
class ImportController(
    private val context: Context,
    private val importer: Libraries2Importer,
    private val scope: CoroutineScope,
    /** Called once an import finished (e.g. to mark first run as done). */
    private val onImported: suspend (ImportReport) -> Unit = {},
) {
    private val _step = MutableStateFlow<ImportStep>(ImportStep.Idle)
    val step: StateFlow<ImportStep> = _step.asStateFlow()

    fun picked(uri: Uri) = read(uri, null)
    fun password(uri: Uri, password: CharArray) = read(uri, password)

    private fun read(uri: Uri, password: CharArray?) {
        _step.value = ImportStep.Reading
        scope.launch {
            _step.value = try {
                val pkg = withContext(Dispatchers.IO) {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: throw BackupException("Couldn't open that file.")
                    Libraries2Reader.read(bytes, password)
                }
                ImportStep.Preview(pkg, importer.preview(pkg))
            } catch (e: PasswordRequired) {
                ImportStep.NeedsPassword(uri)
            } catch (e: BackupException) {
                if (password != null && e.message?.contains("password") == true) ImportStep.NeedsPassword(uri, e.message)
                else ImportStep.Failed(e.message ?: "Couldn't read that file.")
            } catch (e: Exception) {
                ImportStep.Failed("Couldn't read that file.")
            }
        }
    }

    fun confirm() {
        val p = _step.value as? ImportStep.Preview ?: return
        _step.value = ImportStep.Importing
        scope.launch {
            _step.value = try {
                val report = importer.import(p.pkg)
                onImported(report)
                ImportStep.Done(report)
            } catch (e: Exception) {
                ImportStep.Failed("The import didn't finish, so no notes were changed. ${e.message.orEmpty()}".trim())
            }
        }
    }

    fun dismiss() { _step.value = ImportStep.Idle }
}
