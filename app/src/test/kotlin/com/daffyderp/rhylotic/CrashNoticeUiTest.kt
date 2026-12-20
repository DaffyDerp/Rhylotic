package com.daffyderp.rhylotic

import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.crash.CrashCatcher
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * After a crash, the next launch shows "Something went wrong last time" at the top of the notes
 * list: Share the report opens the share sheet with the report file, Dismiss deletes it.
 * Through the real app: MainActivity, the real database, the report the catcher writes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class CrashNoticeUiTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<RhyloticApplication>()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun library() {
        forgetFileProviderRoots()
        app.crashReports.dismiss()
        runBlocking { app.data.settings.setOnboarded(true); app.data.notes.createNote(title = "Harbour walk", body = "Gulls over the pier.") }
    }
    @After fun close() { scenario?.close(); app.crashReports.dismiss() }

    private fun settle(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
            if (condition()) return
        }
        throw AssertionError("Timed out waiting for $what")
    }
    private fun has(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun launch() {
        scenario?.close()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        settle("the notes list") { has(hasText("Harbour walk")) }
    }
    private fun crashLastTime() {
        // What the catcher does when the app crashes (the previous handler, which would end the process, left out).
        CrashCatcher(app.crashReports, previous = { _, _ -> }).uncaughtException(Thread.currentThread(), IllegalStateException("boom"))
        assertTrue(app.crashReports.report.isFile)
    }
    private val notice = hasText("Something went wrong last time")

    @Test fun noCrashNoNotice() {
        launch()
        assertFalse(has(notice))
    }

    @Test fun shareTheReportOpensTheShareSheetWithTheFile() {
        crashLastTime()
        launch()
        settle("the notice") { has(notice) }
        assertTrue("it says no note text is in it", has(hasText("no note text", substring = true)))
        shadowOf(app).clearNextStartedActivities()
        compose.onAllNodes(hasText("Share the report") and hasClickAction())[0].performClick()
        settle("the notice gone") { !has(notice) }

        val chooser = shadowOf(app).nextStartedActivity
        assertNotNull("the share sheet opened", chooser)
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION") val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        @Suppress("DEPRECATION") val uri = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)!!
        assertEquals("${app.packageName}.files", uri.authority)
        // The FileProvider really serves the report (its path is configured).
        val shared = app.contentResolver.openInputStream(uri)!!.bufferedReader().readText()
        assertTrue(shared, shared.startsWith("Rhylotic crash report"))
        assertTrue(shared.contains("java.lang.IllegalStateException"))

        // Shared: the next launch doesn't ask again; the report stays for Send feedback.
        launch()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500)); compose.waitForIdle()
        assertFalse("not offered again", has(notice))
        assertTrue(app.crashReports.report.isFile)
    }

    @Test fun dismissDeletesTheReport() {
        crashLastTime()
        launch()
        settle("the notice") { has(notice) }
        compose.onAllNodes(hasText("Dismiss") and hasClickAction())[0].performClick()
        settle("the notice gone") { !has(notice) }
        assertFalse("the report is deleted", app.crashReports.report.exists())
        launch()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500)); compose.waitForIdle()
        assertFalse(has(notice))
    }

    @Test fun theNoticeStandsInForTheBackupNudge() {
        launch()
        settle("the backup nudge, with no crash") { has(hasTestTag("backup-nudge")) }
        crashLastTime()
        launch()
        settle("the notice") { has(notice) }
        assertFalse("one notice at a time", has(hasTestTag("backup-nudge")))
    }
}

/**
 * FileProvider remembers each authority's folders in a static map: in Robolectric every test gets
 * new folders in the same JVM, so the map would still point at an earlier test's. Forget them.
 */
internal fun forgetFileProviderRoots() {
    val f = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }
    @Suppress("UNCHECKED_CAST") val cache = f.get(null) as java.util.HashMap<String, Any>
    synchronized(cache) { cache.clear() }
}
