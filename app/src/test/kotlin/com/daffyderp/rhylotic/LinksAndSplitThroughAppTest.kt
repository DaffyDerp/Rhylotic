package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * FEATURES.md, links that survive renames and moves, and split view. Renaming a note points every
 * `[[link]]` to it at the new title as the note is left, by Back or any other way, with nothing
 * to answer; moving a note leaves its links working (they name the note, not its folder). More →
 * Open beside… puts a second note next to (or, on an upright phone, under) the first.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class LinksAndSplitThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = AppDriver(compose)

    private fun body(title: String) = app.db { app.data.notes.activeNotes.first() }.single { it.title == title }.body

    private fun open(title: String) {
        app.settle("$title in the list") { compose.onAllNodes(hasText(title) and androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        app.tapText(title)
        app.settle("$title open") { app.described("More options") }
    }

    private fun rename(to: String) {
        if (!app.described("Title")) { app.tap(hasText("Write")); app.settle("Write") { app.described("Title") } }
        app.type(to, hasContentDescription("Title"))
        app.idle(1500) // the autosave
    }

    /** Rename, Back: the other note's link (alias and heading kept) now names the new title; no question is asked. */
    @Test fun renamingANoteRewritesItsLinksOnBack() {
        app.start {
            data.notes.createNote(title = "Cats", body = "Whiskers.")
            data.notes.createNote(title = "Other", body = "See [[Cats]], [[Cats|the cats]] and [[Cats#Food]].")
        }
        open("Cats")
        rename("Felines")
        app.tapDesc("Back to notes")
        app.settle("back on the list, links followed") { app.shows("Felines") && body("Other") == "See [[Felines]], [[Felines|the cats]] and [[Felines#Food]]." }
        assertTrue("no question asked", !app.shows("Update links?"))
        assertEquals(emptyList<Any>(), app.db { app.data.notes.pendingRenames() })
    }

    /** Leaving by another way than Back (here Show in Web): the links follow too. Then moving the note keeps them working. */
    @Test fun renamingThenLeavingAnotherWayAndMoving() {
        app.start {
            data.notes.createFolder("Animals", null)
            data.notes.createNote(title = "Cats", body = "Whiskers.")
            data.notes.createNote(title = "Other", body = "See [[Cats]].")
        }
        open("Cats")
        rename("Felines")
        app.tapDesc("More options")
        app.choose("Show in Web")
        app.settle("the links followed as the note was left") { body("Other") == "See [[Felines]]." }
        app.back()
        app.back()
        // Moved into a folder: the link still finds it (links name notes, not folders).
        app.settle("the list") { app.shows("Felines") }
        app.idle(800) // the list finishes coming back
        app.longPressText("Felines")
        app.settle("chosen") { app.shows("1 selected") }
        app.tap(hasText("Move"))
        app.choose("Animals")
        val animals = app.db { app.data.notes.folderList.first() }.single().id
        app.settle("moved") { app.db { app.data.notes.activeNotes.first() }.single { it.title == "Felines" }.folderId == animals }
        val id = app.db { app.data.notes.idForTitle("Felines") }
        assertEquals(app.db { app.data.notes.activeNotes.first() }.single { it.title == "Felines" }.id, id)
        assertEquals(listOf("Other"), app.db { app.data.notes.backlinks("Felines").first() }.map { it.title })
    }

    /** More → Open beside…: pick the other note; upright the two stack, on its side they sit side by side; Back closes one and leaves the other open. */
    @Test fun openBesideStacksUprightAndSitsSideBySideTurned() {
        app.start {
            data.notes.createNote(title = "Chapter one", body = "The ferry left late.")
            data.notes.createNote(title = "Research", body = "Tide tables.")
        }
        open("Chapter one")
        app.tapDesc("More options")
        app.choose("Open beside…")
        app.settle("the picker") { app.shows("Open beside: a note’s title") }
        assertTrue("the open note isn't offered", !app.has(hasText("Chapter one") and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("quick-switcher"))))
        app.type("Rese", hasTestTag("switcher-field"))
        app.choose("Research")
        app.settle("split view") { app.has(hasTestTag("split-view")) && app.shows("The ferry left late.", substring = true) && app.shows("Tide tables.", substring = true) }
        val panes = compose.onAllNodes(hasTestTag("split-pane")).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(2, panes.size)
        assertTrue("stacked: one above the other, each the full width ($panes)", panes[1].top >= panes[0].bottom - 2 && panes[0].width == panes[1].width)

        // Turned on its side, the phone has room: the same two notes side by side.
        org.robolectric.RuntimeEnvironment.setQualifiers("w891dp-h411dp-land")
        compose.activityRule.scenario.recreate()
        app.settle("side by side after turning") {
            val p = compose.onAllNodes(hasTestTag("split-pane")).fetchSemanticsNodes().map { it.boundsInRoot }
            p.size == 2 && p[1].left >= p[0].right - 2 && p[0].top == p[1].top
        }
        org.robolectric.RuntimeEnvironment.setQualifiers("w411dp-h891dp-port")
        compose.activityRule.scenario.recreate()
        app.settle("stacked again") { compose.onAllNodes(hasTestTag("split-pane")).fetchSemanticsNodes().size == 2 }

        app.back() // Back closes the lower half; the upper note stays open on its own
        app.settle("one note again") { !app.has(hasTestTag("split-view")) && app.described("More options") && app.shows("The ferry left late.", substring = true) }
    }
}
