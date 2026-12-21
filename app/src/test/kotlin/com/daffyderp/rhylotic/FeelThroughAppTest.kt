package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.daffyderp.rhylotic.core.designsystem.HintIds
import com.daffyderp.rhylotic.core.model.SwipeAction
import com.daffyderp.rhylotic.feature.notes.SampleNote
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The app's feel, through the real app and database: Settings → Help (search, a guide's steps, Try
 * it), first-time hints (shown, dismissed, remembered, brought back), and empty states that teach
 * (the blank page's sample note, an empty folder, the Trash's tip that follows the swipes).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class FeelThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as RhyloticApplication
    private val data get() = app.data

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
    private fun has(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tab(label: String) = hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role) and hasAnyAncestor(hasTestTag("places-dock"))
    private fun stored() = runBlocking { data.settings.settings.first() }

    private fun openHelp() {
        runBlocking { data.settings.setOnboarded(true) }
        settle("the dock") { compose.onAllNodes(tab("Settings")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(tab("Settings"))[0].performClick()
        settle("Help and customising") { has(hasTestTag("open-help")) }
        compose.onNodeWithTag("open-help").performScrollTo().performClick()
        settle("Help") { has(hasTestTag("help")) }
    }

    @Test fun helpIsSearchableAndEachGuideTriesItsFeature() {
        openHelp()
        // Grouped by area at first, every guide there.
        assertTrue(has(hasText("Writing", ignoreCase = true)) && has(hasTestTag("guide-new-note")))
        compose.onNode(hasSetTextAction() and (hasTestTag("help-search") or hasAnyAncestor(hasTestTag("help-search")))).performTextInput("swipe")
        settle("the swipe guides") { has(hasTestTag("guide-customise")) && !has(hasTestTag("guide-web")) }
        assertTrue(has(hasTestTag("guide-move-pin")))
        // A guide opens to its steps and its Try it.
        compose.onNodeWithTag("guide-customise").performClick()
        settle("its steps") { has(hasText("Dock: move the places along the bottom; New note stays in the middle.")) }
        compose.onNodeWithTag("try-customise").performScrollTo().performClick()
        settle("Customise opened") { has(hasTestTag("customise")) }
    }

    @Test fun aSearchWithNoGuideSaysSoAndTryItOpensTasks() {
        openHelp()
        compose.onNode(hasSetTextAction() and (hasTestTag("help-search") or hasAnyAncestor(hasTestTag("help-search")))).performTextInput("zebra crossing")
        settle("no guide") { has(hasTestTag("help-none")) }
        assertTrue(has(hasText("No guide for “zebra crossing”")))
        compose.onNode(hasText("Show every guide")).performScrollTo().performClick()
        settle("every guide") { has(hasTestTag("guide-tasks")) || has(hasTestTag("guide-new-note")) }
        compose.onNode(hasSetTextAction() and (hasTestTag("help-search") or hasAnyAncestor(hasTestTag("help-search")))).performTextInput("tasks")
        settle("the tasks guide") { has(hasTestTag("guide-tasks")) }
        compose.onNodeWithTag("guide-tasks").performClick()
        settle("Try it") { has(hasTestTag("try-tasks")) }
        compose.onNodeWithTag("try-tasks").performScrollTo().performClick()
        settle("the Tasks place") { has(hasText("Add a task")) }
    }

    @Test fun aHintShowsUntilDismissedIsRememberedAndComesBackFromHelp() {
        foldHome(compose.activity) // the hint sits among the list's own cards, below the home
        runBlocking { data.notes.createNote(title = "Tide table", body = "High water at six.") }
        runBlocking { data.settings.setOnboarded(true) }
        settle("the swipe hint") { has(hasTestTag("hint-${HintIds.NOTE_SWIPES}")) }
        // It says what swipes do now.
        settle("the hint says what swipes do") { has(hasText("Swipe a note right to pin it, left to move it to the trash.", substring = true)) }
        compose.onNode(hasContentDescription("Dismiss tip") and hasAnyAncestor(hasTestTag("hint-${HintIds.NOTE_SWIPES}"))).performClick()
        settle("remembered") { HintIds.NOTE_SWIPES in stored().custom.hintsSeen }
        settle("gone") { !has(hasTestTag("hint-${HintIds.NOTE_SWIPES}")) }
        // Not shown again when the list is drawn afresh (to Settings and back: the list starts over from the store).
        compose.onAllNodes(tab("Settings"))[0].performClick()
        settle("Settings") { has(hasTestTag("open-help")) }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle("the list again") { has(hasText("Tide table")) }
        repeat(10) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); compose.waitForIdle() }
        assertFalse(has(hasTestTag("hint-${HintIds.NOTE_SWIPES}")))
        // Help → Show tips again.
        compose.onAllNodes(tab("Settings"))[0].performClick()
        settle("Settings") { has(hasTestTag("open-help")) }
        compose.onNodeWithTag("open-help").performScrollTo().performClick()
        settle("Help") { has(hasTestTag("show-tips-again")) }
        compose.onNodeWithTag("show-tips-again").performClick()
        settle("reset") { stored().custom.hintsSeen.isEmpty() && has(hasTestTag("tips-reset")) }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        settle("the hint is back") { has(hasTestTag("hint-${HintIds.NOTE_SWIPES}")) }
    }

    @Test fun theBlankPageOffersASampleNoteThatTeaches() {
        runBlocking { data.settings.setOnboarded(true) }
        settle("the blank page") { has(hasTestTag("try-sample")) }
        assertTrue(has(hasTestTag("empty-tip")))
        compose.onNode(hasTestTag("try-sample")).performScrollTo().performClick()
        settle("the sample note open") { has(hasTestTag("view-switch")) }
        val sample = runBlocking { data.notes.titlesByRecent() }.firstOrNull { it.second == SampleNote.TITLE }
        assertTrue("the sample note was made", sample != null)
        val body = runBlocking { data.notes.getNote(sample!!.first)!!.body }
        for (part in listOf("## Writing", "- [ ] ", "[due:: ", "[[Ideas]]", "#getting-started", "Settings → Help")) assertTrue(part, part in body)
    }

    @Test fun anEmptyFolderAndTheTrashTeachTheWayIn() {
        val folder = runBlocking { data.notes.createFolder("Letters", null) }
        runBlocking { data.settings.setOnboarded(true); data.settings.setSwipe(right = SwipeAction.TRASH, left = SwipeAction.MOVE) }
        settle("the folder chip") { has(hasText("Letters")) }
        compose.onAllNodes(hasText("Letters") and androidx.compose.ui.test.hasClickAction())[0].performClick()
        settle("the empty folder") { has(hasTestTag("empty-folder")) }
        assertTrue(has(hasText("Tap New note while you're here and it's written in this folder.")))
        assertTrue(has(hasText("To bring a note in, hold it in its folder to choose it, then tap Move.")))
        // The Trash says how notes get there, as swipes are set now: right trashes.
        compose.onNode(hasContentDescription("More")).performClick()
        settle("the menu") { has(hasText("Trash")) }
        compose.onAllNodes(hasText("Trash") and androidx.compose.ui.test.hasClickAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performClick()
        settle("the empty Trash") { has(hasText("Trash is empty")) }
        assertTrue(has(hasText("Swipe a note right in the list to move it here, or hold it to choose it and tap Trash.")))
    }
}
