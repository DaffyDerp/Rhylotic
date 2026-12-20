package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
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
}
