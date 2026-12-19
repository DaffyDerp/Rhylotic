package com.daffyderp.rhylotic

import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.debounce
import android.app.Application
import com.daffyderp.rhylotic.core.data.DataContainer
import com.daffyderp.rhylotic.core.data.DataContainerOwner
import com.daffyderp.rhylotic.feature.backup.BackupManager
import com.daffyderp.rhylotic.feature.backup.BackupManagerOwner
import com.daffyderp.rhylotic.feature.backup.BackupPrefs
import com.daffyderp.rhylotic.feature.backup.KeystoreSecretBox

@OptIn(kotlinx.coroutines.FlowPreview::class)
class RhyloticApplication : Application(), DataContainerOwner, BackupManagerOwner {
    /** Pending renames are checked once per process start, not on every activity recreation. */
    private var pendingRenamesChecked = false
    fun claimPendingRenameCheck(): Boolean = !pendingRenamesChecked.also { pendingRenamesChecked = true }

    override val data: DataContainer by lazy { DataContainer(this) }
    /** Keeps reminder jobs in step with tasks while the app runs (WorkManager carries them otherwise). */
    private val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        // Fonts and the grain shader load on a background thread while the activity is created.
        com.daffyderp.rhylotic.core.designsystem.RhyWarmup.start(this)
        appScope.launch {
            data.tasks.tasks
                // Typing autosaves often; wait for a pause before working out reminders.
                .debounce(2_000)
                .map { list -> com.daffyderp.rhylotic.core.model.Reminders.upcoming(list, java.time.LocalDateTime.now()).map { it.key to it.at } }
                .distinctUntilChanged()
                .collect { runCatching { com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.sync(this@RhyloticApplication) } }
        }
        appScope.launch {
            // The Notes widget follows edits (after a pause in typing) and the Lock Rhylotic setting.
            kotlinx.coroutines.flow.combine(data.notes.widgetStamp, data.settings.settings.map { it.appLock }) { a, b -> a to b }
                .debounce(2_000)
                .distinctUntilChanged()
                .collect { runCatching { NotesWidget.refresh(this@RhyloticApplication) } }
        }
    }

    override val backupManager: BackupManager by lazy {
        BackupManager(this, data.backups, BackupPrefs(this), KeystoreSecretBox(), BuildConfig.VERSION_NAME)
    }
}
