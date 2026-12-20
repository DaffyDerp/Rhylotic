package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.daffyderp.rhylotic.core.datastore.FolderViewStore
import com.daffyderp.rhylotic.core.model.NoteSort
import com.daffyderp.rhylotic.core.model.NoteView
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The screens this branch added or changed, shot through the real app (Paper, phone): the compact
 * and cards views, choosing notes with the tag slip, the share sheet, split view, and renaming a
 * chapter in the binder. Run with `SHOTS=lists :app:recordRoborazziDebug --rerun`; skipped otherwise.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class ListsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)
    private val on = System.getenv("SHOTS")?.split(",")?.any { "lists".startsWith(it) || it.startsWith("lists") } == true
    private fun shot(name: String) { app.idle(600); captureScreenRoboImage("build/outputs/roborazzi/Phone/light/$name.png") }
    private fun tappable(text: String) = compose.onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    private suspend fun AppDriver.seed(): String {
        data.settings.setSort(NoteSort.UPDATED)
        val garden = data.notes.createFolder("Garden", null)
        val png = java.util.zip.ZipFile("../tools/e2e/fixtures/obsidian-vault.zip").use { z -> z.getInputStream(z.getEntry("Garden vault/attachments/ferry sign.png")).readBytes() }
        data.attachments.put("pic1", "sign.png", "image/png", 1_766_000_000_000, png)
        data.notes.createNote(folderId = garden, title = "North bed", body = "---\ncover: att:pic1\n---\nBeans along the fence, lettuce in the shade.")
        data.notes.createNote(folderId = garden, title = "Seed list", body = "- Runner beans\n- Sweet peas\n- Chard #seeds")
        data.notes.createNote(folderId = garden, title = "Compost", body = "Turn it every fortnight. Greens and browns in equal parts.")
        data.notes.createNote(folderId = garden, title = "Frost dates", body = "Last frost mid April, first frost late October.")
        return garden
    }

    @Test fun compactCardsSelectionAndShare() {
        if (!on) return
        app.start { val g = seed(); data.folderViews.setView(g, NoteView.COMPACT) }
        app.settle("Garden") { tappable("Garden") }
        app.tapText("Garden")
        app.settle("compact") { app.shows("Frost dates") }
        shot("lists-compact")
        app.tap(hasTestTag("view-pick")); app.choose("Cards")
        app.settle("cards") { app.has(hasTestTag("tile-picture-" + app.db { app.data.notes.idForTitle("North bed") })) }
        shot("lists-cards")
        app.tap(hasTestTag("view-pick")); app.choose("List")
        app.idle(800)
        app.settle("list") { tappable("Compost") }
        app.longPressText("Compost")
        app.settle("one") { app.shows("1 selected") }
        app.tapText("Seed list")
        app.settle("two") { app.shows("2 selected") }
        app.tap(hasText("Tag"))
        app.settle("slip") { app.has(hasTestTag("tag-slip")) }
        shot("lists-tag-slip")
        app.tapText("Cancel")
        app.tapDesc("More for the selected notes")
        app.settle("menu") { app.shows("Export as Markdown…") }
        shot("lists-selection-more")
        app.choose("Duplicate")
        app.settle("copies") { app.shows("Made a copy of 2 notes") }
        app.tapText("Compost")
        app.settle("note") { app.described("More options") }
        app.tapDesc("More options"); app.choose("Share…")
        app.settle("share") { app.shows("Share the note") }
        shot("lists-share-sheet")
    }

    @Test fun splitAndChapterRename() {
        if (!on) return
        app.start {
            seed()
            val book = data.notes.createFolder("The Crossing", null)
            data.notes.createFolder("Departure", book)
            data.notes.createNote(folderId = book, title = "Prologue", body = "Fog on the water.")
            data.manuscripts.make(book)
        }
        app.settle("Garden") { tappable("Garden") }
        app.tapText("Garden")
        app.settle("in") { tappable("Compost") }
        app.tapText("Compost")
        app.settle("note") { app.described("More options") }
        app.tapDesc("More options"); app.choose("Open beside…")
        app.settle("picker") { app.shows("Open beside: a note’s title") }
        shot("lists-open-beside-picker")
        app.choose("Frost dates")
        app.settle("split") { app.has(hasTestTag("split-view")) && app.shows("Last frost", substring = true) }
        shot("lists-split-stacked")
        app.back(); app.back()
        app.settle("Garden list") { app.described("Up one folder") }
        app.tapDesc("Up one folder")
        app.settle("book") { tappable("The Crossing") }
        app.tapText("The Crossing")
        app.settle("chip") { tappable("Open as manuscript") }
        app.tapText("Open as manuscript")
        app.settle("binder") { app.described("Rename Departure") }
        app.tapDesc("Rename Departure")
        app.settle("slip") { app.has(hasTestTag("chapter-rename-slip")) }
        shot("lists-chapter-rename")
    }
}
