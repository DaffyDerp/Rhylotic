package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The note info panel through the real app: More → Note info shows the dates, the folder path,
 * the tags, the length, the links out and in, the attachments and the versions of the note, and
 * a link opens its note.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class NoteInfoThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    /** Scrolls the panel to the row showing [t], waiting for it (the folder and files are looked up off the main thread). */
    private fun row(t: String) {
        app.settle("the row $t") { runCatching { compose.onNodeWithTag("note-info").performScrollToNode(hasText(t, substring = true)) }.isSuccess }
    }

    @Test fun theInfoPanelTellsAllAboutTheNote() {
        val data = app.data
        runBlocking {
            data.settings.setOnboarded(true)
            val work = data.notes.createFolder("Work", null)
            val boats = data.notes.createFolder("Boats", work)
            data.attachments.put("plan1", "Mooring plan.pdf", "application/pdf", System.currentTimeMillis(), ByteArray(2048))
            data.notes.createNote(title = "Tides", body = "High water at noon.", now = System.currentTimeMillis() - 7_200_000)
            val id = data.notes.createNote(folderId = boats, title = "Moorings", body = "Check the buoys before [[Tides]] turn. #harbour\n\n[📎 Mooring plan.pdf](att:plan1)")
            data.notes.addTag(listOf(id), "winter")
            data.notes.createNote(title = "Rota", body = "Who checks the [[Moorings]] this week.", now = System.currentTimeMillis() - 3_600_000)
        }
        // Into its folder, as a person would: Work, then Boats, then the note.
        app.settle("the folders") { app.has(hasText("Work") and androidx.compose.ui.test.hasClickAction()) || app.hasMerged(hasText("Work", substring = true) and androidx.compose.ui.test.hasClickAction()) }
        app.tap(hasText("Work", substring = true) and androidx.compose.ui.test.hasClickAction())
        app.settle("Boats") { app.hasMerged(hasText("Boats", substring = true) and androidx.compose.ui.test.hasClickAction()) }
        app.tap(hasText("Boats", substring = true) and androidx.compose.ui.test.hasClickAction())
        app.settle("the note in its folder") { app.hasMerged(hasText("Moorings", substring = true) and androidx.compose.ui.test.hasClickAction()) && !app.shows("Rota") }
        app.tap(hasText("Moorings", substring = true) and androidx.compose.ui.test.hasClickAction())
        app.settle("the note") { app.has(hasContentDescription("More options")) }
        app.menu("Note info")
        app.settle("the panel") { app.has(hasTestTag("note-info")) }
        for (t in listOf("CREATED", "EDITED", "Work › Boats", "#winter", "#harbour", "words", "min to read")) {
            row(t); assertTrue("shows $t", app.shows(t))
        }
        row("LINKS OUT"); assertTrue(app.shows("Tides"))
        row("LINKED FROM"); assertTrue(app.shows("Rota"))
        row("Mooring plan.pdf"); assertTrue("the attachment with its size", app.shows("2 KB"))
        row("VERSIONS")
        // A link opens its note.
        row("LINKS OUT")
        app.tap(hasText("Tides") and androidx.compose.ui.test.hasClickAction())
        app.settle("the linked note") { app.shows("High water at noon.") || runCatching { compose.noteText().contains("High water at noon.") }.getOrDefault(false) }
    }
}
