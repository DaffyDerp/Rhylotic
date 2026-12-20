package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.daffyderp.rhylotic.core.datastore.FolderViewStore
import com.daffyderp.rhylotic.core.model.NoteSort
import com.daffyderp.rhylotic.core.model.NoteView
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FEATURES.md, Notes list → Sort and View: last edited, date created, title, word count and (in a
 * manuscript's folders) its own order; list, compact and cards (with pictures); each remembered for
 * its folder. Through the real app and database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class SortAndViewThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    private fun order(vararg titles: String) = titles.filter { app.has(hasText(it)) }
        .sortedWith(compareBy({ t -> compose.onAllNodes(hasText(t), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.top }, { t -> compose.onAllNodes(hasText(t), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.left }))
    private fun tappable(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
    private fun ids() = app.db { app.data.notes.activeNotes.first() }.associate { it.title to it.id }

    /** Each folder keeps its own sort and view; All notes keeps the app's; the choices survive in the store. */
    @Test fun sortAndViewAreRememberedPerFolder() {
        app.start {
            val a = data.notes.createFolder("Almanac", null)
            val b = data.notes.createFolder("Book", null)
            data.notes.createNote(folderId = a, title = "Zinnias", body = "z", now = 3_000)
            data.notes.createNote(folderId = a, title = "Asters", body = "a", now = 1_000)
            data.notes.createNote(folderId = b, title = "Short", body = "One two.", now = 3_000)
            data.notes.createNote(folderId = b, title = "Long", body = "One two three four five six seven\neight nine ten.", now = 1_000)
            data.notes.createNote(folderId = b, title = "Middle", body = "One two three four.", now = 2_000)
            data.notes.createNote(title = "Loose leaf", body = "x")
            data.settings.setSort(NoteSort.UPDATED) // the app's setting outlives a test in this process
        }
        app.settle("the folders") { app.shows("Almanac") && app.shows("Loose leaf") }

        app.tapText("Almanac")
        app.settle("in Almanac") { app.shows("Zinnias") && app.shows("Asters") }
        assertEquals(listOf("Zinnias", "Asters"), order("Zinnias", "Asters"))
        app.settle("the sort control") { tappable("Last edited") }
        app.tapText("Last edited")
        app.choose("Title")
        app.settle("by title") { order("Zinnias", "Asters") == listOf("Asters", "Zinnias") }
        app.tap(hasTestTag("view-pick"))
        app.choose("Compact")
        app.settle("compact rows") { app.has(hasTestTag("compact-${ids()["Asters"]}")) }
        assertFalse("no manuscript order outside a manuscript", run { app.tapText("Title"); app.idle(300); app.shows("Manuscript order") })
        app.choose("Title")

        app.tapDesc("Up one folder")
        app.settle("Book") { tappable("Book") }
        app.tapText("Book")
        app.settle("in Book, as the app's default") { app.shows("Short") && tappable("Last edited") && app.has(hasText("List")) }
        app.tapText("Last edited")
        app.choose("Word count")
        app.settle("longest first") { order("Short", "Long", "Middle") == listOf("Long", "Middle", "Short") }
        app.tap(hasTestTag("view-pick"))
        app.choose("Cards")
        app.settle("cards") { app.has(hasTestTag("tile-${ids()["Long"]}")) }

        // Back to Almanac: Title and Compact, as left; the top level: Last edited and List, untouched.
        app.tapDesc("Up one folder")
        app.settle("top") { app.shows("Loose leaf") && app.shows("Last edited") && app.has(hasText("List")) && tappable("Almanac") }
        app.tapText("Almanac")
        app.settle("Almanac as left") { app.shows("Title") && app.has(hasTestTag("compact-${ids()["Asters"]}")) && order("Zinnias", "Asters") == listOf("Asters", "Zinnias") }

        val folders = app.db { app.data.notes.folderList.first() }.associate { it.name to it.id }
        val kept = app.db { app.data.folderViews.all.first() }
        assertEquals(NoteSort.TITLE, kept[folders["Almanac"]]?.sort)
        assertEquals(NoteView.COMPACT, kept[folders["Almanac"]]?.view)
        assertEquals(NoteSort.WORDS, kept[folders["Book"]]?.sort)
        assertEquals(NoteView.CARDS, kept[folders["Book"]]?.view)
        assertEquals(null, kept[FolderViewStore.ALL])
        assertEquals(NoteSort.UPDATED, app.db { app.data.settings.settings.first().sort })
    }

    /** Cards show the note's cover picture (or its first picture); a note without one shows its opening words. */
    @Test fun cardsShowPictures() {
        val png = java.util.zip.ZipFile("../tools/e2e/fixtures/obsidian-vault.zip").use { z -> z.getInputStream(z.getEntry("Garden vault/attachments/ferry sign.png")).readBytes() }
        app.start {
            val gallery = data.notes.createFolder("Gallery", null)
            data.attachments.put("pic1", "ferry sign.png", "image/png", 1_766_000_000_000, png)
            data.notes.createNote(folderId = gallery, title = "Ferry", body = "---\ncover: att:pic1\n---\nTimes on the sign.")
            data.notes.createNote(folderId = gallery, title = "Inline", body = "Words first.\n\n![](att:pic1)")
            data.notes.createNote(folderId = gallery, title = "Plain", body = "Only words here.")
            data.folderViews.setView(gallery, NoteView.CARDS)
        }
        app.settle("the folder") { tappable("Gallery") }
        app.tapText("Gallery")
        val ids = ids()
        app.settle("pictures on the two that have one") { app.has(hasTestTag("tile-picture-${ids["Ferry"]}")) && app.has(hasTestTag("tile-picture-${ids["Inline"]}")) }
        assertFalse(app.has(hasTestTag("tile-picture-${ids["Plain"]}")))
        assertTrue("the plain card shows its words", app.shows("Only words here."))
        // A card is a note like any other: a tap opens it, a long press chooses it.
        app.longPress(hasTestTag("tile-${ids["Plain"]}"))
        app.settle("chosen") { app.shows("1 selected") }
        app.tap(hasTestTag("tile-${ids["Ferry"]}"))
        app.settle("two chosen") { app.shows("2 selected") }
        app.tapDesc("Leave selection")
        app.tap(hasTestTag("tile-${ids["Plain"]}"))
        app.settle("opened") { app.described("More options") && app.shows("Only words here.") }
    }

    /** In a manuscript's chapter folder the list can follow the binder's order; elsewhere that order isn't offered. */
    @Test fun manuscriptOrderInAChapter() {
        app.start {
            val book = data.notes.createFolder("The Crossing", null)
            val ch = data.notes.createFolder("Departure", book)
            val a = data.notes.createNote(folderId = ch, title = "Gangway", body = "a", now = 1_000)
            val b = data.notes.createNote(folderId = ch, title = "Anchor", body = "b", now = 2_000)
            val c = data.notes.createNote(folderId = ch, title = "Horn", body = "c", now = 3_000)
            data.manuscripts.make(book)
            data.manuscripts.savePlan(book, data.manuscripts.plan(book)!!.copy(scenes = mapOf(ch to listOf(c, a, b))))
            data.settings.setSort(NoteSort.UPDATED)
        }
        app.settle("the book") { tappable("The Crossing") }
        app.tapText("The Crossing")
        app.settle("its chapter") { tappable("Departure") }
        app.tapText("Departure")
        app.settle("the chapter") { app.shows("Gangway") && app.shows("Horn") && tappable("Last edited") }
        app.tapText("Last edited")
        app.choose("Manuscript order")
        app.settle("the binder's order") { order("Gangway", "Anchor", "Horn") == listOf("Horn", "Gangway", "Anchor") }
        // Moving a scene in the binder moves it here too.
        val book = app.db { app.data.notes.folderList.first() }.single { it.name == "The Crossing" }.id
        val ch = app.db { app.data.notes.folderList.first() }.single { it.name == "Departure" }.id
        app.db { app.data.manuscripts.moveScene(book, ch, ids()["Anchor"]!!, 0) }
        app.settle("follows the binder") { order("Gangway", "Anchor", "Horn") == listOf("Anchor", "Horn", "Gangway") }
        assertTrue(app.has(hasText("Manuscript order") and hasClickAction()) || app.shows("Manuscript order"))
    }
}
