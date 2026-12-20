package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * While writing, More starts with the writing tools (they were scattered through eighteen rows
 * among pin, cover, print and lock, with Version history second to last), and Find and replace
 * opens with the replacement showing (it hid behind a "⋯" in the find slip).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class WritingMenuUiTest {
    @get:Rule val compose = createComposeRule()

    private fun open() {
        val state = SampleData.editorFormatted.copy(formatted = false, body = "# One\nThe last ferry left Garrow at ten.")
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions()) } }
        compose.onNodeWithContentDescription("More options").performClick()
        compose.waitForIdle()
    }

    /** The menu's rows, top to bottom. */
    private fun rows(): List<String> = compose.onAllNodes(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isPopup()))
        // By where each row sits in the menu (not its clipped bounds: a long menu scrolls).
        .fetchSemanticsNodes().sortedBy { it.positionInWindow.y }
        .map { it.config[SemanticsProperties.Text].joinToString() }

    @Test fun theWritingToolsComeFirst() {
        open()
        val r = rows()
        assertEquals(listOf("Find and replace", "Outline", "Word goal…", "Writing tools", "Writing session…", "Focus mode", "Typewriter scrolling", "Full screen", "Version history"), r.take(9))
        assertTrue("housekeeping after the tools: $r", maxOf(r.indexOf("Pin to top"), r.indexOf("Unpin")) > r.indexOf("Copy link to this paragraph") && r.last() == "Move to trash")
    }

    @Test fun findAndReplaceOpensWithTheReplacement() {
        open()
        compose.onNodeWithText("Find and replace").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Find in note").assertExists()
        compose.onNodeWithContentDescription("Replace with").assertExists()
    }
}
