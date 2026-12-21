package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.model.NoteLooks
import com.daffyderp.rhylotic.core.model.NoteReminders
import com.daffyderp.rhylotic.core.model.WordGoal
import com.daffyderp.rhylotic.feature.notes.editor.LiveEditText
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

/**
 * Front matter in Write through the real app (MainActivity, its database): a note's `status:`,
 * `icon:`, `goal:`, `remind:`… are its settings, not prose, so Write folds them to one quiet line
 * ("Properties · N") that opens raw when the cursor goes into it; typing and saving keep the block
 * exactly as it was.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class FrontMatterThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private val tomorrow = LocalDateTime.now().plusDays(1).toLocalDate()
    private val front = "---\nstatus: Draft\nicon: book\ncolor: sage\ngoal: 3000\nremind: $tomorrow 09:00\n---\n"
    private val words = "The quay at dawn, and the ferry late again."

    private fun openInWrite(title: String) {
        app.settle("the card $title") { app.hasMerged(hasText(title, substring = true) and hasClickAction()) }
        app.tap(hasText(title, substring = true) and hasClickAction())
        app.settle("the note") { app.has(hasContentDescription("More options")) }
        if (!app.has(hasContentDescription("Note text"))) app.write()
    }

    private fun seed(title: String, body: String): String {
        foldHome(compose.activity)
        return runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.notes.createNote(title = title, body = body)
        }
    }

    /** Whether [part] of the note is drawn: not folded to nothing, and on a line with height. */
    private fun drawn(v: LiveEditText, part: String): Boolean {
        val e = v.editableText
        val at = e.indexOf(part)
        check(at >= 0) { "\"$part\" isn't in the note" }
        val folded = e.getSpans(at, at + part.length, android.text.style.ReplacementSpan::class.java)
            .any { e.getSpanStart(it) <= at && e.getSpanEnd(it) >= at + part.length }
        val l = v.layout
        val line = l.getLineForOffset(at)
        return !folded && l.getLineBottom(line) > l.getLineTop(line)
    }

    @Test fun frontMatterIsOneQuietLineInWriteUntilOpenedAndSavesIntact() {
        val id = seed("Chapter one", front + words)
        openInWrite("Chapter one")
        val v = compose.liveEditor()
        app.settle("laid out") { v.layout != null }
        // No "status:" (or any other setting) shows as prose; the words do.
        for (part in listOf("status: Draft", "icon: book", "color: sage", "goal: 3000", "remind:")) assertFalse("$part is folded", drawn(v, part))
        assertTrue(drawn(v, "The quay at dawn"))
        // Every property is a chip in the header (the status, the mark, the goal, the reminder), so
        // the folded block takes no line at all: the words start the page.
        val l = v.layout
        assertEquals("no line before the words", 0, l.getLineTop(l.getLineForOffset(v.text.indexOf("The quay"))))
        assertTrue(app.has(androidx.compose.ui.test.hasTestTag("editor-status")) && app.has(androidx.compose.ui.test.hasTestTag("editor-goal")))
        assertEquals("the note's text is untouched", front + words, app.text())

        // Typing at the end goes into the words, and the save keeps the front matter as it was.
        app.cursorAt(app.text().length)
        app.type(" Rain by noon.")
        app.settle("saved") { runBlocking { app.data.notes.getNote(id)!!.body } == front + words + " Rain by noon." }

        // The caret in its `---` (an arrow up from the first line) opens the block raw, to edit.
        app.cursorAt(1)
        app.settle("opened") { drawn(v, "status: Draft") }
        assertTrue(drawn(v, "goal: 3000"))
        // Back in the words, it folds again.
        app.cursorAt(app.text().length)
        app.settle("folded again") { !drawn(v, "status: Draft") }
        assertEquals(front + words + " Rain by noon.", runBlocking { app.data.notes.getNote(id)!!.body })
    }

    @Test fun aPropertyTheHeaderDoesNotShowKeepsTheQuietLine() {
        seed("Chapter two", "---\nstatus: Draft\naliases: The crossing\n---\n" + words)
        openInWrite("Chapter two")
        val v = compose.liveEditor()
        app.settle("laid out") { v.layout != null }
        for (part in listOf("status: Draft", "aliases:")) assertFalse("$part is folded", drawn(v, part))
        // "aliases" has no chip: the quiet line says there is more, and a tap on it opens the block.
        val e = v.editableText
        val label = e.getSpans(0, e.length, android.text.style.ReplacementSpan::class.java)
            .firstOrNull { it.javaClass.simpleName == "FrontMatterSpan" }
        assertTrue("the quiet line is drawn", label != null)
        val l = v.layout
        assertTrue("the words sit under it", l.getLineTop(l.getLineForOffset(v.text.indexOf("The quay"))) > 0)
        compose.runOnUiThread { v.requestFocus() }
        app.cursorAt(1)
        app.settle("opened") { drawn(v, "aliases: The crossing") }
    }
}
