package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Favourites, the archive and smart folders through the real app: a card's Archive takes the note
 * out of the list and search (Undo brings it back), the Archive place holds it and Unarchive
 * returns it; a note archived from its own More leaves it, with Undo on the list; a star puts it in
 * Favourites; a smart folder made from the home finds what its rule says, is edited and deleted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class DepthPlacesThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private fun card(title: String) = hasText(title, substring = true) and hasClickAction()
    private fun cardShown(title: String) = app.hasMerged(card(title))
    private fun click(m: SemanticsMatcher, last: Boolean = false) {
        app.settle("something to click: $m") { app.hasMerged(m and hasClickAction()) }
        val all = compose.onAllNodes(m and hasClickAction())
        val n = all[if (last) all.fetchSemanticsNodes().size - 1 else 0]
        runCatching { n.performScrollTo() }
        n.performSemanticsAction(SemanticsActions.OnClick)
        app.idle(300)
    }
    /** A long press on the card as a finger finds it: the list scrolled to it first, then the first one on screen. */
    private fun hold(title: String) {
        val m = card(title)
        app.settle("the card $title") { app.hasMerged(m) }
        val list = if (app.has(hasTestTag("notes"))) "notes" else if (app.has(hasTestTag("place-notes"))) "place-notes" else null
        if (list != null) runCatching { compose.onAllNodes(hasTestTag(list))[0].performScrollToNode(m) }
        app.idle(200)
        val nodes = compose.onAllNodes(m)
        val n = (0 until nodes.fetchSemanticsNodes().size).firstOrNull { i -> runCatching { nodes[i].assertIsDisplayed() }.isSuccess } ?: 0
        nodes[n].performTouchInput { longClick() }
        app.idle(300)
    }
    /** On the notes list a long press chooses the note; the rarer actions are under the selection bar's More. */
    private fun chooseThen(title: String, row: String) {
        hold(title)
        app.settle("chosen") { app.has(hasContentDescription("More for the selected notes")) }
        click(hasContentDescription("More for the selected notes"))
        menuRow(row)
    }
    private fun menuRow(text: String) = click(hasText(text) and androidx.compose.ui.test.hasAnyAncestor(androidx.compose.ui.test.isPopup()), last = true)
    private fun note(id: String) = runBlocking { app.data.notes.getNote(id)!! }

    /** In the list itself a long press chooses notes; Add to favourites and Archive are under the selection bar's More. */
    @Test fun chosenNotesGoToFavouritesAndTheArchive() {
        foldHome(compose.activity)
        val (a, b) = runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.notes.createNote(title = "Harbour log", body = "calm") to app.data.notes.createNote(title = "Tide chart", body = "spring tides")
        }
        app.settle("the list") { cardShown("Harbour log") && cardShown("Tide chart") }
        chooseThen("Harbour log", "Add to favourites")
        app.settle("starred") { note(a).favorite && !note(b).favorite }
        chooseThen("Tide chart", "Archive")
        app.settle("archived, with Undo") { note(b).archived && app.shows("Archived 1 note") }
        click(hasText("Undo"))
        app.settle("back") { !note(b).archived }
    }

    @Test fun archiveWithUndoTheArchivePlaceAndFavourites() {
        val (keep, old) = runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.notes.createNote(title = "Ferry times", body = "the ferry leaves at noon") to app.data.notes.createNote(title = "Old ferry", body = "the ferry of last year")
        }
        // The newest note is on the first screen under the home (the other may be below the dock).
        app.settle("the list") { cardShown("Old ferry") }
        // Recently edited and Places start folded: open both, as a person would to use them.
        click(hasTestTag("home-recent"))
        click(hasTestTag("home-places"))
        // Archive from the home's card (its own menu), Undo from the snackbar.
        hold("Old ferry"); menuRow("Archive")
        app.settle("archived, with Undo") { note(old).archived && app.shows("Archived “Old ferry”") }
        click(hasText("Undo"))
        app.settle("back") { !note(old).archived }
        hold("Old ferry"); menuRow("Archive")
        app.settle("archived again") { note(old).archived }
        // Out of search, unless asked.
        app.tapDesc("Search notes")
        app.settle("the field") { app.has(hasSetTextAction()) }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("ferry")
        app.settle("search leaves it out") { app.hasMerged(card("Ferry times")) && !app.hasMerged(card("Old ferry")) }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("ferry is:archived")
        app.settle("is:archived finds it") { app.hasMerged(card("Old ferry")) && !app.hasMerged(card("Ferry times")) }
        app.tapDesc("Close search")
        // The Archive place, from the home; Unarchive brings it back.
        click(hasTestTag("place-archive"))
        app.settle("the archive") { app.shows("Archive") && cardShown("Old ferry") }
        hold("Old ferry"); menuRow("Unarchive")
        app.settle("unarchived") { !note(old).archived && app.shows("is back in your notes", sub = true) }
        app.back()
        // A star puts it in Favourites.
        app.settle("the list again") { cardShown("Ferry times") }
        hold("Ferry times"); menuRow("Add to favourites")
        app.settle("starred") { note(keep).favorite }
        click(hasTestTag("place-favourites"))
        app.settle("favourites") { app.shows("Favourites") && cardShown("Ferry times") && !cardShown("Old ferry") }
        app.back()
        // Archived from its own More: the note closes, the list offers Undo.
        app.settle("the list") { cardShown("Ferry times") }
        app.tap(card("Ferry times"))
        app.settle("the note") { app.has(hasContentDescription("More options")) }
        app.menu("Archive")
        app.settle("back on the list with Undo") { note(keep).archived && app.shows("Archived “Ferry times”") }
        click(hasText("Undo"))
        app.settle("brought back") { !note(keep).archived }
        assertTrue(note(keep).favorite)
    }

    @Test fun aSmartFolderFromTheHomeFindsItsNotesAndCanBeEditedAndDeleted() {
        runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.notes.createNote(title = "Chapter one", body = "---\nstatus: Draft\n---\nThe quay. #novel")
            app.data.notes.createNote(title = "Chapter two", body = "---\nstatus: Done\n---\nThe crossing. #novel")
            app.data.notes.createNote(title = "Shopping", body = "---\nstatus: Draft\n---\nRope and tar.")
        }
        // Places starts folded: open it.
        app.settle("the home") { app.has(hasTestTag("home-places")) }
        click(hasTestTag("home-places"))
        app.settle("the places") { app.has(hasTestTag("place-new-smart")) }
        click(hasTestTag("place-new-smart"))
        app.settle("the editor") { app.has(hasTestTag("smart-name")) }
        compose.onAllNodes(hasTestTag("smart-name") and hasSetTextAction())[0].performTextReplacement("Novel drafts")
        click(hasText("#novel"))
        click(hasText("Draft"))
        app.settle("the count") { app.shows("Finds 1 note now") }
        click(hasText("Save"))
        app.settle("its place") { app.shows("Novel drafts") && cardShown("Chapter one") && !cardShown("Chapter two") && !cardShown("Shopping") }
        val f = app.data.smartFolders.folders.value.single()
        assertEquals("#novel status:Draft", f.query)
        // Edit: Done as well.
        app.tapDesc("Smart folder options")
        menuRow("Edit smart folder…")
        app.settle("the editor again") { app.has(hasTestTag("smart-editor")) }
        click(hasText("Done"))
        app.settle("two now") { app.shows("Finds 2 notes now") }
        click(hasText("Save"))
        app.settle("both chapters") { cardShown("Chapter one") && cardShown("Chapter two") && !cardShown("Shopping") }
        // Delete: gone from the home, with Undo there.
        app.tapDesc("Smart folder options")
        menuRow("Delete smart folder")
        app.settle("deleted, back home") { app.data.smartFolders.folders.value.isEmpty() && app.has(hasTestTag("place-new-smart")) }
        app.settle("the undo") { app.shows("Deleted the smart folder “Novel drafts”") }
        click(hasText("Undo"))
        app.settle("restored") { app.data.smartFolders.folders.value.size == 1 && app.has(hasTestTag("place-smart-${f.id}")) }
        assertFalse(app.data.smartFolders.folders.value.isEmpty())
        assertNull(null)
    }
}
