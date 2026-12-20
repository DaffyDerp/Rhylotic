package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.model.NoteSort
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FEATURES.md, Notes list: every control on the list driven through the real app (MainActivity,
 * the real database), the way a person uses it. Each test names the rows of FEATURES.md it backs.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class NotesListThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    /**
     * Folders: open one (its heading and Up one folder), its subfolders as chips, a new note made
     * inside is filed there, Up, and Delete from a long press (its contents move up). The New
     * folder and Rename prompts are dialogs with a text field, which never settle under Robolectric
     * (any dialog with a field, even a bare one); they are left to the device flow 04-organise.
     */
    @Test fun foldersAndSubfolders() {
        app.start {
            data.notes.createNote(title = "Harbour notes", body = "Boats.")
            val letters = data.notes.createFolder("Letters", null)
            data.notes.createFolder("1920s", letters)
        }
        app.settle("the list") { app.shows("Harbour notes") && app.shows("Letters") }
        val letters = app.db { app.data.notes.folderList.first() }.single { it.name == "Letters" }

        app.tapText("Letters")
        app.settle("inside Letters") { app.described("Up one folder") && app.shows("1920s") && app.shows("No notes in this folder yet.") }
        // New note from the dock, inside the folder: filed there.
        app.tapDesc("New note")
        app.settle("a new note") { app.described("Note text") }
        app.settle("made in Letters") { app.db { app.data.notes.activeNotes.first() }.any { it.folderId == letters.id } }
        app.tapDesc("Back to notes")
        app.settle("back in Letters") { app.described("Up one folder") }
        app.tapText("1920s")
        app.settle("in the subfolder") { app.shows("No notes in this folder yet.") }
        app.tapDesc("Up one folder")
        app.settle("in Letters again") { app.shows("1920s") }
        app.tapDesc("Up one folder")
        app.settle("back at the top") { !app.described("Up one folder") && app.shows("Harbour notes") }

        // Long press: Rename is offered; Delete keeps its contents (the subfolder moves up).
        app.longPressText("Letters")
        app.settle("folder options") { app.shows("Rename") && app.shows("Delete folder (keeps its notes)") }
        app.choose("Delete folder (keeps its notes)")
        app.settle("deleted") { app.db { app.data.notes.folderList.first() }.none { it.name == "Letters" } }
        assertNull(app.db { app.data.notes.folderList.first() }.single { it.name == "1920s" }.parentId)
        assertTrue("its note moved up", app.db { app.data.notes.activeNotes.first() }.all { it.folderId == null })
    }

    /** A note's long-press menu: Pin to top, Unpin, Duplicate, Move to folder…, Move to trash and its Undo. */
    @Test fun aNotesMenu() {
        app.start {
            data.notes.createFolder("Drafts", null)
            data.notes.createNote(title = "The quay", body = "Empty at dawn.")
        }
        val id = app.db { app.data.notes.activeNotes.first() }.single().id
        app.settle("the note") { app.shows("The quay") }

        app.longPressText("The quay")
        app.choose("Pin to top")
        app.settle("pinned") { app.db { app.data.notes.getNote(id)!!.pinned } }
        app.settle("the ribbon") { app.described("Pinned") }
        app.longPressText("The quay")
        app.choose("Unpin")
        app.settle("unpinned") { !app.db { app.data.notes.getNote(id)!!.pinned } }

        app.longPressText("The quay")
        app.choose("Duplicate")
        app.settle("a copy") { app.db { app.data.notes.activeNotes.first() }.size == 2 }

        app.longPressText("The quay")
        app.choose("Move to folder…")
        app.choose("Drafts")
        val drafts = app.db { app.data.notes.folderList.first() }.single().id
        app.settle("moved") { app.db { app.data.notes.activeNotes.first() }.any { it.folderId == drafts } }

        // The copy left at the top goes to the trash, and Undo brings it back.
        app.settle("one note left at the top") { compose.onAllNodes(hasText("The quay", substring = true) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().size == 1 }
        app.longPress(hasText("The quay", substring = true) and androidx.compose.ui.test.hasClickAction())
        app.choose("Move to trash")
        app.settle("trashed, with Undo offered") { app.shows("Undo") && app.db { app.data.notes.trashedNotes.first() }.size == 1 }
        app.tapText("Undo")
        app.settle("restored") { app.db { app.data.notes.trashedNotes.first() }.isEmpty() }
    }

    /** Select from the menu, then the selection dock: Pin, Move and Trash act on every chosen note (Tag asks in a dialog: device flow). */
    @Test fun choosingSeveralNotes() {
        app.start {
            data.notes.createFolder("Archive", null)
            data.notes.createNote(title = "Alpha", body = "One.")
            data.notes.createNote(title = "Beta", body = "Two.")
            data.notes.createNote(title = "Gamma", body = "Three.")
        }
        app.settle("the notes") { app.shows("Gamma") }
        fun selectAlphaAndBeta() {
            app.longPressText("Alpha")
            app.choose("Select")
            app.settle("selection mode") { app.shows("1 selected") }
            app.tapText("Beta")
            app.settle("two chosen") { app.shows("2 selected") }
        }
        fun ids(vararg t: String) = app.db { app.data.notes.activeNotes.first() }.filter { it.title in t }

        selectAlphaAndBeta()
        app.tap(hasText("Pin"))
        app.settle("both pinned") { ids("Alpha", "Beta").all { it.pinned } }
        assertTrue("Gamma untouched", ids("Gamma").none { it.pinned })

        selectAlphaAndBeta()
        app.tap(hasText("Move"))
        app.choose("Archive")
        val archive = app.db { app.data.notes.folderList.first() }.single().id
        app.settle("both moved") { ids("Alpha", "Beta").all { it.folderId == archive } }

        // Into the folder to choose them again, and trash them, with Undo.
        app.tapText("Archive")
        app.settle("in Archive") { app.shows("Alpha") && app.shows("Beta") }
        selectAlphaAndBeta()
        app.tap(hasText("Trash"))
        app.settle("both trashed") { app.db { app.data.notes.trashedNotes.first() }.size == 2 && app.shows("Undo") }
        app.tapText("Undo")
        app.settle("both back") { app.db { app.data.notes.trashedNotes.first() }.isEmpty() }
    }

    /** Sort: the control above the list offers the three orders and the list follows the choice. */
    @Test fun sortingTheList() {
        app.start {
            data.notes.createNote(title = "Zebra crossing", body = "z", now = 3_000)
            data.notes.createNote(title = "Apple harvest", body = "a", now = 1_000)
            data.notes.createNote(title = "Mill race", body = "m", now = 2_000)
        }
        app.settle("the notes") { app.shows("Mill race") }
        fun order() = listOf("Zebra crossing", "Apple harvest", "Mill race").sortedBy { t -> compose.onAllNodes(hasText(t)).fetchSemanticsNodes().first().boundsInRoot.top }
        assertEquals(listOf("Zebra crossing", "Mill race", "Apple harvest"), order())
        app.tapText("Last edited")
        app.choose("Title")
        app.settle("sorted by title") { app.db { app.data.settings.settings.first().sort } == NoteSort.TITLE && order().first() == "Apple harvest" }
        assertEquals(listOf("Apple harvest", "Mill race", "Zebra crossing"), order())
        app.tapText("Title")
        app.choose("Date created")
        app.settle("sorted by created") { app.db { app.data.settings.settings.first().sort } == NoteSort.CREATED && order().first() == "Zebra crossing" }
    }

    /** Search: open, type with an operator (a removable chip), Save search, the saved row, recent searches, tips. */
    @Test fun searchingAndSavedSearches() {
        app.start {
            data.notes.createNote(title = "Night ferry", body = "The ferry crossed in fog. #voyage")
            data.notes.createNote(title = "Storm ferry", body = "The ferry turned back in the storm.")
            data.notes.createNote(title = "Orchard", body = "Apples.")
        }
        app.settle("the notes") { app.shows("Orchard") }
        app.tapDesc("Search notes")
        app.settle("the field") { app.shows("Search every note") }
        app.type("ferry -storm")
        app.settle("the operator chip and one result") { app.shows("Night ferry") && !app.shows("Storm ferry") && !app.shows("Orchard") }
        app.tapText("Save search")
        app.settle("saved") { app.db { app.data.settings.savedSearches.first() } == listOf("ferry -storm") && app.shows("Saved") }
        // Opening a result remembers the search as a recent one.
        app.tapText("Night ferry")
        app.settle("the note opened with its word found") { app.described("Note text") && app.described("Find in note") }
        app.back() // closes find
        app.settle("find closed") { !app.described("Find in note") }
        app.back()
        app.settle("back on the list") { app.described("Close search") || app.described("Search notes") }
        if (app.described("Close search")) app.tapDesc("Close search")
        app.tapDesc("Search notes")
        app.settle("saved and recent searches under the empty field") { app.shows("SAVED") && app.shows("RECENT") }
        app.tap(hasText("ferry -storm") and androidx.compose.ui.test.hasClickAction())
        app.settle("the saved search runs") { app.shows("Night ferry") && !app.shows("Orchard") }
        // The tips: each line runs its search.
        app.type("")
        app.settle("the empty field's extras") { app.shows("Search tips") }
        app.choose("Search tips")
        app.settle("the tips") { app.shows("#novel") }
        app.tapDesc("Remove saved search ferry -storm")
        app.settle("unsaved") { app.db { app.data.settings.savedSearches.first() }.isEmpty() }
        app.choose("Clear")
        app.settle("recent cleared") { !app.shows("RECENT") }
    }

    /** More → Filter by tag…, the tag sheet, Show all notes; More → Trash. */
    @Test fun tagsAndTheMoreMenu() {
        app.start {
            data.notes.createNote(title = "Lighthouse", body = "Keeper's log. #coast")
            data.notes.createNote(title = "Cliffs", body = "Chalk. #coast")
            data.notes.createNote(title = "Market", body = "Fish.")
        }
        app.settle("the notes") { app.shows("Market") }
        app.tapDesc("More")
        app.choose("Filter by tag…")
        app.choose("coast")
        app.settle("filtered") { app.shows("#coast") && app.shows("Lighthouse") && !app.shows("Market") }
        app.tapDesc("Show all notes")
        app.settle("all again") { app.shows("Market") }

        app.tapDesc("More")
        app.choose("Trash")
        app.settle("the trash") { app.shows("Trash") && app.described("Back") }
    }

    /** A folder's chips: Make a collection (a starter sheet) and Make a manuscript, then Open as … from the folder. */
    @Test fun aFolderBecomesACollectionOrAManuscript() {
        app.start {
            val books = data.notes.createFolder("Books", null)
            data.notes.createNote(folderId = books, title = "Middlemarch", body = "")
            data.notes.createFolder("Novel", null)
        }
        app.settle("the folders") { app.shows("Books") && app.shows("Novel") }
        app.tapText("Books")
        app.settle("in Books") { app.shows("Make a collection") }
        app.tapText("Make a collection")
        app.settle("the starters") { app.shows("Make “Books” a collection") }
        val first = compose.onAllNodes(androidx.compose.ui.test.hasClickAction() and SemanticsMatcherOnLabel.startsWith("Use ")).fetchSemanticsNodes()
        assertTrue("starters offered", first.isNotEmpty())
        compose.onAllNodes(androidx.compose.ui.test.hasClickAction() and SemanticsMatcherOnLabel.startsWith("Use "))[0].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        app.settle("the collection opens") { app.described("Collection options") }
        val books = app.db { app.data.notes.folderList.first() }.single { it.name == "Books" }.id
        assertNotNull(app.db { app.data.collections.collectionOf(books).first() })
        app.back()
        app.settle("back in Books") { app.shows("Open as", substring = true) }

        app.tapDesc("Up one folder")
        app.settle("top") { app.shows("Novel") }
        app.tapText("Novel")
        app.settle("in Novel") { app.shows("Make a manuscript") }
        app.tapText("Make a manuscript")
        app.settle("the manuscript opens") { app.described("Compile") }
        app.back()
        app.settle("back in Novel, which now opens as a manuscript") { app.shows("Open as manuscript") }
    }
}

/** Matches a node whose click action's label starts with some words ("Use Reading list"). */
internal object SemanticsMatcherOnLabel {
    fun startsWith(prefix: String) = androidx.compose.ui.test.SemanticsMatcher("click label starts with $prefix") { n ->
        n.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label?.startsWith(prefix) == true
    }
}
