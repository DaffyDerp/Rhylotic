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

    @Test fun theFanIsAHandOfSeparateIndexCards() {
        show()
        more.performClick()
        val cards = compose.onAllNodes(hasTestTag("dock-fan-card")).fetchSemanticsNodes().map { it.boundsInWindow }
        assertEquals(4, cards.size)
        // Separate slips of paper, not rows on one sheet: none overlaps the next.
        for (i in cards.indices) for (j in cards.indices) if (i < j) assertFalse("cards $i and $j overlap", cards[i].overlaps(cards[j]))
        // Fanned: not all on one straight edge.
        assertTrue("the cards are nudged off one line", cards.map { it.center.x.toInt() }.toSet().size > 1)
        // Quick capture keeps the hint that says what it adds.
        compose.onNode(hasText("Scan text or a code, or jot a task"), useUnmergedTree = true).assertIsDisplayed()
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
     * At double text size the dock's labels grow (up to 1.3x, like display type) and stay whole,
     * and the dock stays one compact row: at most 14% of a 640dp-tall phone, so the list keeps the screen.
     */
    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE) // real text metrics: the legacy mode measures a letter as a pixel
    @Test fun dockLabelsGrowAndStayWholeAtDoubleTextSize() {
        show()
        assertEquals(2f, compose.density.fontScale)
        val tops = mutableListOf<Float>()
        for (label in listOf("Notes", "Tasks", "Web", "Settings", "New note")) {
            val node = compose.onNode(hasText(label) and (hasAnyAncestor(hasTestTag("places-dock"))), useUnmergedTree = true)
            val layout = node.layout()
            assertEquals("$label keeps the meta size in sp", 12.5.sp, layout.layoutInput.style.fontSize)
            val scale = layout.layoutInput.density.fontScale
            assertTrue("$label grows past normal size but stops at 1.3x (is ${scale}x)", scale > 1.05f && scale <= 1.3f + 1e-3f)
            assertEquals("$label on one line", 1, layout.lineCount)
            assertWhole(label, layout)
            tops += node.fetchSemanticsNode().boundsInRoot.top
        }
        assertTrue("every label on one row ($tops)", tops.max() - tops.min() < 2f)
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot.height
        assertTrue("the dock is ${dock.height / screen * 100}% of the screen", dock.height <= screen * 0.14f)
        val enough = with(compose.density) { 48.dp.toPx() }
        assertTrue("two or more cards show above it", cards().count { it.boundsInRoot.height >= enough && it.boundsInRoot.bottom <= dock.top + 0.5f } >= 2)
    }

    /**
     * At double text size every folder's name is whole (no "Garden jour…"): the chips stay one row,
     * which scrolls to the rest, so the notes still get the first screen.
     */
    @Config(qualifiers = "w360dp-h640dp-hdpi", fontScale = 2f)
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test fun folderChipsShowWholeNamesAtDoubleTextSize() {
        show()
        val width = compose.onRoot().fetchSemanticsNode().boundsInRoot.width
        for (name in listOf("Garden journal", "Reading", "Letters", "New folder")) {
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
