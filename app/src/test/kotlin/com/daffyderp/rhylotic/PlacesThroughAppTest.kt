package com.daffyderp.rhylotic

import android.Manifest
import android.provider.MediaStore
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.data.TasksRepository
import com.daffyderp.rhylotic.core.model.DailyNotes
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * FEATURES.md, the other places and ways in: Capture (from the New note fan), the Web, a
 * collection, a manuscript, the quick switcher, daily notes and templates, through the real app.
 */
// One graphics mode for the whole class: Robolectric loads its native libraries once per JVM, so a
// class mixing modes fails in whichever mode comes second.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class PlacesThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    /** The New note fan's other ways are TalkBack actions too: the steady path to them in a test. */
    private fun way(label: String) {
        val node = compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("New note"))[0].fetchSemanticsNode()
        val action = node.config[SemanticsActions.CustomActions].first { it.label == label }
        compose.runOnIdle { action.action() }
        app.idle(); app.idle(400)
    }

    /** Quick capture: a note (first line its title), a task for today; Camera, Photos, Scan text, Scan code and Voice each ask what they need. */
    @Test fun captureANote() {
        app.start()
        way("Quick capture")
        app.settle("capture") { app.shows("First line is the title") }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Seed order\nTomatoes, beans.")
        app.tapText("Save")
        app.settle("the note made and opened") { app.db { app.data.notes.activeNotes.first() }.any { it.title == "Seed order" } && app.described("More options") }
    }

    @Test fun captureATaskForToday() {
        app.start()
        way("Quick capture")
        app.settle("capture") { app.shows("Task for today") }
        app.tapText("Task for today")
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Water the seedlings")
        app.tapText("Add task")
        app.settle("a task for today") { app.db { app.data.tasks.tasks.first() }.any { it.text == "Water the seedlings" && it.due?.date == LocalDate.now() } }
    }

    @Test fun captureToolsAskWhatTheyNeed() {
        app.start()
        way("Quick capture")
        app.settle("capture") { app.shows("Camera") }
        fun started() = shadowOf(compose.activity).nextStartedActivityForResult?.intent
        app.tapText("Camera"); assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, started()?.action)
        app.tapText("Scan\u00A0text"); assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, started()?.action)
        app.tapText("Scan\u00A0code"); assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, started()?.action)
        app.tapText("Photos"); val picker = started(); assertTrue("the photo picker: ${picker?.action}", picker != null)
        app.tapText("Voice")
        assertEquals("the microphone is asked for", Manifest.permission.RECORD_AUDIO, shadowOf(compose.activity).lastRequestedPermission?.requestedPermissions?.single())
        app.tapDesc("Discard and close")
        app.settle("closed") { app.has(hasTestTag("places-dock")) }
    }

    /** The Web: the chart with its notes, Find a note (the list), the card's Open note, the Filter sheet. */
    @Test fun theWeb() {
        app.start {
            data.notes.createNote(title = "Harbour", body = "See [[Lighthouse]] and [[Gulls]]. #coast")
            data.notes.createNote(title = "Lighthouse", body = "The keeper. #coast")
            data.notes.createNote(title = "Gulls", body = "Over the water.")
            data.notes.createNote(title = "Alone", body = "Nobody links here.")
        }
        app.tap(hasText("Web") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role))
        app.settle("the chart") { app.described("Find a note in the Web (as a list)") }
        app.tapDesc("Find a note in the Web (as a list)")
        app.settle("the list") { app.shows("Notes in the Web") }
        app.choose(SemanticsMatcherOnLabel.startsWith("Centre on Gulls"), "Gulls")
        app.settle("Gulls selected") { app.shows("Open note") && app.shows("Gulls") }
        app.tapText("Open note")
        app.settle("Gulls opened") { app.described("More options") && app.shows("Over the water.", substring = true) }
        app.back()
        app.settle("back on the Web") { app.described("Find a note in the Web (as a list)") }
        app.tapDesc("Filter the Web")
        app.settle("the filter sheet") { app.shows("Filter the Web") }
        app.choose("#coast")
        app.choose("Done")
        app.settle("the filter in force, removable") { app.described("Remove filter #coast") || app.shows("#coast") }
        app.tap(hasText("Lonely notes", substring = true))
        app.settle("the lonely ring chip on") { app.shows("Lonely notes", substring = true) }
    }

    /** A collection: an item opens with its fields, the views, Sort, the options pages, Turn back into a folder (asks, then back to the folder). */
    @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun aCollection() {
        val folder = app.db {
            app.data.settings.setOnboarded(true)
            val f = app.data.notes.createFolder("Books", null)
            app.data.collections.makeCollection(f, "books")
            app.data.notes.createNote(folderId = f, title = "Middlemarch", body = "")
            f
        }
        app.start()
        app.settle("the folder chip") { app.shows("Books") }
        app.tapText("Books")
        app.settle("the folder") { app.shows("Open as books") }
        app.tapText("Open as books")
        app.settle("the collection") { app.described("Collection options") && app.shows("Middlemarch") }
        // New book opens a new item in the editor; under Robolectric that editor (a new note with
        // its title focused and the item's fields above it) never settles, so it is left to flow 11.
        assertTrue("New book is offered", app.shows("New book"))
        app.tapText("Middlemarch")
        app.settle("an item opens") { app.described("More options") && app.shows("BOOK DETAILS") }
        app.back()
        app.settle("back on the collection") { app.described("Collection options") }

        app.tap(hasText("Table"))
        app.settle("the table view") { app.db { app.data.collections.collectionOf(folder).first() }?.view != null }
        app.tapDesc("Sort Table")
        app.choose("By title")
        for (page in listOf("Fields…", "Views…", "Filter…")) {
            app.tapDesc("Collection options")
            app.choose(page)
            app.settle("$page page") { app.described("Back") && !app.described("Collection options") }
            app.tapDesc("Back")
            app.settle("back from $page") { app.described("Collection options") }
        }
        app.tapDesc("Collection options")
        app.choose("Turn back into a folder")
        app.choose("Turn back")
        app.settle("a plain folder again, and back in it") { app.db { app.data.collections.collectionOf(folder).first() } == null && app.shows("Make a collection") }
    }

    /** A manuscript: New chapter, New scene in it, Binder and Corkboard, Rearrange then Done, Add a research folder, Compile's sheet, Stop being a manuscript. */
    @Test fun aManuscript() {
        val book = app.db {
            app.data.settings.setOnboarded(true)
            val b = app.data.notes.createFolder("The Crossing", null)
            app.data.manuscripts.make(b)
            b
        }
        app.start()
        app.settle("the folder chip") { app.shows("The Crossing") }
        app.tapText("The Crossing")
        app.settle("the folder") { app.shows("Open as manuscript") }
        app.tapText("Open as manuscript")
        app.settle("the manuscript") { app.described("Compile") && app.shows("No chapters yet") }
        app.tapText("New chapter")
        app.settle("a chapter") { app.shows("New chapter", substring = true) && !app.shows("No chapters yet") }
        app.tap(SemanticsMatcherOnLabel.startsWith("Add a scene to"))
        // (The manuscript has More options too: the editor is what shows the scene is open.)
        app.settle("the new scene opens") { app.has(hasTestTag("editor")) }
        val chapter = app.db { app.data.notes.folderList.first() }.single { it.parentId == book }.id
        app.settle("the scene is in the chapter") { app.db { app.data.notes.activeNotes.first() }.any { it.folderId == chapter } }
        app.back()
        // Until the scene has slid away, a tap would land on it instead.
        app.settle("back on the manuscript") { app.described("Compile") && !app.has(hasTestTag("editor")) }

        app.tap(hasText("Corkboard"))
        app.settle("corkboard") { app.has(hasTestTag("new-card-$chapter")) }
        app.tap(hasText("Binder"))
        app.settle("binder") { app.has(hasTestTag("new-scene-$chapter")) }
        app.tapDesc("More options")
        app.choose("Rearrange chapters and scenes")
        app.settle("rearranging") { app.shows("Done") }
        app.tapText("Done")
        app.settle("done") { !app.shows("Done") }
        app.tapDesc("More options")
        app.choose("Add a research folder")
        app.settle("research") { app.shows("RESEARCH", substring = true) }
        app.tapDesc("Compile")
        app.settle("the compile sheet") { app.has(hasTestTag("compile-sheet")) }
        app.choose("EPUB")
        compose.onAllNodes(hasTestTag("compile-go"))[0].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(500)
        assertEquals("EPUB is saved where the writer chooses", android.content.Intent.ACTION_CREATE_DOCUMENT, shadowOf(compose.activity).nextStartedActivityForResult?.intent?.action)
        app.tapDesc("More options")
        app.choose("Stop being a manuscript")
        app.settle("a folder again, and back in it") { app.db { app.data.manuscripts.manuscripts.first() }.none { it.id == book } && app.shows("New folder") && !app.shows("Open as manuscript") }
    }

    /** More → Go to a note… (the quick switcher): a note by name, a command, a new note from the words. */
    @Test fun theQuickSwitcher() {
        app.start {
            data.notes.createNote(title = "Harbour", body = "Boats.")
            data.notes.createNote(title = "Lighthouse", body = "The keeper.")
        }
        fun open() { app.tapDesc("More"); app.choose("Go to a note…"); app.settle("the switcher") { app.has(hasTestTag("switcher-field")) } }
        open()
        compose.onAllNodes(hasTestTag("switcher-field"))[0].performTextReplacement("light")
        app.settle("the match") { app.shows("Lighthouse") }
        compose.onAllNodes(hasTestTag("switcher-field"))[0].performSemanticsAction(SemanticsActions.OnImeAction)
        app.settle("Lighthouse opened") { app.described("More options") && app.shows("The keeper.", substring = true) }
        app.back()
        app.settle("the list") { app.has(hasTestTag("places-dock")) }
        open()
        compose.onAllNodes(hasTestTag("switcher-field"))[0].performTextReplacement(">tasks")
        app.settle("the command") { app.shows("Tasks") }
        compose.onAllNodes(hasTestTag("switcher-field"))[0].performSemanticsAction(SemanticsActions.OnImeAction)
        app.settle("Tasks") { app.shows("Add a task") || app.shows("Nothing to do") }
        app.tap(hasText("Notes") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role))
        app.settle("the list") { app.shows("Harbour") }
        open()
        compose.onAllNodes(hasTestTag("switcher-field"))[0].performTextReplacement("Moorings")
        app.settle("offered as a new note") { app.shows("Moorings", substring = true) }
        compose.onAllNodes(hasTestTag("switcher-field"))[0].performSemanticsAction(SemanticsActions.OnImeAction)
        app.settle("made") { app.db { app.data.notes.activeNotes.first() }.any { it.title == "Moorings" } }
    }

    /** Daily notes: Today's note from More, the Daily folder's week strip, another day from the note's strip. */
    @Test fun dailyNotes() {
        app.start { data.notes.createNote(title = "Harbour", body = "Boats.") }
        val today = LocalDate.now()
        app.tapDesc("More")
        app.choose("Today’s note")
        app.settle("today's note") { app.described("More options") && app.db { app.data.notes.activeNotes.first() }.any { it.title == today.toString() } }
        app.settle("the week strip in the note") { app.described("Previous week") }
        app.tapDesc("Previous week")
        val lastWeek = today.minusDays(7)
        app.tap(androidx.compose.ui.test.hasContentDescription(DailyNotes.heading(lastWeek) + ", no note yet"))
        app.settle("last week's day made and opened") { app.db { app.data.notes.activeNotes.first() }.any { it.title == lastWeek.toString() } }
        app.back(); app.back()
        app.settle("the list") { app.shows(DailyNotes.FOLDER) }
        app.tapText(DailyNotes.FOLDER)
        app.settle("the Daily folder's strip") { app.shows("This week") || app.described("Previous week") }
    }

    /** From template: the picker, a starter's Copy, Template (a new one), Edit on yours. */
    @Test fun templates() {
        app.start()
        way("From template")
        app.settle("the picker") { app.shows("Start from a template") }
        app.choose(androidx.compose.ui.test.hasContentDescription("to your templates", substring = true), "Copy a starter")
        app.settle("copied into Templates") { app.db { app.data.notes.activeNotes.first() }.any { it.folderId == com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID } }
        app.settle("the copy opens to change") { app.described("More options") }
        app.back()
        app.settle("the list") { app.has(hasTestTag("places-dock")) }
        way("From template")
        app.settle("your template listed") { app.shows("YOUR TEMPLATES") }
        app.choose(androidx.compose.ui.test.hasContentDescription("Edit template", substring = true), "Edit template")
        app.settle("editing it") { app.described("More options") }
        app.back()
        way("From template")
        app.choose("Template")
        app.settle("a new template opens") { app.described("More options") && app.db { app.data.notes.activeNotes.first() }.count { it.folderId == com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID } == 2 }
    }
}
