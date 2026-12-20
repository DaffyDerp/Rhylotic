package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FEATURES.md, Undo for destructive actions: deleting a folder, moving a folder, moving a note,
 * trashing a note from its page, clearing recent searches and removing a saved search all offer
 * Undo on the slip, and Undo puts things back. Through the real app and database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class UndoThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    private fun folders() = app.db { app.data.notes.folderList.first() }
    /** On screen as a finger finds it (the merged tree, where a chip's words carry its click). */
    private fun tappable(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    /** Delete folder: its note and subfolder move up; Undo brings the folder back (same id) with both inside. */
    @Test fun deletingAFolderCanBeUndone() {
        app.start {
            val letters = data.notes.createFolder("Letters", null)
            data.notes.createFolder("1920s", letters)
            data.notes.createNote(folderId = letters, title = "To Ada", body = "Dear Ada.")
        }
        app.settle("the folder") { app.shows("Letters") }
        val letters = folders().single { it.name == "Letters" }
        app.longPressText("Letters")
        app.choose("Delete folder (keeps its notes)")
        app.settle("deleted, with Undo") { folders().none { it.name == "Letters" } && app.shows("Undo") }
        app.tapText("Undo")
        app.settle("the folder is back") { folders().any { it.id == letters.id && it.name == "Letters" } }
        assertEquals(letters.id, folders().single { it.name == "1920s" }.parentId)
        assertEquals(letters.id, app.db { app.data.notes.activeNotes.first() }.single().folderId)
    }

    /** Folder chip → Move to folder…: into another folder (not into itself or its own subfolder), then Undo. */
    @Test fun movingAFolderIntoAnotherAndBack() {
        app.start {
            val letters = data.notes.createFolder("Letters", null)
            data.notes.createFolder("1920s", letters)
            data.notes.createFolder("Drafts", null)
        }
        app.settle("the folders") { app.shows("Drafts") && app.shows("Letters") }
        val letters = folders().single { it.name == "Letters" }
        app.longPressText("Letters")
        app.choose("Move to folder…")
        // Its own subfolder isn't offered; it is at the top already, so Top level isn't either.
        app.settle("the folders it can go into") { app.shows("Drafts") && !app.shows("Letters / 1920s") && !app.shows("Top level") }
        app.choose("Drafts")
        val drafts = folders().single { it.name == "Drafts" }
        app.settle("moved, with Undo") { folders().single { it.id == letters.id }.parentId == drafts.id && app.shows("Moved “Letters” to “Drafts”") }
        app.tapText("Undo")
        app.settle("back at the top") { folders().single { it.id == letters.id }.parentId == null && tappable("Letters") }

        // Into Drafts again, then from inside Drafts back to the top level.
        app.longPressText("Letters")
        app.choose("Move to folder…")
        app.choose("Drafts")
        app.settle("moved") { folders().single { it.id == letters.id }.parentId == drafts.id }
        app.settle("the Drafts chip") { tappable("Drafts") }
        app.tapText("Drafts")
        app.settle("inside Drafts") { app.described("Up one folder") && tappable("Letters") }
        app.longPressText("Letters")
        app.choose("Move to folder…")
        app.choose("Top level")
        app.settle("at the top again") { folders().single { it.id == letters.id }.parentId == null }
    }

    /** A note moved from the selection, then Undo; a note trashed from its own page: the list offers it back. */
    @Test fun movingANoteAndTrashingFromItsPage() {
        app.start {
            data.notes.createFolder("Archive", null)
            data.notes.createNote(title = "The quay", body = "Empty at dawn.")
        }
        app.settle("the note") { app.shows("The quay") }
        val id = app.db { app.data.notes.activeNotes.first() }.single().id
        app.longPressText("The quay")
        app.tap(hasText("Move"))
        app.choose("Archive")
        app.settle("moved, with Undo") { app.db { app.data.notes.getNote(id)!!.folderId } != null && app.shows("Undo") }
        app.tapText("Undo")
        app.settle("back") { app.db { app.data.notes.getNote(id)!!.folderId } == null }

        app.tapText("The quay")
        app.settle("the note") { app.described("More options") }
        app.tapDesc("More options")
        app.choose("Move to trash")
        app.settle("back on the list, Undo offered") { !app.described("More options") && app.shows("Moved “The quay” to trash") && app.db { app.data.notes.getNote(id)!!.trashedAt } != null }
        app.tapText("Undo")
        app.settle("restored") { app.db { app.data.notes.getNote(id)!!.trashedAt } == null && app.shows("The quay") }
    }

    /** Search: Clear (recent searches) and a saved search's × each offer Undo. */
    @Test fun clearingSearchesCanBeUndone() {
        app.start {
            data.notes.createNote(title = "Night ferry", body = "Fog.")
            data.settings.addRecentSearch("ferry")
            data.settings.addRecentSearch("fog")
            data.settings.addSavedSearch("#voyage")
        }
        app.tapDesc("Search notes")
        app.settle("saved and recent") { app.shows("SAVED") && app.shows("RECENT") }
        app.choose("Clear")
        app.settle("cleared, with Undo") { !app.shows("RECENT") && app.shows("Cleared recent searches") }
        app.tapText("Undo")
        app.settle("both back, in order") { app.db { app.data.settings.recentSearches.first() } == listOf("fog", "ferry") }
        app.tapDesc("Remove saved search #voyage")
        app.settle("removed, with Undo") { app.db { app.data.settings.savedSearches.first() }.isEmpty() && app.shows("Undo") }
        app.tap(hasText("Undo") and hasClickAction())
        app.settle("saved again") { app.db { app.data.settings.savedSearches.first() } == listOf("#voyage") }
    }
}
