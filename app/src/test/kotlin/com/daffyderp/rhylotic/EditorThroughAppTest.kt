package com.daffyderp.rhylotic

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.data.TemplatesRepository
import com.daffyderp.rhylotic.core.model.WordGoal
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * FEATURES.md, the editor: Write and Read, the format toolbar, Undo and Redo, every row of the More
 * menu, the tag row, links, backlinks and mentions, driven through the real app (MainActivity and
 * its database) on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class EditorThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    private fun newNote() {
        app.tapDesc("New note")
        app.settle("a new note in Write") { app.described("Note text") && app.described("Bold") }
    }

    private fun open(title: String) {
        app.settle("$title in the list") { app.shows(title) }
        app.tapText(title)
        app.settle("$title open") { app.described("More options") && (app.has(hasTestTag("read-page")) || app.described("Note text")) }
    }

    private fun write() {
        if (app.described("Note text")) return
        app.tap(hasText("Write"))
        app.settle("Write") { app.described("Note text") }
    }

    /** More options, then [item] in its sheet; the sheet goes down before the row acts. */
    private fun menu(item: String) {
        app.tapDesc("More options")
        app.choose(item)
        app.settle("the sheet gone") { !app.has(hasTestTag("note-actions")) }
    }

    private fun menuOffers(item: String): Boolean {
        app.tapDesc("More options")
        app.settle("the sheet") { app.has(hasTestTag("note-actions")) }
        val offered = app.shows(item)
        app.closeSheet()
        app.settle("the sheet closed") { !app.has(hasTestTag("note-actions")) }
        return offered
    }

    private fun selectAll() { val v = compose.liveEditor(); compose.runOnUiThread { v.requestFocus(); v.setDocSelection(0, v.docLength) }; app.idle() }
    private fun caretAt(i: Int) { val v = compose.liveEditor(); compose.runOnUiThread { v.requestFocus(); v.setDocSelection(i) }; app.idle() }
    private fun fresh(text: String) { compose.clearNote(); compose.typeInNote(text); app.idle(100) }

    /** Each button of the format toolbar does what its name says to the words under the cursor. */
    @Test fun theFormatToolbar() {
        app.start()
        newNote()
        fun after(label: String, text: String, select: Boolean = true): String {
            fresh(text); if (select) selectAll() else caretAt(text.length)
            app.tapDesc(label)
            app.idle(100)
            return compose.noteText()
        }
        assertEquals("**Tide**", after("Bold", "Tide"))
        assertEquals("_Tide_", after("Italic", "Tide"))
        assertEquals("# Tide", after("Heading 1", "Tide", select = false))
        assertEquals("## Tide", after("Heading 2", "Tide", select = false))
        assertEquals("- Tide", after("Bulleted list", "Tide", select = false))
        assertEquals("- [ ] Tide", after("Checklist", "Tide", select = false))
        assertEquals("[[Tide]]", after("Link to a note", "Tide"))
        assertEquals("Tide #", after("Tag", "Tide ", select = false))
    }

    /** Undo and Redo in the bar, the Write/Read switch, and Read's empty page leading back to Write. */
    @Test fun undoRedoAndTheTwoViews() {
        app.start()
        newNote()
        compose.typeInNote("The tide turned")
        app.idle(1_500)
        app.tapDesc("Undo")
        app.settle("undone") { compose.noteText() != "The tide turned" }
        val undone = compose.noteText()
        app.tapDesc("Redo")
        app.settle("redone") { compose.noteText() == "The tide turned" }
        assertTrue("undo took something out", undone.length < "The tide turned".length)

        app.tap(hasText("Read"))
        app.settle("Read") { app.has(hasTestTag("read-page")) && app.shows("The tide turned") }
        app.tap(hasText("Write"))
        app.settle("Write again") { app.described("Note text") }

        // An empty note in Read says how to begin, and the line itself begins.
        compose.clearNote(); app.idle(1_000)
        app.tap(hasText("Read"))
        app.settle("Read of an empty note") { app.has(hasTestTag("read-page")) }
        assertTrue("the empty page names a control that exists", app.shows("Nothing written yet. Tap here or Write to start."))
        app.tapText("Nothing written yet. Tap here or Write to start.")
        app.settle("Write") { app.described("Note text") }
    }

    /** The menu's writing tools: Find and replace, Outline, Word goal…, Focus mode, Typewriter scrolling, Full screen, Version history; the format bar's Table. */
    @Test fun theMenusWritingTools() {
        app.start { data.notes.createNote(title = "Crossing", body = "# One\n\nThe ferry left late.\n\n# Two\n\nThe island was dark.") }
        open("Crossing")
        val prefs = compose.activity.getSharedPreferences("reading", Context.MODE_PRIVATE)

        menu("Find and replace")
        app.settle("find with its replacement, in Write") { app.has(hasTestTag("find-field")) && app.has(hasTestTag("find-replace-field")) && app.described("Note text") }
        compose.onNodeWithTagSafe("find-field").performTextReplacement("ferry")
        compose.onNodeWithTagSafe("find-replace-field").performTextReplacement("boat")
        app.settle("a match") { app.shows("1 of 1") }
        app.tapText("Replace all")
        app.settle("replaced") { compose.noteText().contains("The boat left late.") }
        app.tapDesc("Close find")
        app.settle("find closed") { !app.has(hasTestTag("find-field")) }

        menu("Outline")
        app.settle("the outline") { app.has(hasTestTag("outline-row-0")) && app.has(hasTestTag("outline-row-1")) }
        compose.onAllNodes(hasTestTag("outline-row-1"))[0].performSemanticsAction(SemanticsActions.OnClick)
        app.settle("jumped to Two") { !app.has(hasTestTag("outline-row-0")) }
        assertTrue("the cursor is at Two", compose.liveEditor().docSelectionStart == compose.noteText().indexOf("# Two"))

        menu("Word goal…")
        app.settle("the goal slip") { app.has(hasTestTag("goal-slip")) }
        compose.onAllNodes(hasContentDescription("Words to write"))[0].performTextReplacement("500")
        app.tapText("Set goal")
        app.settle("the goal written and shown") { WordGoal.goal(compose.noteText()) == 500 && app.has(androidx.compose.ui.test.hasContentDescription("of 500 words", substring = true)) }

        menu("Focus mode")
        app.settle("focus on") { prefs.getBoolean("focus", false) }
        menu("Typewriter scrolling")
        app.settle("typewriter on") { prefs.getBoolean("typewriter", false) }
        menu("Focus mode"); menu("Typewriter scrolling")
        app.settle("both off") { !prefs.getBoolean("focus", true) && !prefs.getBoolean("typewriter", true) }

        menu("Full screen")
        app.settle("bars gone") { !app.described("More options") && !app.described("Bold") }
        app.back()
        app.settle("bars back") { app.described("More options") && app.described("Bold") }

        menu("Version history")
        app.settle("history") { app.shows("Version history") && app.shows("Restore", substring = true).not() || app.shows("Version history") }
        app.closeSheet()
        app.settle("history closed") { !app.has(hasText("Version history") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)) }

        caretAt(compose.noteText().length)
        // Insert table lives on the format bar and in Insert (More options keeps only Edit table). Its
        // click action, not a scroll to it: scrolling the bar here never settles under Robolectric.
        compose.onAllNodes(hasContentDescription("Table") and androidx.compose.ui.test.hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle()
        app.settle("the table editor") { app.shows("Tap a cell to type in it.", substring = true) }
        app.tapText("Cancel")
        app.settle("closed, the note untouched") { !app.shows("Tap a cell to type in it.", substring = true) && !compose.noteText().contains("|") }
    }

    /** The note's housekeeping rows: Copy link to this paragraph, Pin and Unpin, Show in Web, Save as template, Move to trash. */
    @Test fun theMenusNoteRows() {
        app.start { data.notes.createNote(title = "Crossing", body = "The ferry left late.\n\nThe island was dark.") }
        val id = app.db { app.data.notes.activeNotes.first() }.single().id
        open("Crossing")
        write()

        caretAt(3)
        menu("Copy link to this paragraph")
        app.settle("an id on the paragraph") { Regex("""late\. \^[a-z0-9]+""").containsMatchIn(compose.noteText()) }
        val clip = (compose.activity.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue("the link is on the clipboard: $clip", clip.matches(Regex("""\[\[Crossing#\^[a-z0-9]+]]""")))

        // Pin along the sheet's top, then Unpin (the same button, its words flipped).
        menu("Pin")
        app.settle("pinned") { app.db { app.data.notes.getNote(id)!!.pinned } }
        menu("Unpin")
        app.settle("unpinned") { !app.db { app.data.notes.getNote(id)!!.pinned } }

        menu("Show in Web")
        app.settle("the Web, around this note") { app.described("Back") && (app.shows("This note has no links yet", substring = true) || app.shows("No links yet")) }
        app.back()
        app.settle("back in the note") { app.described("More options") }

        // Last, as it leaves this note: the template it opens is a new note in Write, which (like a new
        // collection item) doesn't settle under Robolectric once left.
        menu("Save as template")
        app.settle("the template opens") { app.db { app.data.notes.activeNotes.first() }.any { it.folderId == TemplatesRepository.FOLDER_ID } }
        app.settle("in the template's editor") { app.described("More options") }
    }

    /** Move to trash: the note goes to the trash and the list comes back. */
    @Test fun moveToTrashFromTheMenu() {
        app.start { data.notes.createNote(title = "Crossing", body = "The ferry left late.") }
        val id = app.db { app.data.notes.activeNotes.first() }.single().id
        open("Crossing")
        menu("Move to trash")
        app.settle("trashed and back on the list") { app.db { app.data.notes.getNote(id)!!.trashedAt } != null && app.has(hasTestTag("places-dock")) }
    }

    /** Comment on selection (the slip), then Comments (1) and Resolve from its sheet. */
    @Test fun comments() {
        app.start { data.notes.createNote(title = "Crossing", body = "The ferry left late.") }
        val id = app.db { app.data.notes.activeNotes.first() }.single().id
        open("Crossing")
        write()
        val v = compose.liveEditor()
        compose.runOnUiThread { v.requestFocus(); v.setDocSelection(4, 9) }
        app.idle()
        menu("Comment on selection")
        app.settle("the comment slip") { app.described("Your note in the margin") }
        compose.onAllNodes(hasContentDescription("Your note in the margin"))[0].performTextReplacement("Which ferry?")
        app.tapText("Save")
        app.settle("saved") { app.db { app.data.comments.observe(id).first() }.singleOrNull()?.quote == "ferry" }
        menu("Comments (1)")
        app.settle("the sheet") { app.shows("Which ferry?") }
        // At this width the comment's actions are written out (a narrow screen folds them into "Comment actions").
        app.choose("Resolve")
        app.settle("resolved") { app.db { app.data.comments.observe(id).first() }.single().resolvedAt != null }
    }

    /**
     * Rows that would do nothing aren't offered: Comment on selection with no word at the cursor,
     * and Copy link to this paragraph with the cursor on no paragraph (both used to be dead taps).
     */
    @Test fun noDeadRowsInTheMenu() {
        app.start { data.notes.createNote(title = "Crossing", body = "") }
        open("Crossing")
        write()
        assertFalse("nothing to comment on in an empty note", menuOffers("Comment on selection"))
        assertFalse("no paragraph to link to in an empty note", menuOffers("Copy link to this paragraph"))
        compose.typeInNote("Tide")
        app.idle(200)
        assertTrue(menuOffers("Comment on selection"))
        assertTrue(menuOffers("Copy link to this paragraph"))
    }

    /** Read: Drop cap in Read; a [[link]] opens its note; Linked from and Mentioned in (with Link) under the text; a tag chip comes off with a tap. */
    @Test fun readLinksBacklinksMentionsAndTags() {
        app.start {
            data.notes.createNote(title = "Harbour", body = "Boats rest here. See [[Lighthouse]].").let { h -> data.notes.save(data.notes.getNote(h)!!.copy(tags = listOf("coast"))) }
            data.notes.createNote(title = "Lighthouse", body = "The keeper lit the lamp at dusk.")
            data.notes.createNote(title = "Gulls", body = "Gulls wheel over the Lighthouse at dawn.")
        }
        val prefs = compose.activity.getSharedPreferences("reading", Context.MODE_PRIVATE)
        open("Lighthouse")
        app.settle("linked from and mentioned in") { app.shows("LINKED FROM") && app.shows("MENTIONED IN", substring = true) }
        val dropCap = prefs.getBoolean("dropCap", true)
        menu("Drop cap in Read")
        app.settle("drop cap switched") { prefs.getBoolean("dropCap", true) != dropCap }

        app.tap(hasText("Link") and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
        app.settle("the mention linked") { app.db { app.data.notes.activeNotes.first() }.single { it.title == "Gulls" }.body.contains("[[Lighthouse]]") }

        // Gulls now links here: it moves up into Linked from, and the mentions go.
        app.settle("the list of links settled") { !app.shows("MENTIONED IN", substring = true) && compose.onAllNodes(hasText("Gulls")).fetchSemanticsNodes().isNotEmpty() }
        app.idle(500)
        app.tapText("Harbour")
        app.settle("Harbour open") { app.shows("Boats rest here.", substring = true) }
        val harbour = app.db { app.data.notes.activeNotes.first() }.single { it.title == "Harbour" }.id
        app.settle("the tag chip") { app.described("Tag coast. Double-tap to remove.") }
        app.tap(hasText("#coast"))
        app.settle("tag removed") { app.db { app.data.notes.getNote(harbour)!!.tags }.isEmpty() }
        // A finger on the link's word in the paragraph.
        val para = compose.onAllNodes(hasText("Boats rest here. See Lighthouse.", substring = true))[0]
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        para.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        val word = layouts[0].getBoundingBox(layouts[0].layoutInput.text.text.indexOf("Lighthouse") + 3)
        para.performTouchInput { click(word.center) }
        app.idle(); app.idle(400)
        app.settle("the link opened its note") { app.shows("The keeper lit the lamp at dusk.", substring = true) }
    }

    /** Add cover picture asks the system photo picker. */
    @Test fun coverPictureAsksThePicker() {
        app.start { data.notes.createNote(title = "Crossing", body = "The ferry left late.") }
        open("Crossing")
        menu("Add cover picture")
        val started = shadowOf(compose.activity).nextStartedActivityForResult
        assertTrue("the photo picker was asked: ${started?.intent}", started != null)
    }
}

private fun androidx.compose.ui.test.junit4.ComposeTestRule.onNodeWithTagSafe(tag: String) = onAllNodes(hasTestTag(tag))[0]
