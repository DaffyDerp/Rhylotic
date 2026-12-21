package com.daffyderp.rhylotic

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

/**
 * Importing from Libraries 2 on the welcome page. Bringing notes across ends the first run, and the
 * welcome page took the import's report down with it: nobody was told what came across, what
 * couldn't, or offered "Unlock with PIN" (seen on the emulator, journey 02, 2026-12-21).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class FirstRunImportThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun has(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun settle(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("Timed out waiting for $what")
    }

    @Test fun theReportIsShownAfterTheWelcomePageGoes() {
        val zip = File(compose.activity.cacheDir, "libraries2-backup.zip").apply { File("../tools/e2e/fixtures/libraries2-backup.zip").copyTo(this, overwrite = true) }
        val button = hasText("Import from Libraries 2") and hasClickAction()
        settle("the welcome page") { compose.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(button)[0].performScrollTo().performClick()
        compose.waitForIdle()
        val asked = shadowOf(compose.activity).nextStartedActivityForResult
        shadowOf(compose.activity).receiveResult(asked.intent, Activity.RESULT_OK, Intent().setData(Uri.fromFile(zip)))
        settle("the preview") { has(hasText("Import from Libraries 2?")) }
        compose.onNode(hasText("Import") and hasClickAction()).performClick()
        settle("the library") { has(hasTestTag("places-dock")) }
        settle("the report, over the library") { has(hasText("Imported")) }
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        settle("the report put away") { !has(hasText("Imported")) }
    }
}
