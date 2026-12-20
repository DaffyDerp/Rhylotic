package com.daffyderp.rhylotic

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.NoteSummary
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.daffyderp.rhylotic.feature.notes.NotesListState
import com.daffyderp.rhylotic.feature.notes.Place
import com.daffyderp.rhylotic.feature.notes.PlacesDock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The notes screen's bars: search and More up top, the places dock below with New note set into
 * it (tap, or hold for the fan), and the labelled selection dock while choosing notes.
 */
// One graphics mode for the whole class: Robolectric loads its native libraries once per JVM, so a
// class mixing modes fails in whichever mode comes second.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class NotesBarsUiTest {
    @get:Rule val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = NotesListActions(
        onCreateNote = { calls += "new" },
        onVoiceNote = { calls += "voice" },
        onPhotoNote = { calls += "photo" },
        onNewFromTemplate = { calls += "template" },
        onQuickCapture = { calls += "capture" },
        onOpenTasks = { calls += "tasks" },
        onOpenWeb = { calls += "web" },
        onOpenSettings = { calls += "settings" },
        onOpenFolder = { calls += "folder:$it" },
        onFilterTag = { calls += "tag:$it" },
        onSort = { calls += "sort:$it" },
        onOpenTrash = { calls += "trash" },
        onPinMany = { ids, pin -> calls += "pin:${ids.size}:$pin" },
        onTrashMany = { calls += "trash-many:${it.size}" },
    )

    private fun show(
        notes: List<NoteSummary> = SampleData.summaries,
        state: NotesListState = SampleData.list,
        selection: List<String> = emptyList(),
        searchOpen: Boolean = false,
        trashCount: Int? = null,
    ) {
        compose.setContent {
            RhyloticTheme {
                NotesListContent(state, SampleData.paged(notes), actions, initialSelection = selection, initialSearchOpen = searchOpen, trashCount = trashCount)
            }
        }
    }

    private val newNote get() = compose.onNodeWithContentDescription("New note")
    /** The primary whatever it currently says ("New note", or "Close" while the fan is open). */
    private val primary get() = compose.onNodeWithTag("dock-primary")
    private val more get() = compose.onNodeWithContentDescription("More ways to start a note")
    private val dock get() = compose.onNodeWithTag("places-dock").fetchSemanticsNode().boundsInRoot
    private fun way(label: String) = compose.onNode(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag("dock-fan")))
    private fun fanIsOpen() = compose.onAllNodes(hasTestTag("dock-fan")).fetchSemanticsNodes().isNotEmpty()
    private fun place(label: String) = compose.onNode(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag("places-dock")))
    private fun Rect.inside(o: Rect) = left >= o.left - 0.5f && right <= o.right + 0.5f && top >= o.top - 0.5f && bottom <= o.bottom + 0.5f

    // ------------------------------------------------------------------ New note, in the dock

    @Test fun tapStartsANewNote() {
        show()
        newNote.performClick()
        assertEquals(listOf("new"), calls)
        assertFalse(fanIsOpen())
    }

    @Test fun newNoteIsPartOfTheDockAndHasAVisibleLabel() {
        show()
        val button = newNote.fetchSemanticsNode().boundsInRoot
        assertTrue("New note ($button) sits inside the dock ($dock)", button.inside(dock))
        // Its label is printed under it (merged away for TalkBack, which hears "New note" once).
        assertEquals(1, compose.onAllNodes(hasText("New note"), useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodes(hasContentDescription("New note")).fetchSemanticsNodes().size)
    }

    @Test fun holdOpensTheFanAndEachWayStartsItsOwnKindOfNote() {
        show()
        newNote.performTouchInput { longClick() }
        assertTrue(fanIsOpen())
        assertTrue("nothing started yet", calls.isEmpty())
        way("Voice note").assertIsDisplayed().performClick()
        assertEquals(listOf("voice"), calls)
        assertFalse("choosing closes the fan", fanIsOpen())

        newNote.performTouchInput { longClick() }
        way("From template").performClick()
        newNote.performTouchInput { longClick() }
        way("Photo").performClick()
        newNote.performTouchInput { longClick() }
        way("Quick capture").performClick()
        assertEquals(listOf("voice", "template", "photo", "capture"), calls)
    }

    @Test fun theFanRisesAboveTheDockAndTheButtonStaysLit() {
        show()
        newNote.performTouchInput { longClick() }
        val button = primary.fetchSemanticsNode().boundsInWindow
        for (label in listOf("Voice note", "Photo", "From template", "Quick capture")) {
            val row = way(label).fetchSemanticsNode().boundsInWindow
            assertTrue("$label ($row) is above the button ($button)", row.bottom <= button.top)
            assertTrue("$label is a full touch target", row.height >= with(compose.density) { 48.dp.toPx() } - 0.5f)
        }
        // Tapping the button again (now a close mark, labelled Close) puts the fan away without starting a note.
        primary.performClick()
        assertFalse(fanIsOpen())
        assertTrue(calls.isEmpty())
    }

    @Test fun whileTheFanIsOpenThePrimaryReadsCloseNotNewNote() {
        show()
        newNote.performTouchInput { longClick() }
        assertTrue(fanIsOpen())
        val inDock = hasAnyAncestor(hasTestTag("places-dock"))
        assertTrue("no NEW NOTE beside the close mark", compose.onAllNodes(hasText("New note") and inDock, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        assertEquals(1, compose.onAllNodes(hasText("Close") and inDock, useUnmergedTree = true).fetchSemanticsNodes().size)
        assertEquals(listOf("Close"), primary.fetchSemanticsNode().config[SemanticsProperties.ContentDescription])
        primary.performClick()
        assertFalse(fanIsOpen())
        newNote.assertIsDisplayed()
        assertEquals(1, compose.onAllNodes(hasText("New note") and inDock, useUnmergedTree = true).fetchSemanticsNodes().size)
    }

    @Test fun theChevronIsItsOwnButtonThatOpensTheFan() {
        show()
        val node = more.fetchSemanticsNode()
        assertEquals(Role.Button, node.config[SemanticsProperties.Role])
        val min = with(compose.density) { 48.dp.toPx() } - 0.5f
        assertTrue("its own 48dp target (${node.touchBoundsInRoot})", node.touchBoundsInRoot.width >= min && node.touchBoundsInRoot.height >= min)
        assertTrue("it sits in the dock", node.boundsInRoot.inside(dock))
        more.performClick()
        assertTrue("a tap on the chevron opens the fan", fanIsOpen())
        assertTrue("and starts nothing", calls.isEmpty())
        way("Photo").assertIsDisplayed()
        more.performClick()
        assertFalse("a second tap closes it", fanIsOpen())
        // The lozenge itself still starts a blank note on a tap.
        val button = primary.fetchSemanticsNode().boundsInRoot
        primary.performTouchInput { click(Offset(with(compose.density) { 20.dp.toPx() }, height / 2f)) }
        assertEquals(listOf("new"), calls)
        assertFalse(fanIsOpen())
        // Main and chevron don't share their 48dp: the main part keeps a full target of its own left of the chevron.
        assertTrue("main keeps 48dp beside the chevron", node.touchBoundsInRoot.left - button.left >= min)
    }

    /** The fan's cards, nearest the button first. */
    private fun fanCards(): List<SemanticsNode> = listOf("Voice note", "Photo", "From template", "Quick capture")
        .map { compose.onNode(hasTestTag("dock-fan-card") and hasText(it)).fetchSemanticsNode() }

    /** The split pill's halves meet on the centre line; under the chevron's target, the label's right half still starts a note. */
    @Test fun theLabelUnderTheChevronStillStartsANote() {
        show()
        val d = dock
        val chevron = more.fetchSemanticsNode().touchBoundsInRoot
        assertEquals("the chevron's target starts on the centre line", d.center.x, chevron.left, with(compose.density) { 1.dp.toPx() })
        val y = d.bottom - with(compose.density) { 14.dp.toPx() } // on the label, below the chevron's 48dp
        assertTrue(y > chevron.bottom)
        compose.onRoot().performTouchInput { click(Offset(d.center.x + with(compose.density) { 20.dp.toPx() }, y)) }
        assertEquals(listOf("new"), calls)
        assertFalse(fanIsOpen())
    }

    @Test fun theFanIsAHandOfIndexCardsThatTouchAllAlong() {
        show()
        more.performClick()
        assertEquals(4, compose.onAllNodes(hasTestTag("dock-fan-card")).fetchSemanticsNodes().size)
        val nodes = fanCards()
        val cards = nodes.map { it.boundsInWindow }
        val overlap = with(compose.density) { 12.dp.toPx() }
        for (i in 1 until cards.size) {
            // Each card's foot tucks under the card below it: one continuous backing, no list text between.
            assertTrue("card $i (${cards[i]}) tucks under card ${i - 1} (${cards[i - 1]})", cards[i].bottom - cards[i - 1].top >= overlap - 1f)
            // A tucked card is taller by the overlap, so its face and own touch area keep 56dp.
            assertTrue("card $i keeps a 56dp face", nodes[i].size.height - overlap >= with(compose.density) { 56.dp.toPx() } - 1f)
        }
        // Fanned by their tilts (a tilted card's bounds grow with the angle): not a straight stack.
        assertTrue("the cards are tilted, each its own way", cards.map { it.width.toInt() }.toSet().size > 1)
        // And their margin rules line up: each icon sits left of its card's rule at the same offset, so
        // the icons share one left edge, give or take the tilt.
        val icons = compose.onAllNodes(hasTestTag("dock-fan-icon"), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInWindow }
        val lefts = icons.map { it.center.x }
        assertTrue("the rules line up: icon centres at $lefts", lefts.max() - lefts.min() <= with(compose.density) { 4.dp.toPx() })
        // Quick capture keeps the hint that says what it adds.
        compose.onNode(hasText("Scan text or a code, or jot a task"), useUnmergedTree = true).assertIsDisplayed()
        // Where two cards overlap, a tap starts the one on top (the nearer the button).
        compose.onNodeWithTag("dock-fan-scrim").performTouchInput { click(Offset(cards[0].center.x, cards[0].top + overlap * 2f / 3f)) }
        assertEquals(listOf("voice"), calls)
    }

    private fun fanIconSizes(): List<Float> =
        compose.onAllNodes(hasTestTag("dock-fan-icon"), useUnmergedTree = true).fetchSemanticsNodes().map { with(compose.density) { it.size.width.toDp().value } }

    @Test fun theFanIconsAreTheirNormalSizeAtNormalText() {
        show()
        more.performClick()
        val sizes = fanIconSizes()
        assertEquals(4, sizes.size)
        for (s in sizes) assertEquals(22f, s, 0.5f)
    }

    /** At double text size the fan's icons grow with their labels, up to 1.5x: no 1x icon beside a 2x label. */
    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun theFanIconsGrowWithTheTextUpTo1point5x() {
        show()
        more.performClick()
        val sizes = fanIconSizes()
        assertEquals(4, sizes.size)
        for (s in sizes) assertEquals(33f, s, 0.5f)
    }

    @Test fun holdSlideOntoAWayAndLetGoStartsIt() {
        show()
        newNote.performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(700)
        assertTrue(fanIsOpen())
        val button = primary.fetchSemanticsNode().boundsInWindow
        val target = way("From template").fetchSemanticsNode().boundsInWindow
        primary.performTouchInput {
            moveTo(Offset(target.center.x - button.left, target.center.y - button.top))
            up()
        }
        assertEquals(listOf("template"), calls)
        assertFalse(fanIsOpen())
    }

    @Test fun holdSlideAwayAndLetGoClosesWithoutStartingAnything() {
        show()
        newNote.performTouchInput {
            down(center); advanceEventTime(viewConfiguration.longPressTimeoutMillis + 80)
            moveBy(Offset(-600f, -900f)); up()
        }
        assertTrue(calls.isEmpty())
        assertFalse(fanIsOpen())
    }

    @Test fun tapOnTheScrimClosesTheFan() {
        show()
        newNote.performTouchInput { longClick() }
        assertTrue(fanIsOpen())
        compose.onNodeWithTag("dock-fan-scrim").performTouchInput { click(Offset(width * 0.3f, height * 0.3f)) }
        assertFalse(fanIsOpen())
        assertTrue(calls.isEmpty())
    }

    @Test fun talkBackGetsEachWayAsACustomActionAndALongPressLabel() {
        show()
        val node = newNote.fetchSemanticsNode()
        val custom = node.config[SemanticsActions.CustomActions]
        assertEquals(listOf("Voice note", "Photo", "From template", "Quick capture"), custom.map { it.label })
        assertEquals("More ways to start a note", node.config[SemanticsActions.OnLongClick].label)
        assertEquals(Role.Button, node.config[SemanticsProperties.Role])
        compose.runOnIdle { custom.first { it.label == "Voice note" }.action() }
        compose.runOnIdle { custom.first { it.label == "From template" }.action() }
        assertEquals(listOf("voice", "template"), calls)
        newNote.performSemanticsAction(SemanticsActions.OnLongClick)
        assertTrue(fanIsOpen())
        way("Quick capture").performClick()
        assertEquals(listOf("voice", "template", "capture"), calls)
    }

    @Test fun choosingNotesPutsTheSelectionDockInTheDocksPlace() {
        show(selection = listOf(SampleData.summaries[1].id, SampleData.summaries[2].id))
        assertTrue("no New note while choosing", compose.onAllNodes(hasContentDescription("New note")).fetchSemanticsNodes().isEmpty())
        assertTrue(compose.onAllNodes(hasTestTag("places-dock")).fetchSemanticsNodes().isEmpty())
    }

    // ------------------------------------------------------------------ Nothing floats over the list

    private val many = (1..30).map { i -> SampleData.summaries[i % SampleData.summaries.size].copy(id = "m$i", title = if (i == 30) "The very last note" else "Note $i") }

    private fun cards(): List<SemanticsNode> =
        compose.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag("notes")) and SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
            .fetchSemanticsNodes().filter { it.boundsInRoot.height > 0f }

    private fun assertNothingCoversCards(where: String) {
        val button = newNote.fetchSemanticsNode().boundsInRoot
        val d = dock
        val visible = cards()
        assertTrue("$where: some cards are on screen", visible.size >= 3)
        for (c in visible) {
            val b = c.boundsInRoot
            assertTrue("$where: card $b ends at the dock ($d)", b.bottom <= d.top + 0.5f)
            assertFalse("$where: card $b is clear of New note ($button)", b.overlaps(button))
        }
    }

    @Config(qualifiers = "w360dp-h640dp-hdpi")
    @Test fun noCardIsEverUnderNewNoteAtTheTopMidListOrTheEnd() {
        show(many)
        assertNothingCoversCards("top")
        compose.onNodeWithTag("notes").performScrollToIndex(14)
        compose.onNodeWithTag("notes").performTouchInput { swipeUp(startY = height * 0.7f, endY = height * 0.5f) }
        compose.waitForIdle()
        assertNothingCoversCards("mid-list")
        compose.onNodeWithTag("notes").performScrollToIndex(31)
        repeat(3) { compose.onNodeWithTag("notes").performTouchInput { swipeUp() } }
        compose.waitForIdle()
        assertNothingCoversCards("end")
        val last = compose.onNode(hasText("The very last note") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue("the last card is whole above the dock", last.bottom <= dock.top && last.height > with(compose.density) { 60.dp.toPx() })
    }

    @Config(qualifiers = "w360dp-h640dp-hdpi")
    @Test fun searchResultsAreNeverCovered() {
        show(SampleData.searchResults + many.take(8), SampleData.searching, searchOpen = true)
        compose.onNodeWithTag("notes").performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertNothingCoversCards("search")
    }

    @Test fun theLargeTitleCollapsesOnceTheListIsScrolledPastItsTop() {
        val state = androidx.compose.foundation.lazy.LazyListState()
        compose.setContent { RhyloticTheme { NotesListContent(SampleData.list, SampleData.paged(many), actions, listState = state) } }
        val expanded = compose.onNodeWithTag("notes").fetchSemanticsNode().boundsInRoot.top
        compose.runOnIdle { kotlinx.coroutines.runBlocking { state.scrollToItem(12) } }
        compose.waitForIdle()
        val collapsed = compose.onNodeWithTag("notes").fetchSemanticsNode().boundsInRoot.top
        assertTrue("the list rises as the title settles into the small bar ($expanded -> $collapsed)", collapsed < expanded - with(compose.density) { 40.dp.toPx() })
    }

    @Test fun openingSearchSettlesTheTitleIntoTheSmallBar() {
        show(SampleData.searchResults, SampleData.searching, searchOpen = true)
        val field = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetText)).fetchSemanticsNode().boundsInRoot
        // The expanded large title is 132dp; settled, the small bar is 64dp, and the field sits right under it.
        assertTrue("the search field starts under the small bar (at ${with(compose.density) { field.top.toDp() }})", field.top <= with(compose.density) { 80.dp.toPx() })
        // Closing search lets the title open again from the top of the list.
        compose.onNodeWithContentDescription("Close search").performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetText)).fetchSemanticsNodes().isEmpty())
    }

    @Test fun openingSearchFromTheListAlsoSettlesTheTitle() {
        show()
        compose.onNodeWithContentDescription("Search notes").performClick()
        compose.waitForIdle()
        val field = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetText)).fetchSemanticsNode().boundsInRoot
        assertTrue("the search field starts under the small bar (at ${with(compose.density) { field.top.toDp() }})", field.top <= with(compose.density) { 80.dp.toPx() })
    }

    // ------------------------------------------------------------------ Places dock

    @Test fun everyPlaceHasAVisibleLabelIsATabAndGoesWhereItSays() {
        show()
        for (label in listOf("Notes", "Tasks", "Web", "Settings")) {
            val node = place(label).assertIsDisplayed().fetchSemanticsNode()
            assertEquals("$label is a tab", Role.Tab, node.config[SemanticsProperties.Role])
            assertEquals("$label selected state", label == "Notes", node.config[SemanticsProperties.Selected])
        }
        place("Tasks").performClick()
        place("Web").performClick()
        place("Settings").performClick()
        assertEquals(listOf("tasks", "web", "settings"), calls)
        // The four are one group, so TalkBack says "tab 2 of 4".
        val groups = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(1, groups.size)
    }

    @Test fun theDockMarksWhicheverPlaceIsCurrentAndWorksWithoutAPrimary() {
        var went: Place? = null
        compose.setContent { RhyloticTheme { PlacesDock(current = Place.Web, onPlace = { went = it }) } }
        assertEquals(true, place("Web").fetchSemanticsNode().config[SemanticsProperties.Selected])
        assertEquals(false, place("Notes").fetchSemanticsNode().config[SemanticsProperties.Selected])
        assertTrue(compose.onAllNodes(hasContentDescription("New note")).fetchSemanticsNodes().isEmpty())
        place("Notes").performClick()
        assertEquals(Place.Notes, went)
    }

    @Test fun notesInTheDockLeadsBackToAllNotesFromAFolder() {
        show(state = SampleData.scoped.copy(query = ""))
        place("Notes").performClick()
        assertEquals(listOf("folder:null"), calls)
    }

    @Test fun theTopBarHoldsSearchAndMore() {
        show()
        val bar = with(compose.density) { 132.dp.toPx() } // the large title bar, expanded
        val clickables = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()
            .filter { it.boundsInRoot.height > 0f && it.boundsInRoot.top < bar }
        assertEquals(listOf("Search notes", "More"), clickables.map { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() })
    }

    // ------------------------------------------------------------------ Trash, from every state

    private fun openTrashFromMore() {
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNode(hasText("Trash") and hasClickAction()).performClick()
    }

    @Test fun trashFromTheList() { show(); openTrashFromMore(); assertEquals(listOf("trash"), calls) }

    @Test fun trashWhenTheLibraryIsEmpty() {
        show(emptyList(), SampleData.listEmpty, trashCount = 3)
        openTrashFromMore()
        // The blank page names the trash too, when it holds something.
        compose.onNode(hasText("3 notes in the trash") and hasClickAction()).performClick()
        assertEquals(listOf("trash", "trash"), calls)
    }

    @Test fun trashFromInsideAFolder() { show(SampleData.summaries.take(2), SampleData.scoped.copy(query = "")); openTrashFromMore(); assertEquals(listOf("trash"), calls) }

    @Test fun trashFromAnEmptyFolder() { show(emptyList(), SampleData.scoped.copy(query = "")); openTrashFromMore(); assertEquals(listOf("trash"), calls) }

    @Test fun trashWithATagFilter() { show(SampleData.summaries.take(2), SampleData.tagFiltered); openTrashFromMore(); assertEquals(listOf("trash"), calls) }

    @Test fun trashWhileSearching() { show(SampleData.searchResults, SampleData.searching, searchOpen = true); openTrashFromMore(); assertEquals(listOf("trash"), calls) }

    @Test fun trashWithNothingFound() { show(emptyList(), SampleData.searchNoResults, searchOpen = true); openTrashFromMore(); assertEquals(listOf("trash"), calls) }

    @Test fun moreShowsTheTrashCount() {
        show(trashCount = 7)
        compose.onNodeWithContentDescription("More").performClick()
        compose.onNode(hasText("7"), useUnmergedTree = true).assertIsDisplayed()
    }

    @Test fun tagsAreOfferedOnceInMoreNotAlsoInTheSortMenuOrTheShelf() {
        show()
        assertTrue("no Tags chip on the shelf", compose.onAllNodes(hasText("Tags") and hasClickAction()).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasText("Sort", substring = true) and hasText("Last edited", substring = true) and hasClickAction()).performClick()
        assertTrue(compose.onAllNodes(hasText("Filter by tag…")).fetchSemanticsNodes().isEmpty())
    }

    @Test fun sortStaysReachableAsALabelledControl() {
        show()
        compose.onNode(hasText("Sort", substring = true) and hasText("Last edited", substring = true) and hasClickAction()).performClick()
        compose.onNode(hasText("Title") and hasClickAction()).performClick()
        assertEquals(listOf("sort:TITLE"), calls)
    }

    // ------------------------------------------------------------------ First run

    @Test fun theBlankPageHasOnePrimaryActionTheDocksNewNote() {
        show(emptyList(), SampleData.listEmpty)
        compose.onNode(hasText("A blank page")).assertIsDisplayed()
        compose.onNode(hasText("Tap New note below", substring = true)).assertIsDisplayed()
        assertTrue("no second primary button", compose.onAllNodes(hasText("Write the first note")).fetchSemanticsNodes().isEmpty())
        newNote.performClick()
        assertEquals(listOf("new"), calls)
    }

    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text metrics: the legacy mode measures a letter as a pixel
    @Test fun theBlankPageFitsAndStaysReadableAtDoubleTextSize() {
        show(emptyList(), SampleData.listEmpty)
        val page = compose.onNodeWithTag("blank-page").fetchSemanticsNode().boundsInRoot
        assertTrue("the blank page ($page) ends at the dock ($dock)", page.bottom <= dock.top + 0.5f)
        for (text in listOf("A blank page", "Tap New note below")) {
            val node = compose.onNode(hasText(text, substring = true), useUnmergedTree = true)
            assertWhole(text, node.layout())
        }
        assertTrue(newNote.fetchSemanticsNode().boundsInRoot.inside(dock))
    }

    // ------------------------------------------------------------------ Large text

    /** Whole: no word broken across lines, no line cut off, nothing wider or taller than its box. */
    private fun assertWhole(what: String, l: TextLayoutResult) {
        val text = l.layoutInput.text.text
        val detail = "lines=${l.lineCount} size=${l.size} paragraph=${l.multiParagraph.width}x${l.multiParagraph.height} max=${l.layoutInput.constraints.maxWidth}"
        assertFalse("$what: lines cut off ($detail)", l.multiParagraph.didExceedMaxLines)
        assertTrue("$what: taller than its box ($detail)", l.multiParagraph.height <= l.size.height + 1f)
        for (i in 1 until l.lineCount) {
            val start = l.getLineStart(i)
            assertTrue("$what: a word is broken at line $i ($detail)", start == 0 || text[start - 1].isWhitespace() || text[start].isWhitespace())
        }
        for (i in 0 until l.lineCount) assertTrue("$what: line $i is wider than its box ($detail)", l.getLineRight(i) - l.getLineLeft(i) <= l.size.width + 1f)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    /**
     * At double text size the places' labels grow to at least 1.1x (stopping at 1.3x, like display
     * type) and stay whole, and New note keeps its visible label beside them (the empty list says
     * "Tap New note below"), its name for TalkBack and its 48dp targets. The dock stays one compact row: at most 14% of a
     * 640dp-tall phone, so the list keeps the screen; and New note stays on the centre line.
     */
    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text metrics: the legacy mode measures a letter as a pixel
    @Test fun dockLabelsGrowAndStayWholeAtDoubleTextSize() {
        show()
        assertEquals(2f, compose.density.fontScale)
        val tops = mutableListOf<Float>()
        for (label in listOf("Notes", "Tasks", "Web", "Settings")) {
            val node = compose.onNode(hasText(label) and (hasAnyAncestor(hasTestTag("places-dock"))), useUnmergedTree = true)
            val layout = node.layout()
            assertEquals("$label keeps the meta size in sp", 12.5.sp, layout.layoutInput.style.fontSize)
            val scale = layout.layoutInput.density.fontScale
            // At least 1.1x: past that, on a 360dp phone, the labels would crowd each other and the edges (DockLooksTest).
            assertTrue("$label grows to at least 1.1x and stops at 1.3x (is ${scale}x)", scale >= 1.1f - 1e-3f && scale <= 1.3f + 1e-3f)
            assertEquals("$label on one line", 1, layout.lineCount)
            assertWhole(label, layout)
            tops += node.fetchSemanticsNode().boundsInRoot.top
        }
        assertTrue("every label on one row ($tops)", tops.max() - tops.min() < 2f)
        // New note keeps its visible label (one line, whole, on the places' row), its name for
        // TalkBack and its 48dp target beside the chevron's own.
        val inDock = hasAnyAncestor(hasTestTag("places-dock"))
        val label = compose.onNode(hasText("New note") and inDock, useUnmergedTree = true)
        val l = label.layout()
        assertEquals("NEW NOTE on one line", 1, l.lineCount)
        assertWhole("New note", l)
        assertTrue("NEW NOTE on the places' row", kotlin.math.abs(label.fetchSemanticsNode().boundsInRoot.top - tops.min()) < 2f)
        val main = newNote.fetchSemanticsNode()
        val min = with(compose.density) { 48.dp.toPx() } - 0.5f
        assertTrue("New note is a 48dp target (${main.touchBoundsInRoot})", main.touchBoundsInRoot.width >= min && main.touchBoundsInRoot.height >= min)
        val chevron = more.fetchSemanticsNode().touchBoundsInRoot
        assertTrue("the chevron keeps 48dp", chevron.width >= min && chevron.height >= min)
        assertTrue("main keeps 48dp left of the chevron", chevron.left - main.boundsInRoot.left >= min)
        assertCentred("2.0x")
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot.height
        assertTrue("the dock is ${dock.height / screen * 100}% of the screen", dock.height <= screen * 0.14f)
        val enough = with(compose.density) { 48.dp.toPx() }
        assertTrue("two or more cards show above it", cards().count { it.boundsInRoot.height >= enough && it.boundsInRoot.bottom <= dock.top + 0.5f } >= 2)
    }

    /** At 1.3x, as at every size, New note keeps its visible label. */
    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 1.3f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun newNoteKeepsItsLabelBelowOnePointFiveX() {
        show()
        val inDock = hasAnyAncestor(hasTestTag("places-dock"))
        val l = compose.onNode(hasText("New note") and inDock, useUnmergedTree = true).layout()
        assertEquals(1, l.lineCount)
        assertWhole("New note", l)
        assertCentred("1.3x")
    }

    // ------------------------------------------------------------------ Dock geometry

    private fun cell(label: String) = place(label).fetchSemanticsNode().boundsInRoot

    /** New note's pill is on the dock's centre line (within 2dp), and the places mirror each other in pairs. */
    private fun assertCentred(where: String, mirrored: Boolean = false) {
        val face = compose.onNodeWithTag("dock-primary-face", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val d = dock
        val off = with(compose.density) { (face.center.x - d.center.x).toDp().value }
        assertTrue("$where: New note's pill ($face) is ${off}dp off the dock's centre (${d.center.x})", kotlin.math.abs(off) <= 2f)
        // Balanced at least: the two halves of places are as wide as each other.
        val left = cell("Notes").width + cell("Tasks").width
        val right = cell("Web").width + cell("Settings").width
        assertEquals("$where: the halves", left, right, 1.5f)
        if (mirrored) {
            assertEquals("$where: Notes and Settings are as wide", cell("Notes").width, cell("Settings").width, 1f)
            assertEquals("$where: Tasks and Web are as wide", cell("Tasks").width, cell("Web").width, 1f)
            // And mirrored in place, not just in width.
            assertEquals("$where: Notes and Settings mirror", d.center.x - cell("Notes").center.x, cell("Settings").center.x - d.center.x, 1.5f)
            assertEquals("$where: Tasks and Web mirror", d.center.x - cell("Tasks").center.x, cell("Web").center.x - d.center.x, 1.5f)
        }
    }

    @Test fun newNoteIsOnTheCentreLineAndThePlacesMirrorOnAPhone() { show(); assertCentred("411dp", mirrored = true) }

    @Config(qualifiers = "w360dp-h640dp-hdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun newNoteIsOnTheCentreLineAndThePlacesMirrorOnASmallPhone() { show(); assertCentred("360dp", mirrored = true) }

    /** New note exactly as every place builds it. */
    private val factoryPrimary = com.daffyderp.rhylotic.feature.notes.newNoteDockPrimary(onNew = {}, onVoice = {}, onPhoto = {}, onTemplate = {}, onCapture = {})

    /**
     * On a 1280dp-wide window the dock's paper runs the full width, but its contents sit in a
     * centred group of at most 480dp: every place cell lies inside it, the group is centred on the
     * window, and New note is on the centre line.
     */
    @Config(qualifiers = "w1280dp-h800dp-xlarge-land-mdpi")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun onAWideWindowTheDockKeepsACentredGroup() {
        compose.setContent { RhyloticTheme { PlacesDock(current = Place.Notes, onPlace = {}, primary = factoryPrimary) } }
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertEquals("the paper runs the full width", window.width, dock.width, 1f)
        val group = compose.onNodeWithTag("dock-group", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("the group is 480dp", with(compose.density) { 480.dp.toPx() }, group.width, 1f)
        assertEquals("the group is centred on the window", window.center.x, group.center.x, 1f)
        for (label in listOf("Notes", "Tasks", "Web", "Settings")) {
            val c = cell(label)
            assertTrue("$label's centre (${c.center.x}) lies within the group ($group)", c.center.x > group.left && c.center.x < group.right)
            assertTrue("$label's cell lies within the group", c.left >= group.left - 0.5f && c.right <= group.right + 0.5f)
        }
        assertCentred("1280dp", mirrored = true)
    }

    /** Given the same primary, the places sit at the same x on every place: switching never shifts them. */
    @Config(qualifiers = "w1280dp-h800dp-xlarge-land-mdpi")
    @Test fun thePlacesKeepTheirPositionsOnEveryPlace() {
        var current by androidx.compose.runtime.mutableStateOf(Place.Notes)
        compose.setContent { RhyloticTheme { PlacesDock(current = current, onPlace = {}, primary = factoryPrimary) } }
        fun positions() = listOf("Notes", "Tasks", "Web", "Settings").map { cell(it) } + compose.onNodeWithTag("dock-primary-face", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val first = positions()
        for (p in Place.entries) {
            current = p
            compose.waitForIdle()
            assertEquals("on ${p.label}", first, positions())
        }
    }

    /**
     * At double text size every folder's name is whole (no "Novel dra…"): the chips stay one row,
     * which scrolls to the rest, so the notes still get the first screen.
     */
    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun folderChipsShowWholeNamesAtDoubleTextSize() {
        show()
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        for (name in listOf("Novel drafts", "Reading", "Letters", "New folder")) {
            compose.onNodeWithTag("folder-chips").performScrollToNode(hasText(name))
            val node = compose.onNode(hasText(name) and hasAnyAncestor(hasTestTag("folder-chips")), useUnmergedTree = true)
            val l = node.layout()
            assertWhole(name, l)
            assertEquals("$name on one line", 1, l.lineCount)
            assertFalse("$name is not cut short with an ellipsis", l.isLineEllipsized(0))
            val b = node.fetchSemanticsNode().boundsInRoot
            assertTrue("$name ($b) scrolls fully onto the screen", b.left >= 0f && b.right <= width + 0.5f && b.width >= l.size.width - 1f)
        }
    }

    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text metrics: the legacy mode measures a letter as a pixel
    @Test fun selectionTitleSaysSelectedAndActionsAreLabelledAtDoubleTextSize() {
        show(selection = listOf(SampleData.summaries[1].id, SampleData.summaries[2].id))
        val title = compose.onNode(hasText("2 selected"), useUnmergedTree = true)
        title.assertIsDisplayed()
        assertWhole("title", title.layout())
        for (label in listOf("Pin", "Move", "Tag", "Trash")) {
            val l = compose.onNode(hasText(label) and hasAnyAncestor(hasTestTag("selection-dock")), useUnmergedTree = true).layout()
            assertWhole(label, l)
        }
    }

    // ------------------------------------------------------------------ Selection dock

    @Test fun selectionActionsHaveVisibleLabelsAndAct() {
        show(selection = listOf(SampleData.summaries[1].id, SampleData.summaries[2].id))
        compose.onNode(hasText("2 selected")).assertIsDisplayed()
        fun action(label: String) = compose.onNode(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag("selection-dock")))
        for (label in listOf("Pin", "Move", "Tag", "Trash")) action(label).assertIsDisplayed()
        action("Pin").performClick()
        assertEquals(listOf("pin:2:true"), calls)
    }
}
