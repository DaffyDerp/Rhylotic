package com.daffyderp.rhylotic

import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.daffyderp.rhylotic.crash.CrashCatcher
import com.daffyderp.rhylotic.crash.CrashReports
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Settings → About → Send feedback: one text file (app, phone, recent log, last crash) through the share sheet. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class SendFeedbackUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as RhyloticApplication

    @org.junit.Before fun roots() = forgetFileProviderRoots()
    @After fun clean() { app.crashReports.dismiss() }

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
    private fun tab(label: String) = hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role)

    /** Opens Settings, taps Send feedback, and returns the shared file's text and the share intent. */
    private fun sendFeedback(): Pair<String, Intent> {
        runBlocking { app.data.settings.setOnboarded(true) }
        settle("the dock") { has(hasTestTag("places-dock")) }
        compose.onAllNodes(tab("Settings"))[0].performClick()
        settle("About") { has(hasTestTag("send-feedback")) }
        assertTrue("it says what's in it", has(hasText("no note text", substring = true, ignoreCase = true)))
        shadowOf(app).clearNextStartedActivities()
        compose.onNodeWithTag("send-feedback").performScrollTo().performClick()
        var chooser: Intent? = null
        settle("the share sheet") { chooser = chooser ?: shadowOf(app).nextStartedActivity; chooser != null }
        assertEquals(Intent.ACTION_CHOOSER, chooser!!.action)
        @Suppress("DEPRECATION") val send = chooser!!.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("text/plain", send.type)
        assertTrue(send.getStringExtra(Intent.EXTRA_SUBJECT)!!.startsWith("Rhylotic feedback"))
        @Suppress("DEPRECATION") val uri = send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertNotNull(uri)
        assertTrue(uri!!.toString().endsWith(CrashReports.FEEDBACK_FILE))
        return app.contentResolver.openInputStream(uri)!!.bufferedReader().readText() to send
    }

    @Test fun theFeedbackFileHasTheAppThePhoneAndTheRecentLog() {
        val (text, _) = sendFeedback()
        for (expected in listOf(
            "Rhylotic feedback", "no note text",
            "App: Rhylotic ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            "Device: ", "Android: ", "(API 34)", "Screen: 411 × 891 dp",
            "== Recent app log", "I App: started", "I Activity: MainActivity created", "I Nav: notes", "I Nav: settings",
            "== Last crash report ==", "None: Rhylotic hasn't crashed",
        )) assertTrue("feedback has “$expected”:\n$text", text.contains(expected))
    }

    @Test fun theFeedbackFileCarriesTheLastCrashReport() {
        CrashCatcher(app.crashReports, previous = { _, _ -> }).uncaughtException(Thread.currentThread(), IllegalArgumentException("x"))
        val (text, _) = sendFeedback()
        val crash = text.substringAfter("== Last crash report ==")
        assertTrue(crash, crash.contains("Rhylotic crash report"))
        assertTrue(crash, crash.contains("java.lang.IllegalArgumentException"))
    }
}
