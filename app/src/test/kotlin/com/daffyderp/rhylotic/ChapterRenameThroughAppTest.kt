package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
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
 * FEATURES.md, Manuscripts → rename a chapter from the manuscript: the chapter's quill opens a slip
 * in place of its heading; a chapter folder takes the new name, a one-note chapter the new title
 * (and links to it follow). Through the real app and database.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class ChapterRenameThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    private fun tappable(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    @Test fun renameAChapterFolderAndAOneNoteChapter() {
        app.start {
            val book = data.notes.createFolder("The Crossing", null)
            data.notes.createNote(folderId = book, title = "Prologue", body = "Fog on the water.")
            data.notes.createNote(title = "Plan", body = "Start with [[Prologue]].")
            data.manuscripts.make(book)
        }
        app.settle("the book") { tappable("The Crossing") }
        app.tapText("The Crossing")
        app.settle("its chip") { tappable("Open as manuscript") }
        app.tapText("Open as manuscript")
        app.settle("the binder") { app.has(hasTestTag("manuscript-board")) && app.shows("Prologue") }
        app.tapText("New chapter")
        app.settle("a new chapter") { app.db { app.data.notes.folderList.first() }.any { it.name == "New chapter" } && app.described("Rename New chapter") }

        app.tapDesc("Rename New chapter")
        app.settle("the slip") { app.has(hasTestTag("chapter-rename-slip")) }
        app.type("Arrival", hasTestTag("chapter-rename-field"))
        app.tap(hasText("Rename") and hasClickAction())
        app.settle("renamed") { app.db { app.data.notes.folderList.first() }.any { it.name == "Arrival" } && app.shows("Arrival") && !app.has(hasTestTag("chapter-rename-slip")) }

        // A chapter that is one note: its title changes, and the link to it follows.
        app.tapDesc("Rename Prologue")
        app.settle("the slip") { app.has(hasTestTag("chapter-rename-slip")) }
        app.type("Foreword", hasTestTag("chapter-rename-field"))
        app.tap(hasText("Rename") and hasClickAction())
        app.settle("retitled") { app.shows("Foreword") && app.db { app.data.notes.idForTitle("Foreword") } != null }
        assertEquals("Start with [[Foreword]].", app.db { app.data.notes.activeNotes.first() }.single { it.title == "Plan" }.body)

        // Cancel leaves it as it was.
        app.tapDesc("Rename Arrival")
        app.settle("the slip") { app.has(hasTestTag("chapter-rename-slip")) }
        app.tapText("Cancel")
        app.settle("closed") { !app.has(hasTestTag("chapter-rename-slip")) && app.shows("Arrival") }
    }
}
