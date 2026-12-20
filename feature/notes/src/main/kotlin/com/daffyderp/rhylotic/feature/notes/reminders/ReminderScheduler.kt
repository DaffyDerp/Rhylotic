package com.daffyderp.rhylotic.feature.notes.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.daffyderp.rhylotic.core.data.DataContainerOwner
import com.daffyderp.rhylotic.core.model.Reminders
import com.daffyderp.rhylotic.core.model.Tasks
import com.daffyderp.rhylotic.core.model.UpcomingReminder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Keeps one WorkManager job per upcoming reminder. WorkManager survives reboots and app
 * updates, so nothing else has to reschedule; this only adds, moves and cancels jobs
 * when tasks change. Only the next [WINDOW_DAYS] are enqueued; a daily job tops it up.
 */
object ReminderScheduler {
    const val CHANNEL = "task-reminders"
    const val EXTRA_OPEN = "rhylotic.open"
    const val OPEN_TASKS = "tasks"
    private const val PREFS = "reminders"
    private const val KEY_SCHEDULED = "scheduled"
    private const val SYNC_WORK = "rhylotic-reminder-sync"
    /** Enqueue only the next two weeks: plenty of headroom, and few jobs. */
    const val WINDOW_DAYS = 14L
    /** WorkManager keeps working with hundreds of jobs, but there's no need for more than this. */
    const val MAX_JOBS = 100

    private fun workName(key: String) = "rhylotic-reminder:$key"

    /** What to schedule: pure, so it's tested without WorkManager. */
    fun plan(upcoming: List<UpcomingReminder>, now: LocalDateTime): List<UpcomingReminder> =
        upcoming.filter { !it.at.isAfter(now.plusDays(WINDOW_DAYS)) }.take(MAX_JOBS)

    suspend fun sync(context: Context, now: LocalDateTime = LocalDateTime.now()) {
        val data = (context.applicationContext as DataContainerOwner).data
        val wanted = plan(Reminders.upcoming(data.tasks.tasks.first(), now), now)
        val wm = WorkManager.getInstance(context)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val before = prefs.getStringSet(KEY_SCHEDULED, emptySet()).orEmpty()
        val nowKeys = mutableSetOf<String>()
        for (r in wanted) {
            // The key includes the time, so a moved due date replaces the old job.
            val key = "${r.key}@${r.at}"
            nowKeys += key
            if (key in before) continue
            val delay = Duration.between(now, r.at).toMillis().coerceAtLeast(0)
            wm.enqueueUniqueWork(
                workName(key), ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ReminderWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf("title" to r.title, "note" to r.note, "due" to Tasks.dueLabel(r.due, r.at.toLocalDate()), "key" to key, "task" to r.taskId))
                    .addTag("rhylotic-reminder")
                    .build(),
            )
        }
        for (gone in before - nowKeys) wm.cancelUniqueWork(workName(gone))
        prefs.edit().putStringSet(KEY_SCHEDULED, nowKeys).apply()
        wm.enqueueUniquePeriodicWork(SYNC_WORK, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<ReminderSyncWorker>(1, TimeUnit.DAYS).build())
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Task reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reminders you set on tasks"
            })
        }
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}

/** Shows one reminder. Fires at its time; if notifications are off it quietly does nothing. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val key = inputData.getString("key") ?: return Result.success()
        val prefs = ctx.getSharedPreferences("reminders", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("scheduled", prefs.getStringSet("scheduled", emptySet()).orEmpty() - key).apply()
        if (!ReminderScheduler.canNotify(ctx)) return Result.success()
        ReminderScheduler.ensureChannel(ctx)
        val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
            putExtra(ReminderScheduler.EXTRA_OPEN, ReminderScheduler.OPEN_TASKS)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val tap = open?.let { PendingIntent.getActivity(ctx, key.hashCode(), it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT) }
        // "Done" ticks the task off from the notification itself (ReminderDoneReceiver), as a person expects.
        val done = inputData.getString("task")?.takeIf { it.isNotBlank() }?.let { task ->
            PendingIntent.getBroadcast(
                ctx, key.hashCode(),
                Intent(ctx, ReminderDoneReceiver::class.java).putExtra(ReminderDoneReceiver.EXTRA_TASK, task).putExtra(ReminderDoneReceiver.EXTRA_NOTIFICATION, key.hashCode()),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val n = NotificationCompat.Builder(ctx, ReminderScheduler.CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(inputData.getString("title").orEmpty().ifBlank { "Task" })
            .setContentText(listOfNotNull(inputData.getString("due"), inputData.getString("note")?.ifBlank { null }).joinToString(" · "))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .apply { done?.let { addAction(android.R.drawable.checkbox_on_background, "Done", it) } }
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(key.hashCode(), n) }
        return Result.success()
    }
}

/** Daily top-up, so reminders beyond the two-week window get scheduled as their day approaches. */
class ReminderSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        ReminderScheduler.sync(applicationContext)
        return Result.success()
    }
}

/**
 * The reminder's "Done" action: ticks the task in its note (a repeating task gets its next copy, as a
 * tick in the app does) and takes the notification away. Works with the app closed.
 */
class ReminderDoneReceiver : android.content.BroadcastReceiver() {
    companion object {
        const val EXTRA_TASK = "rhylotic.task"
        const val EXTRA_NOTIFICATION = "rhylotic.notification"

        /** Ticks the open task with id [taskId], if it's still open; true if one was ticked. */
        suspend fun complete(context: Context, taskId: String, notification: Int): Boolean {
            val data = (context.applicationContext as DataContainerOwner).data
            val task = data.tasks.tasks.first().firstOrNull { it.id == taskId && !it.done }
            val ticked = task != null && data.tasks.toggle(task)
            NotificationManagerCompat.from(context).cancel(notification)
            return ticked
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val task = intent.getStringExtra(EXTRA_TASK) ?: return
        val notification = intent.getIntExtra(EXTRA_NOTIFICATION, 0)
        val pending = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try { complete(context.applicationContext, task, notification) } finally { pending?.finish() }
        }
    }
}
