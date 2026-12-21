package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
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
 * While writing, More options opens a sheet whose sections start with the writing tools (Write,
 * then Focus) and keep the note's housekeeping for later (Look, History, Note), Move to trash last;
 * the four one-tap actions sit along its top. (The tools were once scattered through eighteen rows
 * among pin, cover, print and lock.) Find and replace opens with the replacement showing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class WritingMenuUiTest {
    @get:Rule val compose = createComposeRule()

    private var printed = 0

    private fun open() {
        val state = SampleData.editorFormatted.copy(formatted = false, body = "# One\nThe last ferry left Garrow at ten.")
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions(onShare = {}, onPrint = { printed++ })) } }
        compose.onNodeWithContentDescription("More options").performClick()
        compose.waitForIdle()
    }

    /** The sheet's words, top to bottom: its rows and its section heads. */
    private fun lines(): List<String> = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and hasAnyAncestor(hasTestTag("note-actions")))
        // By where each sits in the sheet (not its clipped bounds: a long sheet scrolls).
        .fetchSemanticsNodes().sortedWith(compareBy({ it.positionInWindow.y }, { it.positionInWindow.x }))
        .map { it.config[SemanticsProperties.Text].joinToString() }

    @Test fun theWritingToolsComeFirstThenTheHousekeeping() {
        open()
        val l = lines()
        assertEquals("the one-tap actions along the top (the sample note is pinned)", listOf("Unpin", "Favourite", "Share…", "Note info"), l.take(4))
        val heads = listOf("WRITE", "FOCUS", "LOOK", "HISTORY", "NOTE")
        assertEquals("sections in order: $l", heads, l.filter { it in heads })
        fun section(h: String) = l.subList(l.indexOf(h) + 1, heads.getOrNull(heads.indexOf(h) + 1)?.let(l::indexOf) ?: l.size)
        assertEquals(listOf("Find and replace", "Outline"), section("WRITE").take(2))
        assertEquals(listOf("Writing session…", "Word goal…", "Focus mode", "Typewriter scrolling", "Full screen"), section("FOCUS"))
        assertEquals(listOf("Version history", "Keep a snapshot…"), section("HISTORY"))
        assertTrue("housekeeping after the tools: $l", "Lock note…" in section("NOTE") && "Archive" in section("NOTE") && "Writing tools" in section("NOTE"))
        assertEquals("Move to trash", l.last())
        // Gone from More options: the format bar and Insert have Insert table, Share… has Print or save as PDF.
        assertTrue(l.none { it == "Insert table" || it == "Print or save as PDF" })
    }

    @Test fun findAndReplaceOpensWithTheReplacement() {
        open()
        compose.onNodeWithText("Find and replace").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Find in note").assertExists()
        compose.onNodeWithContentDescription("Replace with").assertExists()
    }

    @Test fun shareOffersPrintOrSaveAsPdf() {
        open()
        compose.onAllNodes(androidx.compose.ui.test.hasText("Share…") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("PDF").assertExists()
        // Print or save as PDF is the last way to share: Android's print dialog, with Save as PDF.
        compose.onNodeWithText("Print or save as PDF").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals("the print dialog asked for", 1, printed)
    }
}
