package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.ManuscriptActions
import com.daffyderp.rhylotic.feature.notes.ManuscriptContent
import com.daffyderp.rhylotic.feature.notes.ManuscriptMode
import com.daffyderp.rhylotic.feature.notes.ManuscriptUi
import com.daffyderp.rhylotic.feature.notes.toManuscript
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The binder and corkboard: chapters and scenes in order, research apart, moving by buttons and TalkBack. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class ManuscriptUiTest {
    @get:Rule val compose = createComposeRule()

    private fun show(actions: ManuscriptActions = ManuscriptActions(), mode: ManuscriptMode = ManuscriptMode.Binder) {
        compose.setContent { RhyloticTheme { ManuscriptContent(ManuscriptUi.Ready(SampleManuscript.state), actions, mode) } }
        compose.waitForIdle()
    }

    @Test fun binderShowsTheBookInOrder() {
        val opened = mutableListOf<String>()
        show(ManuscriptActions(onOpenNote = { opened += it }))
        compose.onNodeWithText("Jade Ledbetter").assertExists()
        val progress = compose.onNode(hasTestTag("manuscript-progress"), useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString()
        assertTrue(progress, progress.contains("% of 90,000") && progress.contains("4 chapters") && progress.contains("6 scenes"))
        // Chapters in the plan's order: the prologue first.
        val tops = listOf("Prologue", "One: The night boat", "Two: The island", "Three: The storm").map { t -> compose.onNode(androidx.compose.ui.test.hasText(t), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top }
        assertEquals(tops.sorted(), tops)
        compose.onNodeWithText("The last ferry").performClick()
        assertEquals(listOf("s1"), opened)
    }

    @Test fun movingAChapterAndASceneByTalkBack() {
        val moves = mutableListOf<String>()
        show(ManuscriptActions(onMoveChapter = { id, to -> moves += "c:$id>$to" }, onMoveScene = { c, id, to -> moves += "s:$c/$id>$to" }))
        fun act(tag: String, label: String) {
            val n = compose.onNode(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNode()
            n.config[SemanticsActions.CustomActions].first { it.label == label }.action()
        }
        compose.runOnUiThread { act("chapter-c1", "Move chapter up") }
        compose.runOnUiThread { act("scene-s2", "Move scene up") }
        assertEquals(listOf("c:c1>0", "s:c1/s2>0"), moves)
        // The first chapter can't move up; the last can't move down.
        val first = compose.onNode(hasTestTag("chapter-pro"), useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        assertEquals(listOf("Move chapter down"), first)
    }

    @Test fun researchIsListedApartAndTheBarMakesChaptersAndScenes() {
        var chapters = 0; val scenes = mutableListOf<String>()
        show(ManuscriptActions(onNewChapter = { chapters++ }, onNewScene = { scenes += it }))
        compose.onNode(androidx.compose.ui.test.hasScrollAction()).performScrollToNode(androidx.compose.ui.test.hasText("Museum interview"))
        compose.onNodeWithText("RESEARCH · Research").assertExists()
        compose.onNodeWithText("New chapter").performClick()
        compose.onNodeWithText("New scene").performClick()
        assertEquals(1, chapters)
        assertEquals("a new scene goes in the last chapter folder", listOf("c3"), scenes)
    }

    @Test fun corkboardCardsShowSynopsisAndStatus() {
        show(mode = ManuscriptMode.Corkboard)
        compose.onNodeWithText("Mara misses the last ferry and takes the night boat instead.").assertExists()
        compose.onNodeWithText("DRAFT", useUnmergedTree = true).let { compose.onAllNodes(androidx.compose.ui.test.hasText("DRAFT"), useUnmergedTree = true).fetchSemanticsNodes().size.let { n -> assertTrue("two draft cards ($n)", n >= 2) } }
        // A scene without a synopsis shows its opening words.
        compose.onNode(hasTestTag("card-s4"), useUnmergedTree = true).assertExists()
    }

    @Test fun moveButtonsShowOnlyWhileRearranging() {
        val moves = mutableListOf<String>()
        show(ManuscriptActions(onMoveChapter = { id, to -> moves += "$id>$to" }))
        assertEquals("quiet rows by default", 0, compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Move chapter up")).fetchSemanticsNodes().size)
        compose.onNode(androidx.compose.ui.test.hasContentDescription("More options")).performClick()
        compose.onNodeWithText("Rearrange chapters and scenes").performClick()
        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Move chapter down"))[0].performClick()
        assertEquals(listOf("pro>1"), moves)
        compose.onNodeWithText("Done").performClick()
        assertEquals(0, compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Move chapter up")).fetchSemanticsNodes().size)
    }

    @Test fun compileSheetHandsOverFormatAndOptions() {
        var got: Pair<com.daffyderp.rhylotic.feature.notes.CompileFormat, com.daffyderp.rhylotic.feature.notes.CompileOptions>? = null
        compose.setContent { RhyloticTheme { ManuscriptContent(ManuscriptUi.Ready(SampleManuscript.state), ManuscriptActions(onCompile = { f, o -> got = f to o }), initialCompileOpen = true) } }
        compose.waitForIdle()
        val click = { label: String -> compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.OnClick); compose.waitForIdle() }
        compose.onNodeWithText("Compile The Crossing").assertExists()
        compose.onNodeWithText("research left out", substring = true).assertExists()
        click("EPUB")
        click("Scene titles")
        click("* * *")
        click("Save EPUB file")
        assertEquals(com.daffyderp.rhylotic.feature.notes.CompileFormat.Epub, got?.first)
        assertEquals(com.daffyderp.rhylotic.feature.notes.CompileOptions(sceneTitles = true, sceneBreak = "* * *", titlePage = true), got?.second)
    }

    @Test fun theBinderCompilesInOrderWithoutResearch() {
        val m = SampleManuscript.state.toManuscript()
        assertEquals("The Crossing", m.title)
        assertEquals("Jade Ledbetter", m.author)
        assertEquals(listOf("Prologue", "One: The night boat", "Two: The island", "Three: The storm"), m.chapters.map { it.title })
        assertEquals(listOf("The last ferry", "On deck"), m.chapters[1].scenes.map { it.title })
        assertTrue("research isn't compiled", m.chapters.flatMap { it.scenes }.none { it.title == "Tide tables" })
        val html = com.daffyderp.rhylotic.feature.notes.ManuscriptExport.html(m)
        assertTrue("front matter left out of the book", !html.contains("synopsis:") && html.contains("The ferry left late"))
    }

    // ---------- dragging ----------

    private fun bounds(tag: String) = compose.onNode(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    private val board get() = bounds("manuscript-board").topLeft
    /** A point on [tag] in the board's coordinates; [fx], [fy] are fractions of its width and height. */
    private fun on(tag: String, fx: Float = 0.5f, fy: Float = 0.5f) = bounds(tag).let { androidx.compose.ui.geometry.Offset(it.left + it.width * fx, it.top + it.height * fy) } - board
    private fun touch(block: androidx.compose.ui.test.TouchInjectionScope.() -> Unit) { compose.onNode(hasTestTag("manuscript-board")).performTouchInput(block); compose.waitForIdle() }
    private fun longPress(tag: String) { val at = on(tag); touch { down(at) }; compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle() }
    private fun exists(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private class Moves { val log = mutableListOf<String>() }
    private fun recording(m: Moves) = ManuscriptActions(
        onOpenNote = { m.log += "open:$it" },
        onMoveChapter = { id, to -> m.log += "chapter:$id>$to" },
        onMoveScene = { c, id, to -> m.log += "scene:$c/$id>$to" },
        onMoveSceneTo = { from, id, into, to -> m.log += "across:$from/$id>$into@$to" },
    )

    @Test fun aCardDraggedIntoAnotherChapterLandsWhereItIsDropped() {
        val m = Moves()
        show(recording(m), ManuscriptMode.Corkboard)
        longPress("card-s1")
        assertTrue("lifted: the card rides under the finger", exists("manuscript-lifted") && exists("lifted-card-s1"))
        assertTrue("and its place is a gap", exists("manuscript-gap"))
        // Over the right half of "Ada's bowl", the second card of chapter two: after it.
        touch { moveTo(on("card-s3")) }
        touch { moveTo(on("card-s4", fx = 0.8f)) }
        val gap = bounds("manuscript-gap"); val s4 = bounds("card-s4")
        assertTrue("the gap opens after the card it passed ($gap, $s4)", gap.left > s4.left || gap.top > s4.top)
        assertTrue("nothing saved while dragging", m.log.isEmpty())
        touch { up() }
        assertEquals(listOf("across:c1/s1>c2@2"), m.log)
        assertTrue("dropped: no lifted card, no gap", !exists("manuscript-lifted") && !exists("manuscript-gap"))
        // The new order shows at once, before the database answers.
        assertTrue("the card sits in chapter two now", bounds("card-s1").top > bounds("chapter-c2").bottom)
    }

    @Test fun aCardDraggedWithinItsChapterReordersIt() {
        val m = Moves()
        show(recording(m), ManuscriptMode.Corkboard)
        longPress("card-s2")
        touch { moveTo(on("card-s1", fx = 0.2f)) }
        touch { up() }
        assertEquals(listOf("scene:c1/s2>0"), m.log)
        assertTrue(bounds("card-s2").left < bounds("card-s1").left || bounds("card-s2").top < bounds("card-s1").top)
    }

    @Test fun tappingACardStillOpensItAndALongPressWithoutAMoveChangesNothing() {
        val m = Moves()
        show(recording(m), ManuscriptMode.Corkboard)
        compose.onNode(hasTestTag("card-s1"), useUnmergedTree = true).performClick()
        assertEquals(listOf("open:s1"), m.log)
        m.log.clear()
        longPress("card-s1")
        touch { up() }
        assertEquals("lifted and put back: no move, and the card doesn't open", emptyList<String>(), m.log)
    }

    @Test fun binderGripDragsASceneIntoAnotherChapter() {
        val m = Moves()
        show(recording(m))
        val from = on("grip-scene-s3")
        // The grip lifts at once, no long press.
        touch { down(from); moveBy(androidx.compose.ui.geometry.Offset(0f, -30f)) }
        assertTrue(exists("lifted-scene-s3"))
        touch { moveTo(on("chapter-c1", fy = 0.4f)) }
        touch { up() }
        assertEquals("over a chapter's heading: first in that chapter", listOf("across:c2/s3>c1@0"), m.log)
    }

    @Test fun binderChapterLiftsWithItsScenesAndMoves() {
        val m = Moves()
        show(recording(m))
        longPress("chapter-c2")
        assertTrue(exists("lifted-chapter-c2"))
        assertTrue("its scenes go with it", !exists("scene-s3") && !exists("scene-s4"))
        touch { moveTo(on("chapter-c1", fy = 0.1f)) }
        touch { up() }
        assertEquals(listOf("chapter:c2>1"), m.log)
        assertTrue(bounds("chapter-c2").top < bounds("chapter-c1").top)
    }

    @Test fun talkBackMovesAScene_toTheNeighbouringChapters() {
        val m = Moves()
        show(recording(m))
        fun act(tag: String, label: String) = compose.runOnUiThread {
            compose.onNode(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }.action()
        }
        act("scene-s2", "Move scene to the next chapter")
        act("scene-s3", "Move scene to the previous chapter")
        assertEquals(listOf("across:c1/s2>c2@0", "across:c2/s3>c1@2"), m.log)
        val first = compose.onNode(hasTestTag("scene-s1"), useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
        assertTrue("the first chapter folder has none before it: $first", "Move scene to the previous chapter" !in first)
    }
}
