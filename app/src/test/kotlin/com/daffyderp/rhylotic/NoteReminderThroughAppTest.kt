package com.daffyderp.rhylotic

import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.daffyderp.rhylotic.core.model.NoteReminder
import com.daffyderp.rhylotic.core.model.NoteReminders
import com.daffyderp.rhylotic.core.model.ReminderRepeat
import com.daffyderp.rhylotic.feature.notes.reminders.ReminderDoneReceiver
import com.daffyderp.rhylotic.feature.notes.reminders.ReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

private fun ComposeSettle(compose: androidx.compose.ui.test.junit4.ComposeTestRule, condition: () -> Boolean) {
    val end = System.currentTimeMillis() + 15_000
    while (System.currentTimeMillis() < end) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        compose.waitForIdle()
        if (condition()) return
        Thread.sleep(10)
    }
    throw AssertionError("Timed out")
}

/**
 * Journey 17 through the real app (Robolectric, the real database): a note's More → Remind me…
 * (the slip, a one-tap time, Weekly) writes the reminder into its front matter; it shows in the
 * note's header and on its card in the list; it is scheduled with the task reminders' jobs; the
 * notification opens the note; Done moves a weekly reminder on a week and takes a one-off away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class NoteReminderThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val data get() = (compose.activity.application as RhyloticApplication).data
    private fun settle(condition: () -> Boolean) = ComposeSettle(compose, condition)
    private fun has(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Before fun work() { WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext()) }

    @Test fun remindMeFromTheNoteShowsItSchedulesItAndDoneMovesItOn() {
        foldHome(compose.activity) // the list's own cards, not the home's
        val id = runBlocking {
            data.settings.setOnboarded(true)
            data.notes.createNote(title = "Call the boatyard", body = "Ask about the winter mooring.")
        }
        settle { has(hasText("Call the boatyard", substring = true)) }
        compose.onAllNodes(hasText("Call the boatyard", substring = true))[0].performClick()
        settle { has(hasContentDescription("More options")) }
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Remind me…").performSemanticsAction(SemanticsActions.OnClick)
        settle { has(hasTestTag("reminder-slip")) }

        // Tomorrow morning, weekly; then a time typed as people type it.
        compose.onNodeWithText("Tomorrow morning").performClick()
        compose.onNodeWithText("Weekly").performClick()
        compose.onNodeWithTag("reminder-time").performTextReplacement("8:30 am")
        settle { has(hasTestTag("reminder-summary") and hasText("Tomorrow 8:30", substring = true)) }
        compose.onNodeWithTag("reminder-set").performClick()
        val tomorrow = LocalDate.now().plusDays(1).atTime(8, 30)
        settle { !has(hasTestTag("reminder-slip")) && has(hasTestTag("editor-reminder")) }
        compose.onNodeWithContentDescription("Reminder, Tomorrow 8:30", substring = true).assertExists()

        // Saved with the note: in its front matter, above the words, which are untouched.
        compose.activity.onBackPressedDispatcher.onBackPressed()
        settle { runBlocking { data.notes.getNote(id)!!.body }.contains("remind:") }
        val body = runBlocking { data.notes.getNote(id)!!.body }
        assertEquals(NoteReminder(tomorrow, ReminderRepeat.WEEK), NoteReminders.read(body))
        assertTrue(body, body.endsWith("Ask about the winter mooring."))

        // On its card in the list.
        settle { has(hasTestTag("card-reminder-$id")) }

        // Scheduled with the reminders' jobs, and the notification opens the note.
        val ctx = compose.activity.applicationContext
        runBlocking { ReminderScheduler.sync(ctx) }
        val key = "note:$id@$tomorrow"
        val jobs = WorkManager.getInstance(ctx).getWorkInfosForUniqueWork("rhylotic-reminder:$key").get().filter { it.state == WorkInfo.State.ENQUEUED }
        assertEquals(1, jobs.size)
        shadowOf(compose.activity.application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val worker = androidx.work.testing.TestListenableWorkerBuilder<com.daffyderp.rhylotic.feature.notes.reminders.ReminderWorker>(ctx)
            .setInputData(androidx.work.workDataOf("title" to "Call the boatyard", "note" to "", "due" to "Tomorrow 8:30 AM · every week", "key" to key, "noteId" to id, "at" to tomorrow.toString()))
            .build()
        runBlocking { worker.doWork() }
        val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
        val posted = shadowOf(nm).allNotifications.single()
        assertEquals("Call the boatyard", posted.extras.getString(android.app.Notification.EXTRA_TITLE))
        val tap = shadowOf(posted.contentIntent).savedIntent
        assertEquals(ReminderScheduler.OPEN_NOTE, tap.getStringExtra(ReminderScheduler.EXTRA_OPEN))
        assertEquals(id, tap.getStringExtra(ReminderScheduler.EXTRA_NOTE))

        // Done: a weekly reminder moves on a week.
        val done = posted.actions.single { it.title == "Done" }
        val sent = shadowOf(done.actionIntent).savedIntent
        val moved = runBlocking {
            ReminderDoneReceiver.completeNote(ctx, sent.getStringExtra(ReminderDoneReceiver.EXTRA_NOTE)!!, sent.getStringExtra(ReminderDoneReceiver.EXTRA_AT), sent.getIntExtra(ReminderDoneReceiver.EXTRA_NOTIFICATION, 0), now = tomorrow.plusMinutes(1))
        }
        assertTrue(moved)
        assertEquals(tomorrow.plusWeeks(1), NoteReminders.read(runBlocking { data.notes.getNote(id)!!.body })!!.at)
        assertTrue(shadowOf(nm).allNotifications.isEmpty())
        // A stale Done (for the time it was before) changes nothing now.
        assertEquals(false, runBlocking { ReminderDoneReceiver.completeNote(ctx, id, tomorrow.toString(), 0) })

        // A one-off is taken away by Done.
        runBlocking { data.notes.setReminder(id, NoteReminder(tomorrow)) }
        assertTrue(runBlocking { ReminderDoneReceiver.completeNote(ctx, id, tomorrow.toString(), 0, now = tomorrow) })
        assertNull(NoteReminders.read(runBlocking { data.notes.getNote(id)!!.body }))
    }
}

/** The reminder's tap: Rhylotic opened with its extras opens that very note. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class NoteReminderOpensTheNoteTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun theNotificationsIntentOpensTheNote() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val data = (ctx as RhyloticApplication).data
        val id = runBlocking {
            data.settings.setOnboarded(true)
            data.notes.createNote(title = "Boatyard", body = "---\nremind: ${LocalDateTime.now().plusDays(1).toLocalDate()} 09:00\n---\nAsk about the mooring.")
        }
        val intent = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!
            .putExtra(ReminderScheduler.EXTRA_OPEN, ReminderScheduler.OPEN_NOTE).putExtra(ReminderScheduler.EXTRA_NOTE, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<MainActivity>(intent).use {
            ComposeSettle(compose) { compose.onAllNodes(hasTestTag("editor-reminder"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(hasContentDescription("More options")).assertExists()
            compose.onAllNodes(hasText("Boatyard"), useUnmergedTree = true)[0].assertExists()
        }
    }
}
