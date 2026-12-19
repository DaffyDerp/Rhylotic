package com.daffyderp.rhylotic.feature.backup

import com.daffyderp.rhylotic.core.data.importer.Libraries2Vault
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
    /** [lockedToOpen] counts Libraries 2 locked notes its PIN could open (0 when there's no vault in the backup). */
    data class Done(val report: ImportReport, val lockedToOpen: Int = 0) : ImportStep
    /** Asking for the Libraries 2 PIN (or recovery key), and Rhylotic's lock password if needed. */
    data class UnlockLocked(val count: Int, val rhyloticSetUp: Boolean, val rhyloticOpen: Boolean, val error: String? = null) : ImportStep
    data object Unlocking : ImportStep
    data class UnlockedDone(val count: Int, val asked: Int) : ImportStep
    data class Failed(val message: String) : ImportStep
}

/** Import from Libraries 2, step by step: pick → (password) → preview → import → report. */
class ImportController(
    private val context: Context,
    private val importer: Libraries2Importer,
    private val scope: CoroutineScope,
    /** Called once an import finished (e.g. to mark first run as done). */
    private val onImported: suspend (ImportReport) -> Unit = {},
    /** Rhylotic's locked notes, for bringing Libraries 2 locked notes across. */
    private val locks: com.daffyderp.rhylotic.core.data.LockRepository? = null,
) {
    private var lastPkg: Libraries2Package? = null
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
                lastPkg = p.pkg
                ImportStep.Done(report, if (locks != null && p.pkg.vault != null) importer.lockedCount(p.pkg) else 0)
            } catch (e: Exception) {
                ImportStep.Failed("The import didn't finish, so no notes were changed. ${e.message.orEmpty()}".trim())
            }
        }
    }

    fun startUnlock() {
        val done = _step.value as? ImportStep.Done ?: return
        val l = locks ?: return
        _step.value = ImportStep.UnlockLocked(done.lockedToOpen, l.isSetUp, l.isOpen)
    }

    /**
     * Opens the Libraries 2 vault with its PIN (or recovery key), makes sure Rhylotic's vault is
     * open (choosing its password the first time), and brings the locked notes across locked.
     */
    fun unlock(secret: String, isRecoveryKey: Boolean, rhyloticPassword: CharArray?) {
        val ask = _step.value as? ImportStep.UnlockLocked ?: return
        val pkg = lastPkg ?: return
        val l = locks ?: return
        _step.value = ImportStep.Unlocking
        scope.launch {
            val key = withContext(Dispatchers.Default) {
                runCatching { if (isRecoveryKey) Libraries2Vault.unlockWithRecovery(pkg.vault!!, secret) else Libraries2Vault.unlockWithPin(pkg.vault!!, secret) }.getOrNull()
            }
            if (key == null) {
                _step.value = ask.copy(error = if (isRecoveryKey) "That recovery key didn't open the Libraries 2 vault." else "That PIN didn't open the Libraries 2 vault.")
                return@launch
            }
            val ready = withContext(Dispatchers.Default) {
                when {
                    !l.isSetUp -> rhyloticPassword != null && rhyloticPassword.size >= 4 && run { l.setUp(rhyloticPassword); true }
                    !l.isOpen -> rhyloticPassword != null && l.open(rhyloticPassword)
                    else -> true
                }
            }
            rhyloticPassword?.fill(' ')
            if (!ready) { key.fill(0); _step.value = ask.copy(error = if (l.isSetUp) "That isn't your Rhylotic lock password." else "Choose a Rhylotic lock password of at least 4 characters."); return@launch }
            val n = importer.importLocked(pkg, key, l)
            key.fill(0)
            _step.value = ImportStep.UnlockedDone(n, ask.count)
        }
    }

    fun dismiss() { _step.value = ImportStep.Idle; lastPkg = null }
}
