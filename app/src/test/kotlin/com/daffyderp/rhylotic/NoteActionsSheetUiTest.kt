package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.NoteAction
import com.daffyderp.rhylotic.feature.notes.NoteActions
import com.daffyderp.rhylotic.feature.notes.NoteActionsState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The note's More options sheet: what it offers keeps every condition the old menu had (locked,
 * Read or Write, templates, a table at the cursor), and at 2.0× text on a 360 dp phone every row
 * is a 48 dp focus stop whose words fit, the four top buttons on one line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-normal-long-notround-port-xhdpi", fontScale = 2f)
class NoteActionsSheetUiTest {
    @get:Rule val compose = createComposeRule()

    private fun labels(s: NoteActionsState) = NoteActions.top(s).map { it.label } + NoteActions.sections(s).flatMap { it.rows.map { r -> r.label } } + NoteActions.trash.label

    @Test fun theOldConditionsHold() {
        val writing = NoteActionsState(writing = true, canResearch = true, commentable = true, inTable = true, canLinkParagraph = true, hasAttachments = true, canOpenBeside = true)
        val w = labels(writing)
        assertTrue(w.containsAll(listOf("Outline", "Research", "Edit table", "Comment on selection", "Copy link to this paragraph", "Focus mode", "Typewriter scrolling", "Full screen", "Attachments", "Open beside…", "Save as template", "Lock note…")))
        assertTrue("no Insert table, no Print", w.none { it == "Insert table" || it.startsWith("Print") })
        // Read: Drop cap in Read instead of the writing modes; no outline, table or full screen.
        val r = labels(writing.copy(writing = false, reading = true))
        assertTrue("Drop cap in Read" in r)
        assertTrue(r.none { it in listOf("Outline", "Edit table", "Focus mode", "Typewriter scrolling", "Full screen", "Comment on selection", "Copy link to this paragraph") })
        // An open locked note: nothing that writes front matter in the clear, and no template copy.
        val locked = labels(writing.copy(locked = true))
        assertTrue(locked.none { it in listOf("Icon and colour…", "Status…", "Appearance…", "Keep a snapshot…", "Word goal…", "Writing session…", "Remind me…", "Save as template", "Copy link to this paragraph", "Lock note…") })
        assertTrue(locked.containsAll(listOf("Remove lock", "Favourite", "Archive", "Version history")))
        // A template can't be saved as a template; no share without a way to share; a running session ends.
        assertFalse("Save as template" in labels(writing.copy(isTemplate = true)))
        assertFalse("Share…" in labels(writing.copy(canShare = false)))
        assertTrue(labels(writing.copy(sessionRunning = true)).let { "End writing session" in it && "Writing session…" !in it })
        assertTrue(labels(writing.copy(openComments = 2)).contains("Comments (2)"))
        assertTrue(labels(writing.copy(hasCover = true)).containsAll(listOf("Change cover picture", "Remove cover picture")))
        // The modes are switches showing their state; Pin and Favourite toggles too.
        val modes = NoteActions.sections(writing.copy(focusMode = true)).flatMap { it.rows }.filter { it.checked != null }
        assertEquals(listOf(NoteAction.FOCUS_MODE, NoteAction.TYPEWRITER), modes.map { it.action })
        assertEquals(true, modes.first().checked)
        // Pin says what a tap does; Favourite is a toggle showing its state.
        assertEquals(listOf("Unpin", "Favourite"), NoteActions.top(writing.copy(pinned = true)).take(2).map { it.label })
        assertEquals(listOf(null, true), NoteActions.top(writing.copy(favourite = true)).take(2).map { it.checked })
    }

    private val inSheet = hasAnyAncestor(hasTestTag("note-actions"))

    @Test fun atTwiceTheTextEveryRowIsA48dpStopWhoseWordsFit() {
        assertEquals(2f, compose.density.fontScale, 0.01f)
        val state = SampleData.editorFormatted.copy(formatted = false, body = "# One\nThe last ferry left Garrow at ten.")
        compose.setContent { RhyloticTheme { EditorContent(state, emptyList(), emptyList(), EditorActions(onShare = {}, onOpenBeside = {})) } }
        compose.onNodeWithContentDescription("More options").performClick()
        compose.waitForIdle()
        val rows = compose.onAllNodes(hasClickAction() and inSheet).fetchSemanticsNodes()
        assertTrue("the sheet has its rows (${rows.size})", rows.size >= 20)
        val min = with(compose.density) { 48.dp.roundToPx() }
        for (n in rows) {
            val label = n.config.getOrElseNullable(SemanticsProperties.Text) { null }?.joinToString().orEmpty()
            assertTrue("$label is at least 48 dp tall (${n.size.height}px)", n.size.height >= min)
            // A keyboard reaches it and TalkBack reads it by its words.
            assertTrue("$label takes focus", n.config.contains(SemanticsActions.RequestFocus) || n.config.contains(SemanticsProperties.Focused))
            assertTrue("a row has words", label.isNotBlank())
        }
        // Nothing cut or ellipsized.
        for (n in compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and inSheet, useUnmergedTree = true).fetchSemanticsNodes()) {
            val out = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
            val t = out.firstOrNull() ?: continue
            // Every line's glyphs within the node's width, none cut short, nothing past the last line.
            val fits = !t.didOverflowHeight && !t.multiParagraph.didExceedMaxLines && (0 until t.lineCount).all { !t.isLineEllipsized(it) && t.getLineRight(it) - t.getLineLeft(it) <= t.size.width + 1 }
            assertTrue("“${t.layoutInput.text}” fits (${t.size}, ${t.lineCount} lines)", fits)
            // No word broken across lines.
            for (i in 1 until t.lineCount) {
                val at = t.getLineStart(i)
                val txt = t.layoutInput.text.text
                assertTrue("“$txt” breaks between words", at == 0 || txt[at - 1].isWhitespace() || txt[at - 1] == '-' || !txt[at].isLetter())
            }
        }
        // The four top buttons share one line.
        val tops = listOf("Unpin", "Favourite", "Share…", "Note info") // the sample note is pinned
            .map { l -> compose.onAllNodes(androidx.compose.ui.test.hasText(l) and hasClickAction() and inSheet).fetchSemanticsNodes().single().boundsInWindow.top }
        assertTrue("one line: $tops", tops.distinct().size == 1)
    }
}
