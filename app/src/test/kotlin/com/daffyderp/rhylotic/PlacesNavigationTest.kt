package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Notes, Tasks, Web and Settings are tabs: one dock on each, no back arrows, back goes to Notes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlacesNavigationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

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
    private fun go(label: String) { compose.onAllNodes(tab(label))[0].performClick() }
    private fun current(label: String) = has(tab(label) and isSelected()) || compose.onAllNodes(tab(label)).fetchSemanticsNodes().any { it.config.getOrElse(SemanticsProperties.Selected) { false } }

    @Test fun placesAreTabsWithTheDockOnEach() {
        runBlocking { (compose.activity.application as RhyloticApplication).data.settings.setOnboarded(true) }
        settle("the dock on Notes") { has(hasTestTag("places-dock")) && current("Notes") }
        for (place in listOf("Tasks", "Web", "Settings")) {
            go(place)
            settle("$place selected") { current(place) }
            assertTrue("$place has the dock", has(hasTestTag("places-dock")))
            assertTrue("$place has no back arrow", !has(hasContentDescription("Back")))
        }
        // Back from any place lands on Notes, not on the place before it.
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        settle("back to Notes") { current("Notes") }
        go("Tasks"); settle("Tasks") { current("Tasks") }
        go("Notes"); settle("Notes again") { current("Notes") }
    }

    private fun tabLefts() = listOf("Notes", "Tasks", "Web", "Settings").map { compose.onAllNodes(tab(it))[0].fetchSemanticsNode().boundsInRoot.left }

    @Test fun placesStayPutAndNewNoteWorksEverywhere() {
        runBlocking { (compose.activity.application as RhyloticApplication).data.settings.setOnboarded(true) }
        settle("the dock on Notes") { has(hasTestTag("places-dock")) && current("Notes") }
        val onNotes = tabLefts()
        for (place in listOf("Tasks", "Web", "Settings")) {
            go(place); settle(place) { current(place) }
            org.junit.Assert.assertEquals("tabs don't shift on $place", onNotes, tabLefts())
            assertTrue("New note on $place", has(hasContentDescription("New note") or hasText("New note")))
        }
        go("Tasks"); settle("Tasks") { current("Tasks") }
        compose.onAllNodes(hasContentDescription("New note") or hasText("New note"))[0].performClick()
        settle("a new note opened") { has(hasContentDescription("Note text")) }
    }
}
