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
            // Reading every note for its tasks competes with the first screen for the database and
            // the CPU, so it waits until launch is over. Reminders already set stay set meanwhile.
            kotlinx.coroutines.delay(STARTUP_QUIET_MS)
            // Tasks' reminders and notes' own (front matter `remind:`), together.
            kotlinx.coroutines.flow.combine(data.tasks.tasks, data.notes.noteReminders) { tasks, notes -> tasks to notes }
                // Typing autosaves often; wait for a pause before working out reminders.
                .debounce(2_000)
                .map { (list, notes) ->
                    com.daffyderp.rhylotic.core.model.Reminders.upcoming(list, java.time.LocalDateTime.now()).map { it.key to it.at } +
                        notes.map { (id, v) -> "note:$id" to v.second.at }
                }
                .distinctUntilChanged()
                .collect { runCatching { com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.sync(this@RhyloticApplication) } }
        }
        appScope.launch {
            kotlinx.coroutines.delay(STARTUP_QUIET_MS)
            // Undo files of notes since locked or deleted (one left by a crash, or by an older build
            // that could save after a lock) go: a locked note's text must not sit on disk in the clear.
            runCatching { com.daffyderp.rhylotic.feature.notes.editor.UndoStore(this@RhyloticApplication).keepOnly(data.notes.unlockedIds()) }
        }
        appScope.launch {
            kotlinx.coroutines.delay(STARTUP_QUIET_MS)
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

/** How long background upkeep (reminders, the widget) waits after launch before reading notes. */
private const val STARTUP_QUIET_MS = 5_000L
