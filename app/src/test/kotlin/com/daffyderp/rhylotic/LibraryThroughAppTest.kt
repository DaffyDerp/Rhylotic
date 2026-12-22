package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * The library, through the real app on a 411x891 phone: the places reachable with the home hidden
 * (More → Places… and the quick switcher), what the top says when every note is in a folder, an
 * unfiled pinned note shown once, the notes on the first screen under the home, the home's task
 * tick (with Undo), a home card's hold matching the list's actions, and the selection bars reading
 * the chosen notes (Remove from favourites, Unarchive, no Lock note…, a filterable Move, chips at rest).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class LibraryThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private fun card(title: String) = hasText(title, substring = true) and hasClickAction()
    private fun inHome(m: SemanticsMatcher) = m and hasAnyAncestor(hasTestTag("home"))
    private fun note(id: String) = runBlocking { app.data.notes.getNote(id)!! }

    private fun click(m: SemanticsMatcher, last: Boolean = false) {
        app.settle("something to click: $m") { app.hasMerged(m and hasClickAction()) }
        val all = compose.onAllNodes(m and hasClickAction())
        val n = all[if (last) all.fetchSemanticsNodes().size - 1 else 0]
        runCatching { n.performScrollTo() }
        n.performSemanticsAction(SemanticsActions.OnClick)
        app.idle(300)
    }
    private fun menuRow(text: String) = click(hasText(text) and hasAnyAncestor(isPopup()), last = true)
    private fun popupShows(text: String, sub: Boolean = false) = app.hasMerged(hasText(text, substring = sub) and hasAnyAncestor(isPopup()))
    private fun moreMenu(row: String) {
        app.tapDesc("More")
        app.settle("the list's More") { popupShows(row) }
        menuRow(row)
    }
    private fun hold(m: SemanticsMatcher) {
        app.settle("something to hold: $m") { app.hasMerged(m) }
        if (app.has(hasTestTag("notes"))) runCatching { compose.onAllNodes(hasTestTag("notes"))[0].performScrollToNode(m) }
        app.idle(200)
        val nodes = compose.onAllNodes(m)
        val i = (0 until nodes.fetchSemanticsNodes().size).firstOrNull { runCatching { nodes[it].assertIsDisplayed() }.isSuccess } ?: 0
        nodes[i].performTouchInput { longClick() }
        app.idle(300)
    }
    /** Where the tagged parts of the screen sit, in dp, for a failure's message. */
    private fun layout(): String {
        val d = compose.activity.resources.displayMetrics.density
        return compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.TestTag), useUnmergedTree = true).fetchSemanticsNodes()
            .joinToString("; ") { n -> "${n.config[SemanticsProperties.TestTag]} ${(n.boundsInRoot.top / d).toInt()}–${(n.boundsInRoot.bottom / d).toInt()}" }
    }
    private fun pastRecoveryKey() {
        if (app.hasMerged(hasText("I've kept it somewhere safe") and hasClickAction())) click(hasText("I've kept it somewhere safe"))
    }

    /** Finding 3: with the home hidden, More → Places… and the quick switcher still reach the Archive, Favourites and smart folders. */
    @Test fun thePlacesAreReachableWithTheHomeHidden() {
        compose.mainClock.autoAdvance = false // as AppDriver.start: the first screens compose on the main thread only
        foldHome(compose.activity)
        val old = runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.notes.createNote(title = "Ferry times", body = "noon")
            app.data.notes.createNote(title = "Old ferry", body = "last year").also { app.data.notes.archive(listOf(it)) }
        }
        runBlocking { app.data.smartFolders.save(com.daffyderp.rhylotic.core.data.SmartFolder("s1", "Novel drafts", "#novel")) }
        app.settle("the list without the home") { app.hasMerged(card("Ferry times")) && !app.has(hasTestTag("home")) }
        moreMenu("Places…")
        app.settle("the places sheet") { app.has(hasTestTag("places-sheet")) && app.shows("Novel drafts") && app.shows("New smart folder") }
        click(hasTestTag("place-archive"))
        app.settle("the Archive") { app.has(hasTestTag("place-caption")) && app.hasMerged(card("Old ferry")) }
        assertTrue(note(old).archived)
        app.back()
        // The quick switcher's commands: > then a few letters.
        app.settle("back on the list") { app.hasMerged(card("Ferry times")) }
        moreMenu("Go to a note…")
        app.settle("the switcher") { app.has(hasTestTag("switcher-field")) }
        compose.onAllNodes(hasTestTag("switcher-field"))[0].performTextReplacement(">smart")
        app.idle(200)
        app.settle("the smart folder's command") { app.shows("Smart folder: Novel drafts") }
        compose.onAllNodes(hasTestTag("switcher-field"))[0].performTextReplacement(">archive")
        app.idle(200)
        click(hasTestTag("switcher-row-0"))
        app.settle("the Archive again") { app.has(hasTestTag("place-caption")) && app.hasMerged(card("Old ferry")) }
    }

    /** Finding 4: with every note in a folder, the top says where they are, not "No notes in this folder yet". */
    @Test fun theTopSaysTheNotesAreInTheFoldersAbove() {
        compose.mainClock.autoAdvance = false // as AppDriver.start: the first screens compose on the main thread only
        foldHome(compose.activity)
        runBlocking {
            app.data.settings.setOnboarded(true)
            val letters = app.data.notes.createFolder("Letters", null)
            app.data.notes.createFolder("Empty drawer", null)
            app.data.notes.createNote(folderId = letters, title = "To Ada", body = "Dear Ada")
            app.data.notes.createNote(folderId = letters, title = "To May", body = "Dear May")
        }
        app.settle("the top's line") { app.shows("Notes not in a folder appear here. Your 2 notes are in the folders above.", sub = false) }
        assertFalse("no folder talk at the top", app.shows("No notes in this folder yet"))
        click(hasText("Empty drawer"))
        app.settle("inside the empty folder") { app.shows("No notes in this folder yet") }
        assertFalse(app.shows("Notes not in a folder appear here"))
    }

    /** Finding 4: an unfiled pinned note leads the list and is not shown again in the home's Pinned; a pinned note from a folder is. */
    @Test fun anUnfiledPinnedNoteIsShownOnce() {
        runBlocking {
            app.data.settings.setOnboarded(true)
            val garden = app.data.notes.createFolder("Garden", null)
            app.data.notes.setPinned(app.data.notes.createNote(folderId = garden, title = "Seed list", body = "Foxglove"), true)
            app.data.notes.setPinned(app.data.notes.createNote(title = "Shopping for the boat", body = "Rope, tar"), true)
            app.data.notes.createNote(title = "Harbour log", body = "calm")
        }
        // The home's Pinned has the folder's pinned note, not the unfiled one...
        app.settle("the home's pinned") { app.hasMerged(inHome(hasText("Seed list", substring = true))) }
        app.idle(500)
        assertFalse("not in the home's Pinned", app.hasMerged(inHome(hasText("Shopping for the boat", substring = true))))
        // ...which leads the list just below, once.
        runCatching { compose.onAllNodes(hasTestTag("notes"))[0].performScrollToNode(card("Shopping for the boat")) }
        app.settle("the unfiled pinned note in the list") { app.hasMerged(card("Shopping for the boat")) }
        val copies = compose.onAllNodes(hasText("Shopping for the boat", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size
        assertEquals("once on the screen", 1, copies)
    }

    /** Finding 6: on a phone with a few notes the home leaves the first note on the first screen; the writing is one line. */
    /**
     * The commonest moment: the first note is written and its writer comes back. On the emulator the card
     * was below the dock, under explanations of what else could be there (journey 01, 2026-12-21). A real
     * phone also gives some 60 dp to its status and gesture bars, which this window doesn't have.
     */
    @Test fun aNoteJustWrittenIsInSightWithNothingElseInTheLibrary() {
        runBlocking { app.data.settings.setOnboarded(true); app.data.notes.createNote(title = "Groceries", body = "Eggs") }
        app.settle("the note") { app.has(hasTestTag("home")) && app.hasMerged(card("Groceries")) }
        val dock = compose.onAllNodes(hasTestTag("places-dock"))[0].fetchSemanticsNode().boundsInRoot.top
        val top = compose.onAllNodes(card("Groceries"))[0].fetchSemanticsNode().boundsInRoot.top
        val room = with(compose.density) { (dock - top).toDp().value }
        assertTrue("the card has $room dp above the dock; it needs 120. ${layout()}", room >= 120f)
        assertFalse("no empty sections", app.has(hasTestTag("home-pinned")) || app.has(hasTestTag("home-tasks")))
    }

    @Test fun theFirstNoteIsOnTheFirstScreenUnderTheHome() {
        val today = LocalDate.now()
        runBlocking {
            app.data.settings.setOnboarded(true)
            val garden = app.data.notes.createFolder("Garden", null)
            app.data.notes.setPinned(app.data.notes.createNote(folderId = garden, title = "Seed list", body = "Foxglove"), true)
            app.data.notes.createNote(folderId = garden, title = "Boat jobs", body = "- [ ] Call the boatyard [due:: $today]")
            app.data.notes.createNote(title = "Harbour log", body = "calm")
            app.data.notes.createNote(title = "Tide chart", body = "spring tides")
            app.data.notes.createNote(title = "Ferry times", body = "noon")
        }
        app.settle("the home") { app.has(hasTestTag("home")) && app.shows("Call the boatyard") }
        runCatching { app.settle("the first note", timeoutMs = 3_000) { app.hasMerged(card("Ferry times")) } }.onFailure { throw AssertionError("The first note isn't on the first screen. ${layout()}", it) }
        // Recently edited and Places start folded; the writing so far is one line.
        assertFalse(app.has(inHome(hasTestTag("home-places-card"))))
        assertTrue(app.shows("to start a streak", sub = true))
        assertTrue(app.has(hasTestTag("notes-head")))
        // NOTES leads the Sort and View row only when all three fit: Sort's choice is never cut.
        val sortWords = compose.onAllNodes(hasText("Last edited"), useUnmergedTree = true)[0].fetchSemanticsNode()
        val laid = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        sortWords.config[SemanticsActions.GetTextLayoutResult].action?.invoke(laid)
        val r = laid.first()
        val needs = kotlin.math.ceil(r.multiParagraph.intrinsics.maxIntrinsicWidth).toInt()
        assertTrue("Sort's “Last edited” is whole, not cut: laid ${r.size.width} px of the $needs it needs. ${layout()}", r.size.width >= needs)
        // ...and on one line with NOTES and View, so the notes start where they did.
        val headTop = compose.onAllNodes(hasTestTag("notes-head"))[0].fetchSemanticsNode().boundsInRoot.top
        val viewTop = compose.onAllNodes(hasTestTag("view-pick"))[0].fetchSemanticsNode().boundsInRoot.top
        assertTrue("NOTES and View share a line ($headTop, $viewTop)", kotlin.math.abs(headTop - viewTop) < 24f)
        val dockTop = compose.onAllNodes(hasTestTag("places-dock"))[0].fetchSemanticsNode().boundsInRoot.top
        val first = compose.onAllNodes(card("Ferry times"))[0].fetchSemanticsNode().boundsInRoot
        assertTrue("the first note card (top ${first.top}) starts above the dock (${dockTop})", first.top < dockTop)
        // Tapping the Notes head brings the notes to the top.
        click(hasTestTag("notes-head"))
        app.idle(600)
        val head = compose.onAllNodes(hasTestTag("notes-head"))[0].fetchSemanticsNode().boundsInRoot
        assertTrue("the head near the top (${head.top})", head.top < first.top)
    }

    /** Finding 12: a home task row's mark is a real 48 dp tick: it ticks the task off, and Undo puts it back. */
    @Test fun aHomeTaskTicksOffWithUndo() {
        val today = LocalDate.now()
        val id = runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.notes.createNote(title = "Boat jobs", body = "- [ ] Call the boatyard [due:: $today]")
        }
        val tick = hasContentDescription("Tick off Call the boatyard")
        app.settle("the task's tick") { app.hasMerged(tick) }
        val node = compose.onAllNodes(tick)[0].fetchSemanticsNode()
        val density = compose.activity.resources.displayMetrics.density
        assertTrue("a 48 dp target", node.boundsInRoot.width / density >= 47.5f && node.boundsInRoot.height / density >= 47.5f)
        assertTrue("a checkbox", node.config.getOrElseNullable(SemanticsProperties.Role) { null } == androidx.compose.ui.semantics.Role.Checkbox)
        click(tick)
        app.settle("ticked in the note") { note(id).body.contains("- [x]") }
        app.settle("the Undo") { app.shows("Ticked off “Call the boatyard”") }
        assertFalse("off the home's due list", app.hasMerged(tick))
        click(hasText("Undo"))
        app.settle("open again") { note(id).body.contains("- [ ] Call the boatyard") }
    }

    /** Findings 5 and 8: holding a home card offers the list's actions, Pin and Favourite each saying what it does. */
    @Test fun aHomeCardsHoldOffersTheSameActionsAsTheList() {
        val (seed, _) = runBlocking {
            app.data.settings.setOnboarded(true)
            val garden = app.data.notes.createFolder("Garden", null)
            app.data.notes.createFolder("Archive of letters", null)
            val s = app.data.notes.createNote(folderId = garden, title = "Seed list", body = "Foxglove")
            app.data.notes.setPinned(s, true)
            s to garden
        }
        val seedCard = inHome(card("Seed list"))
        hold(seedCard)
        app.settle("the card's actions") { popupShows("Unpin") }
        for (row in listOf("Open", "Add to favourites", "Move to folder…", "Archive", "Move to trash")) assertTrue("the menu has $row", popupShows(row))
        assertTrue(popupShows("Keeps it at the top of its folder and on the home"))
        assertTrue(popupShows("Gathers it in Favourites, across folders"))
        menuRow("Add to favourites")
        app.settle("starred") { note(seed).favorite }
        // Move to folder…: the picker narrows as letters are typed.
        hold(seedCard)
        menuRow("Move to folder…")
        app.settle("the folder picker") { app.has(hasTestTag("folder-picker")) && app.shows("Archive of letters") }
        compose.onAllNodes(hasTestTag("folder-picker-field") and hasSetTextAction())[0].performTextReplacement("lett")
        app.idle(200)
        app.settle("only the matching folder") { app.shows("Archive of letters") && !app.has(hasTestTag("folder-target-none")) }
        click(hasText("Archive of letters"), last = true)
        app.settle("moved") { runBlocking { app.data.notes.folderList.first() }.firstOrNull { it.name == "Archive of letters" }?.id == note(seed).folderId }
        // Unpin: it leaves the home's Pinned.
        app.settle("still on the home") { app.hasMerged(seedCard) }
        hold(seedCard)
        menuRow("Unpin")
        app.settle("unpinned") { !note(seed).pinned }
    }

    /** Finding 9: the selection bars read the chosen notes; Move's picker filters; chips, Sort and View rest while choosing. */
    @Test fun theSelectionBarsReadTheChosenNotes() {
        compose.mainClock.autoAdvance = false // as AppDriver.start: the first screens compose on the main thread only
        foldHome(compose.activity)
        val (star, old) = runBlocking {
            app.data.settings.setOnboarded(true)
            val projects = app.data.notes.createFolder("Projects", null)
            app.data.notes.createFolder("Drafts", projects)
            app.data.notes.createFolder("Letters", null)
            val s = app.data.notes.createNote(title = "Harbour log", body = "calm").also { app.data.notes.setFavorite(it, true) }
            val o = app.data.notes.createNote(title = "Old ferry", body = "last year").also { app.data.notes.archive(listOf(it)) }
            s to o
        }
        app.settle("the list") { app.hasMerged(card("Harbour log")) }
        hold(card("Harbour log"))
        app.settle("choosing") { app.has(hasContentDescription("More for the selected notes")) }
        // While choosing, the folder chips and Sort/View rest.
        val disabled = SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled)
        assertTrue("the folder chip rests", compose.onAllNodes(hasText("Letters") and hasAnyAncestor(hasTestTag("folder-chips")) and disabled).fetchSemanticsNodes().isNotEmpty())
        assertTrue("New folder rests", compose.onAllNodes(hasText("New folder") and disabled).fetchSemanticsNodes().isNotEmpty())
        assertTrue("Sort rests", compose.onAllNodes(hasText("Sort", substring = true) and disabled).fetchSemanticsNodes().isNotEmpty())
        click(hasContentDescription("More for the selected notes"))
        app.settle("its More") { popupShows("Remove from favourites") }
        assertFalse(popupShows("Add to favourites"))
        assertTrue("an unlocked note offers Lock note…", popupShows("Lock note…"))
        assertTrue("Pin offered beside Favourite, each saying what it does", popupShows("Pin") && popupShows("Keeps it at the top of its folder and on the home") && popupShows("Gathers it in Favourites, across folders"))
        menuRow("Remove from favourites")
        app.settle("unstarred") { !note(star).favorite }
        // Move: a picker that filters.
        hold(card("Harbour log"))
        app.settle("choosing again") { app.has(hasTestTag("selection-dock")) }
        click(hasText("Move") and hasAnyAncestor(hasTestTag("selection-dock")))
        app.settle("the picker") { app.has(hasTestTag("folder-picker")) && app.shows("Projects / Drafts") && app.shows("Letters") }
        compose.onAllNodes(hasTestTag("folder-picker-field") and hasSetTextAction())[0].performTextReplacement("dra")
        app.idle(200)
        app.settle("only Drafts") { app.shows("Projects / Drafts") && !app.has(hasTestTag("folder-target-none")) && compose.onAllNodes(hasText("Letters") and hasAnyAncestor(hasTestTag("folder-picker"))).fetchSemanticsNodes().isEmpty() }
        click(hasText("Projects / Drafts"), last = true)
        app.settle("moved into Drafts") { note(star).folderId != null }
        // Archived notes (found with is:archived) offer Unarchive.
        app.tapDesc("Search notes")
        app.settle("the field") { app.has(hasSetTextAction()) }
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("is:archived")
        app.settle("the archived note") { app.hasMerged(card("Old ferry")) }
        hold(card("Old ferry"))
        click(hasContentDescription("More for the selected notes"))
        app.settle("Unarchive offered") { popupShows("Unarchive") }
        menuRow("Unarchive")
        app.settle("unarchived") { !note(old).archived }
    }

    /** Finding 9: when every chosen note is locked, there is no Lock note…. */
    @Test fun lockedNotesAreNotOfferedLock() {
        compose.mainClock.autoAdvance = false // as AppDriver.start: the first screens compose on the main thread only
        foldHome(compose.activity)
        val shut = runBlocking {
            app.data.settings.setOnboarded(true)
            app.data.locks.setUp("tide".toCharArray())
            app.data.notes.createNote(title = "Diary", body = "secret").also { app.data.locks.lock(it, hideTitle = false) }
        }
        app.settle("the recovery key") { app.hasMerged(hasText("I've kept it somewhere safe") and hasClickAction()) }
        pastRecoveryKey()
        app.settle("the list") { app.hasMerged(card("Diary")) }
        hold(card("Diary"))
        click(hasContentDescription("More for the selected notes"))
        app.settle("its More") { popupShows("Duplicate") }
        assertFalse("no Lock note… for a locked note", popupShows("Lock note", sub = true))
        assertTrue(shut.isNotEmpty())
    }
}
