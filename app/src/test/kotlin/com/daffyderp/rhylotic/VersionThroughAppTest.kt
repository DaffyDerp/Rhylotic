package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The version line is read through the real app: list → Settings, not a screen built by hand. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VersionThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun settle(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
            if (condition()) return
        }
        throw AssertionError("Timed out")
    }

    private fun has(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test fun settingsReachedFromTheListShowsTheBuiltVersion() {
        runBlocking { (compose.activity.application as RhyloticApplication).data.settings.setOnboarded(true) }
        val settings = hasText("Settings") or hasContentDescription("Settings")
        settle { has(settings) }
        compose.onAllNodes(settings, useUnmergedTree = true)[0].performClick()
        settle { has(hasText("Version ${BuildConfig.VERSION_NAME}")) }
        compose.onNodeWithText("Version ${BuildConfig.VERSION_NAME}").performScrollTo().assertExists()
    }
}
