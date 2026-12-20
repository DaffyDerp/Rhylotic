package com.daffyderp.rhylotic

import android.text.style.BackgroundColorSpan
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Writing tools sheet through the real app: More → Writing tools shows the note's readability
 * (Flesch score and its name, sentence and word lengths), its long sentences and its most used
 * words; "Highlight long sentences" marks them in the text with a slip to step through them; a
 * frequent word opens find on every place it stands; Note info leads to the same sheet.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class WritingToolsThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private val long = "When the harbour master finally came down the long stone steps to the water with his lamp and his ledger and his old grey dog we had already been waiting for an hour in the rain."
    private val body = "The harbour was quiet. Boats lay still. $long We went home.\n\n- buy rope\n- call the harbour office"

    private fun row(t: String) {
        app.settle("“$t” in the sheet") { runCatching { compose.onNodeWithTag("writing-tools").performScrollToNode(hasText(t, substring = true)) }.isSuccess }
    }

    private fun chooseInSheet(t: String) {
        val nodes = compose.onAllNodes(hasText(t) and hasClickAction())
        nodes[nodes.fetchSemanticsNodes().size - 1].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(500)
    }

    private fun chooseDesc(d: String) {
        val nodes = compose.onAllNodes(hasContentDescription(d))
        nodes[nodes.fetchSemanticsNodes().size - 1].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(500)
    }

    private fun write() {
        app.pastWelcome(); app.newNote("Harbour")
        // Enter continues the list, as on a keyboard: the second item's "- " comes by itself.
        app.type(body.replace("\n- call", "\ncall"))
        app.settle("typed") { app.text() == body }
    }

    @Test fun readabilityLongSentencesAndTheirHighlights() {
        write()
        app.menu("Writing tools")
        app.settle("the sheet") { app.has(hasTestTag("writing-tools")) }
        row("READABILITY")
        app.settle("the score") { app.has(hasTestTag("readability-score")) }
        row("Flesch reading ease, out of 100")
        row("SENTENCES"); assertTrue(app.shows("6"))
        row("LONGEST SENTENCE"); assertTrue(app.shows("36 words"))
        row("One sentence runs over 25 words.")
        // A tighter line finds the same one; a looser one none.
        chooseDesc("Over 30 words")
        row("One sentence runs over 30 words.")
        chooseDesc("Over 40 words")
        row("No sentence runs over 40 words.")
        chooseDesc("Over 25 words")
        row("Highlight long sentences")
        chooseInSheet("Highlight long sentences")
        app.settle("the slip") { app.has(hasTestTag("long-sentences-slip")) && app.shows("1 of 1, over 25 words") }
        assertTrue("the sheet closed", !app.has(hasTestTag("writing-tools")))
        // The sentence is marked in the text, exactly.
        val v = compose.liveEditor()
        val a = body.indexOf(long)
        app.settle("the mark") { v.editableText.getSpans(0, v.length(), BackgroundColorSpan::class.java).any { v.editableText.getSpanStart(it) == a && v.editableText.getSpanEnd(it) == a + long.length } }
        app.tapDesc("Next long sentence")
        assertEquals(a, v.selectionStart); assertEquals(a + long.length, v.selectionEnd)
        // Typing in the note keeps the mark on its sentence (moved with the words).
        app.cursorAt(0); app.type("Night. ")
        app.settle("the mark moved") { v.editableText.getSpans(0, v.length(), BackgroundColorSpan::class.java).any { v.editableText.getSpanStart(it) == a + 7 && v.editableText.getSpanEnd(it) == a + 7 + long.length } }
        app.tapDesc("Stop highlighting")
        app.settle("the slip gone") { !app.has(hasTestTag("long-sentences-slip")) }
        app.settle("marks gone") { v.editableText.getSpans(0, v.length(), BackgroundColorSpan::class.java).none { v.editableText.getSpanStart(it) == a + 7 && v.editableText.getSpanEnd(it) == a + 7 + long.length } }
    }

    @Test fun aFrequentWordOpensFindAndNoteInfoLeadsHere() {
        write()
        app.menu("Note info")
        app.settle("note info") { app.has(hasTestTag("note-info")) }
        app.settle("the way to the tools") { runCatching { compose.onNodeWithTag("note-info").performScrollToNode(hasText("Readability and most used words")) }.isSuccess }
        chooseInSheet("Readability and most used words")
        app.settle("the tools sheet") { app.has(hasTestTag("writing-tools")) }
        row("MOST USED WORDS")
        app.settle("harbour counted") { runCatching { compose.onNodeWithTag("writing-tools").performScrollToNode(hasTestTag("frequent-harbour")) }.isSuccess }
        assertTrue(app.has(hasTestTag("frequent-harbour") and hasText("3 times", substring = true)) || app.hasMerged(hasTestTag("frequent-harbour") and hasText("3 times", substring = true)))
        assertTrue("common words are left out", !app.has(hasTestTag("frequent-the")))
        val nodes = compose.onAllNodes(hasTestTag("frequent-harbour"))
        nodes[nodes.fetchSemanticsNodes().size - 1].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(500)
        app.settle("find on harbour") { app.has(hasTestTag("find-slip")) && app.shows("1 of 3") }
        // Each place it stands is marked in the text, whole words only.
        val v = compose.liveEditor()
        val at = Regex("\\bharbour\\b").findAll(body).map { it.range.first }.toList()
        assertEquals(3, at.size)
        app.settle("the three marks") { at.all { a -> v.editableText.getSpans(0, v.length(), BackgroundColorSpan::class.java).any { v.editableText.getSpanStart(it) == a && v.editableText.getSpanEnd(it) == a + 7 } } }
    }
}
