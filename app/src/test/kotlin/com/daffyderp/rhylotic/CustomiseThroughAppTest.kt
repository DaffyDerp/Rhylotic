package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.daffyderp.rhylotic.core.model.SwipeAction
import com.daffyderp.rhylotic.feature.notes.Place
import com.daffyderp.rhylotic.feature.notes.ToolbarAction
import com.daffyderp.rhylotic.feature.notes.ToolbarLayout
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
 * Settings → Customise through the real app and database: what a swipe on a note does, the dock's
 * order, and the editor toolbar's arrangement (stored, and handed to the editor through its hook).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class CustomiseThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** The swipes are on the list's own cards, not the home's copies above them. */
    @org.junit.Before fun listFirst() { foldHome(compose.activity) }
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
    private fun tab(label: String) = hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role) and hasAnyAncestor(hasTestTag("places-dock")) and !hasAnyAncestor(hasTestTag("dock-preview"))
    private fun stored() = runBlocking { data.settings.settings.first() }

    private fun openCustomise() {
        runBlocking { data.settings.setOnboarded(true) }
        settle("the dock") { has(hasTestTag("places-dock")) }
        compose.onAllNodes(tab("Settings"))[0].performClick()
        settle("Help and customising") { has(hasTestTag("open-customise")) }
        compose.onNodeWithTag("open-customise").performScrollTo().performClick()
        settle("Customise") { has(hasTestTag("customise")) }
    }

    private fun back() { compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }

    private fun chip(group: String, label: String) = compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag(group)))

    @Test fun swipeLeftCanMoveANoteToAFolderInsteadOfTrashingIt() {
        val (note, garden) = runBlocking {
            val g = data.notes.createFolder("Garden", null)
            data.notes.createNote(title = "Seed list", body = "Beans and peas.") to g
        }
        openCustomise()
        chip("swipe-left", "Move").performScrollTo().performClick()
        settle("Move stored for left") { stored().custom.swipeLeft == SwipeAction.MOVE }
        back(); back()
        settle("the notes list") { has(hasText("Seed list")) }
        compose.onNodeWithText("Seed list").performTouchInput { swipeLeft() }
        // The card springs back and offers the folder picker, instead of going to the trash.
        settle("the folder picker") { has(hasText("No folder")) }
        assertFalse(runBlocking { data.notes.getNote(note)!!.trashedAt != null })
        // The picker's Garden is the last one drawn (the folder chip is first); a sheet's row takes its click action.
        val gardens = compose.onAllNodes(hasText("Garden") and hasClickAction())
        gardens[gardens.fetchSemanticsNodes().size - 1].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        settle("moved into Garden") { runBlocking { data.notes.getNote(note)!!.folderId } == garden }
        assertFalse(runBlocking { data.notes.getNote(note)!!.trashedAt != null })
    }

    @Test fun aSwipeSetToNothingDoesNothingAndTheTrashSaysHowNotesGetThere() {
        val note = runBlocking { data.notes.createNote(title = "Harbour walk", body = "Boats at dusk.") }
        openCustomise()
        chip("swipe-right", "Nothing").performScrollTo().performClick()
        chip("swipe-left", "Pin").performScrollTo().performClick()
        settle("stored") { stored().custom.swipeRight == SwipeAction.NONE && stored().custom.swipeLeft == SwipeAction.PIN }
        back(); back()
        settle("the notes list") { has(hasText("Harbour walk")) }
        compose.onNodeWithText("Harbour walk").performTouchInput { swipeRight() }
        settle("a moment") { true }
        repeat(10) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); compose.waitForIdle() }
        val n = runBlocking { data.notes.getNote(note)!! }
        assertFalse("swiping right did nothing", n.pinned || n.trashedAt != null)
        // Left now pins.
        compose.onNodeWithText("Harbour walk").performTouchInput { swipeLeft() }
        settle("pinned by a left swipe") { runBlocking { data.notes.getNote(note)!!.pinned } }
        assertFalse(runBlocking { data.notes.getNote(note)!!.trashedAt != null })
    }

    @Test fun theDockFollowsTheChosenOrder() {
        openCustomise()
        compose.onNode(hasContentDescription("Move Web left"), useUnmergedTree = true).performScrollTo().performClick()
        settle("stored") { stored().custom.dockOrder == listOf("Notes", "Web", "Tasks", "Settings") }
        compose.onNode(hasContentDescription("Move Settings left"), useUnmergedTree = true).performScrollTo().performClick()
        settle("stored again") { stored().custom.dockOrder == listOf("Notes", "Web", "Settings", "Tasks") }
        back(); back()
        settle("the notes list's dock") { compose.onAllNodes(tab("Tasks")).fetchSemanticsNodes().isNotEmpty() }
        fun x(label: String) = compose.onAllNodes(tab(label)).fetchSemanticsNodes().first().boundsInRoot.center.x
        assertTrue("Notes, Web | New note | Settings, Tasks", x("Notes") < x("Web") && x("Web") < x("Settings") && x("Settings") < x("Tasks"))
        // New note keeps the middle.
        val newNote = compose.onAllNodes(hasText("New note") and hasAnyAncestor(hasTestTag("places-dock")), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.center.x
        assertTrue(x("Web") < newNote && newNote < x("Settings"))
        // Back to the usual order from Customise.
        compose.onAllNodes(tab("Settings"))[0].performClick()
        settle("Settings") { has(hasTestTag("open-customise")) }
        compose.onNodeWithTag("open-customise").performScrollTo().performClick()
        settle("Customise") { has(hasText("Back to the usual order")) }
        compose.onNodeWithText("Back to the usual order").performScrollTo().performClick()
        settle("usual order") { stored().custom.dockOrder.isEmpty() }
        assertEquals(Place.entries.toList(), com.daffyderp.rhylotic.feature.notes.dockOrder(stored().custom.dockOrder))
    }

    @Test fun theToolbarCanBeReorderedAndToolsHidden() {
        openCustomise()
        // Every tool the editor has is listed, by its own name.
        for (t in ToolbarAction.entries) assertTrue(t.name, has(hasTestTag("tool-row-${t.name}")))
        compose.onNode(hasContentDescription("Move Bold up"), useUnmergedTree = true).performScrollTo().performClick()
        settle("Bold moved") { stored().custom.toolbarOrder.indexOf("BOLD") == ToolbarAction.BOLD.ordinal - 1 }
        compose.onNodeWithTag("tool-shown-TAG").performScrollTo().performClick()
        settle("Tag hidden") { "TAG" in stored().custom.toolbarHidden }
        // What the editor's toolbar gets from its hook: Bold one earlier, Tag gone, nothing else lost.
        val shown = stored().custom.let { ToolbarLayout(it.toolbarOrder, it.toolbarHidden) }.arrange(ToolbarAction.entries) { it.name }
        assertEquals(ToolbarAction.BOLD, shown[ToolbarAction.BOLD.ordinal - 1])
        assertFalse(ToolbarAction.TAG in shown)
        assertEquals(ToolbarAction.entries.size - 1, shown.size)
        // The preview shows it too.
        assertFalse(has(hasContentDescription("Tag") and hasAnyAncestor(hasTestTag("toolbar-preview"))))
        assertTrue(has(hasContentDescription("Bold") and hasAnyAncestor(hasTestTag("toolbar-preview"))))
        compose.onNodeWithText("Back to the usual toolbar").performScrollTo().performClick()
        settle("reset") { stored().custom.toolbarOrder.isEmpty() && stored().custom.toolbarHidden.isEmpty() }
    }

    /** The hook keeps a saved order through tools being added and removed (the tools list is data). */
    @Test fun aSavedToolbarOrderSurvivesNewAndRemovedTools() {
        val layout = ToolbarLayout(order = listOf("C", "GONE", "A"), hidden = setOf("B"))
        assertEquals(listOf("C", "A", "D"), layout.arrange(listOf("A", "B", "C", "D")) { it })
        assertEquals(listOf("C", "A", "B", "D"), layout.ordered(listOf("A", "B", "C", "D")) { it })
    }
}
