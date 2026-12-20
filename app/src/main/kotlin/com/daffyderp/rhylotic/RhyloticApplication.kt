package com.daffyderp.rhylotic

import kotlinx.coroutines.flow.catch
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
    /** Background start-up work. A failure in one job (a database that can't open yet, a widget
     *  that can't refresh) is logged and ends that job alone; it never takes the app down. */
    private val appScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default +
            kotlinx.coroutines.CoroutineExceptionHandler { _, e -> com.daffyderp.rhylotic.core.model.RhyLog.e("App", "background job failed", e) },
    )

    /** The last crash's report, its notice and Send feedback (all on this phone only). */
    val crashReports: com.daffyderp.rhylotic.crash.CrashReports by lazy {
        com.daffyderp.rhylotic.crash.CrashReports(this, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE, BuildConfig.BUILD_TYPE)
    }

    override fun onCreate() {
        super.onCreate()
        // First, so a crash anywhere after this leaves a report (then ends the app as before).
        com.daffyderp.rhylotic.core.model.RhyLog.sink = { level, tag, message ->
            android.util.Log.println(if (level == 'E') android.util.Log.ERROR else if (level == 'W') android.util.Log.WARN else android.util.Log.INFO, "Rhy.$tag", message)
        }
        com.daffyderp.rhylotic.crash.CrashCatcher.install(crashReports)
        com.daffyderp.rhylotic.core.model.RhyLog.i("App", "started ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}, ${BuildConfig.BUILD_TYPE}) on API ${android.os.Build.VERSION.SDK_INT}")
        registerActivityLifecycleCallbacks(LifecycleLog)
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
                .collect {
                    runCatching { com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler.sync(this@RhyloticApplication) }
                        .onFailure { com.daffyderp.rhylotic.core.model.RhyLog.e("Reminders", "sync failed", it) }
                }
        }
        appScope.launch {
            kotlinx.coroutines.delay(STARTUP_QUIET_MS)
            // Undo files of notes since locked or deleted (one left by a crash, or by an older build
            // that could save after a lock) go: a locked note's text must not sit on disk in the clear.
            runCatching { com.daffyderp.rhylotic.feature.notes.editor.UndoStore(this@RhyloticApplication).keepOnly(data.notes.unlockedIds()) }
                .onFailure { com.daffyderp.rhylotic.core.model.RhyLog.e("Undo", "clean-up of undo files failed", it) }
        }
        appScope.launch {
            kotlinx.coroutines.delay(STARTUP_QUIET_MS)
            // The Notes widget follows edits (after a pause in typing) and the Lock Rhylotic setting.
            kotlinx.coroutines.flow.combine(data.notes.widgetStamp, data.settings.settings.map { it.appLock }) { a, b -> a to b }
                .debounce(2_000)
                .distinctUntilChanged()
                .catch { com.daffyderp.rhylotic.core.model.RhyLog.e("Widget", "following edits failed", it) }
                .collect { runCatching { NotesWidget.refresh(this@RhyloticApplication) }.onFailure { com.daffyderp.rhylotic.core.model.RhyLog.e("Widget", "refresh failed", it) } }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        com.daffyderp.rhylotic.core.model.RhyLog.i("App", "trim memory, level $level")
    }

    override fun onLowMemory() {
        super.onLowMemory()
        com.daffyderp.rhylotic.core.model.RhyLog.w("App", "low memory")
    }

    override val backupManager: BackupManager by lazy {
        BackupManager(this, data.backups, BackupPrefs(this), KeystoreSecretBox(), BuildConfig.VERSION_NAME)
    }
}

/** Each screen of the app (by class) coming and going, for the recent log. Nothing about what's on it. */
private object LifecycleLog : android.app.Application.ActivityLifecycleCallbacks {
    private fun log(a: android.app.Activity, what: String) = com.daffyderp.rhylotic.core.model.RhyLog.i("Activity", "${a.javaClass.simpleName} $what")
    override fun onActivityCreated(a: android.app.Activity, saved: android.os.Bundle?) {
        val c = a.resources.configuration
        log(a, "created${if (saved != null) " (restored)" else ""}, ${c.screenWidthDp}×${c.screenHeightDp} dp, text ${c.fontScale}×, ${if (c.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) "landscape" else "portrait"}")
    }
    override fun onActivityStarted(a: android.app.Activity) = log(a, "started")
    override fun onActivityResumed(a: android.app.Activity) = log(a, "resumed")
    override fun onActivityPaused(a: android.app.Activity) = log(a, "paused")
    override fun onActivityStopped(a: android.app.Activity) = log(a, "stopped")
    override fun onActivitySaveInstanceState(a: android.app.Activity, out: android.os.Bundle) = Unit
    override fun onActivityDestroyed(a: android.app.Activity) = log(a, "destroyed${if (a.isChangingConfigurations) " (configuration change)" else ""}")
}

/** How long background upkeep (reminders, the widget) waits after launch before reading notes. */
private const val STARTUP_QUIET_MS = 5_000L
