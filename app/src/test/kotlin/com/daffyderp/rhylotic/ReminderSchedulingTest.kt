package com.daffyderp.rhylotic

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.daffyderp.rhylotic.core.model.Reminders
import com.daffyderp.rhylotic.core.model.Tasks
import com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderSchedulingTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val data get() = (ctx as RhyloticApplication).data
    private val now = LocalDateTime.of(2026, 12, 18, 10, 0)

    @Before fun setUp() { WorkManagerTestInitHelper.initializeTestWorkManager(ctx) }

    private fun reminderJobs(): List<WorkInfo> =
        WorkManager.getInstance(ctx).getWorkInfosByTag("rhylotic-reminder").get().filter { it.state == WorkInfo.State.ENQUEUED }

    @Test fun onlyTheNextTwoWeeksAreQueuedAndChangesReplaceJobs() = runBlocking {
        val id = data.notes.createNote(
            title = "Shop",
            body = "- [ ] Call the supplier [due:: 2026-12-20 14:00] [remind:: at due, 1 hour before] [id:: call01]\n" +
                "- [ ] Renew the lease [due:: 2027-03-01] [remind:: at due] [id:: lease1]",
        )
        ReminderScheduler.sync(ctx, now)
        assertEquals(2, reminderJobs().size) // the lease is months away: the daily top-up queues it later

        // Moving the due date swaps the jobs; removing the reminder cancels them.
        data.notes.saveEdit(data.notes.getNote(id)!!.let { it.copy(body = it.body.replace("2026-12-20 14:00", "2026-12-21 14:00")) })
        ReminderScheduler.sync(ctx, now)
        assertEquals(2, reminderJobs().size)
        data.notes.saveEdit(data.notes.getNote(id)!!.let { it.copy(body = it.body.replace(" [remind:: at due, 1 hour before]", "")) })
        ReminderScheduler.sync(ctx, now)
        assertEquals(0, reminderJobs().size)
    }

    @Test fun planCapsAndWindows() {
        val body = (1..150).joinToString("\n") { "- [ ] T$it [due:: 2026-12-19] [remind:: at due] [id:: t${it.toString().padStart(5, '0')}]" } +
            "\n- [ ] Far [due:: 2027-02-01] [remind:: at due] [id:: far001]"
        val up = Reminders.upcoming(Tasks.extract("n", "Many", null, body), now)
        val plan = ReminderScheduler.plan(up, now)
        assertEquals(ReminderScheduler.MAX_JOBS, plan.size)
        assertEquals(false, plan.any { it.taskId == "far001" })
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReminderWorkerTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun firingShowsTheTaskAndOpensTasks() = runBlocking {
        org.robolectric.Shadows.shadowOf(ctx as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val worker = androidx.work.testing.TestListenableWorkerBuilder<com.daffyderp.rhylotic.feature.notes.reminders.ReminderWorker>(ctx)
            .setInputData(androidx.work.workDataOf("title" to "Call the supplier", "note" to "Shop", "due" to "Today 2:00 PM", "key" to "call01#0@x"))
            .build()
        assertEquals(androidx.work.ListenableWorker.Result.success(), worker.doWork())
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        val posted = org.robolectric.Shadows.shadowOf(nm).allNotifications.single()
        assertEquals("Call the supplier", posted.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("Today 2:00 PM · Shop", posted.extras.getCharSequence(android.app.Notification.EXTRA_TEXT).toString())
        val intent = org.robolectric.Shadows.shadowOf(posted.contentIntent).savedIntent
        assertEquals(ReminderScheduler.OPEN_TASKS, intent.getStringExtra(ReminderScheduler.EXTRA_OPEN))
    }

    /** Journey 6 (E2E.md): a task is ticked from its reminder, with the app closed. */
    @Test fun theReminderTicksItsTaskFromTheNotification() = runBlocking {
        org.robolectric.Shadows.shadowOf(ctx as android.app.Application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val data = (ctx as RhyloticApplication).data
        val id = data.notes.createNote(title = "Shop", body = "- [ ] Call the supplier [due:: 2026-12-20 14:00] [remind:: at due] [id:: call01]")
        val worker = androidx.work.testing.TestListenableWorkerBuilder<com.daffyderp.rhylotic.feature.notes.reminders.ReminderWorker>(ctx)
            .setInputData(androidx.work.workDataOf("title" to "Call the supplier", "note" to "Shop", "due" to "Today 2:00 PM", "key" to "call01#0@x", "task" to "call01"))
            .build()
        worker.doWork()
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        val posted = org.robolectric.Shadows.shadowOf(nm).allNotifications.single()
        val action = posted.actions.single()
        assertEquals("Done", action.title.toString())
        val sent = org.robolectric.Shadows.shadowOf(action.actionIntent).savedIntent
        assertEquals(com.daffyderp.rhylotic.feature.notes.reminders.ReminderDoneReceiver::class.java.name, sent.component?.className)
        assertEquals("call01", sent.getStringExtra(com.daffyderp.rhylotic.feature.notes.reminders.ReminderDoneReceiver.EXTRA_TASK))

        val ticked = com.daffyderp.rhylotic.feature.notes.reminders.ReminderDoneReceiver.complete(
            ctx, "call01", sent.getIntExtra(com.daffyderp.rhylotic.feature.notes.reminders.ReminderDoneReceiver.EXTRA_NOTIFICATION, -1),
        )
        assertEquals(true, ticked)
        assertEquals(true, data.notes.getNote(id)!!.body.startsWith("- [x] Call the supplier"))
        assertEquals(0, org.robolectric.Shadows.shadowOf(nm).allNotifications.size)
        // A second tap (the notification lingered) changes nothing.
        assertEquals(false, com.daffyderp.rhylotic.feature.notes.reminders.ReminderDoneReceiver.complete(ctx, "call01", 1))
    }

    @Test fun withoutPermissionNothingIsShown() = runBlocking {
        org.robolectric.Shadows.shadowOf(ctx as android.app.Application).denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val worker = androidx.work.testing.TestListenableWorkerBuilder<com.daffyderp.rhylotic.feature.notes.reminders.ReminderWorker>(ctx)
            .setInputData(androidx.work.workDataOf("title" to "X", "key" to "k")).build()
        assertEquals(androidx.work.ListenableWorker.Result.success(), worker.doWork())
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        assertEquals(0, org.robolectric.Shadows.shadowOf(nm).allNotifications.size)
    }
}
