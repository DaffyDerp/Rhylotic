package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.feature.notes.ManuscriptScreen
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The manuscript screen through the real app's database (Robolectric): a new scene in the first
 * chapter, the author and target slip, and the compile sheet's choices kept for next time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class ManuscriptThroughAppTest {
    @get:Rule val compose = createComposeRule()

    private val data get() = ApplicationProvider.getApplicationContext<RhyloticApplication>().data

    private fun settle(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("Timed out")
    }

    private fun has(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(label: String) { compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.OnClick); compose.waitForIdle() }

    @Test fun aSceneInTheFirstChapterTheTargetAndTheCompileChoicesAreKept() {
        val opened = mutableListOf<String>()
        val (book, one) = runBlocking {
            val book = data.notes.createFolder("The Crossing", null)
            data.manuscripts.make(book)
            val one = data.manuscripts.newChapter(book, "One: The night boat")
            val two = data.manuscripts.newChapter(book, "Two: The island")
            data.notes.createNote(folderId = one, title = "The last ferry", body = "The ferry left late.", now = 10)
            data.notes.createNote(folderId = two, title = "The quay", body = "The quay was empty.", now = 20)
            val sealed = data.notes.createNote(folderId = two, title = "Letters", body = "", now = 30)
            data.notes.getNote(sealed)!!.let { data.notes.save(it.copy(lockPayload = "rv1:x")) }
            book to one
        }
        compose.setContent { RhyloticTheme { ManuscriptScreen(book, onBack = {}, onOpenNote = {}, onOpenNewNote = { opened += it }) } }
        settle { has(hasTestTag("new-scene-$one")) }

        // New scene in the first chapter: made there, and opened.
        compose.onNode(hasTestTag("new-scene-$one")).performClick()
        settle { opened.isNotEmpty() }
        assertEquals(one, runBlocking { data.notes.getNote(opened.single())!!.folderId })

        // Author and target, from More.
        compose.onNode(hasContentDescription("More options")).performClick()
        compose.onNodeWithText("Author and target…").performClick()
        settle { has(hasTestTag("manuscript-author-field")) }
        compose.onNode(hasTestTag("manuscript-author-field")).performTextReplacement("Jade Ledbetter")
        compose.onNode(hasTestTag("manuscript-target-field")).performTextReplacement("1,000")
        compose.onNodeWithText("Save").performClick()
        settle { runBlocking { data.manuscripts.plan(book)!!.target } == 1000 }
        assertEquals("Jade Ledbetter", runBlocking { data.manuscripts.plan(book)!!.author })
        settle { has(hasText("% of 1,000", substring = true)) && has(hasTestTag("manuscript-progress-rule")) }
        compose.onNodeWithText("Jade Ledbetter").assertExists()

        // Compile: no title page, scene titles, §, as PDF; the locked scene is warned about first.
        compose.onNode(hasContentDescription("Compile")).performClick()
        settle { has(hasTestTag("compile-sheet")) }
        tap("Title page")
        tap("Scene titles")
        tap("§")
        tap("Print or save as PDF")
        compose.onNodeWithText("1 locked scene will be left out: Letters. Unlock it to include its text.").assertExists()
        tap("Compile anyway")
        settle { runBlocking { data.manuscripts.plan(book)!!.compileFormat } == "pdf" }
        val plan = runBlocking { data.manuscripts.plan(book)!! }
        assertEquals(false to true, plan.titlePage to plan.sceneTitles)
        assertEquals("§", plan.sceneBreak)
        assertEquals("the target is untouched by compiling", 1000, plan.target)

        // Next time the sheet opens with them.
        settle { !has(hasTestTag("compile-sheet")) }
        compose.onNode(hasContentDescription("Compile")).performClick()
        settle { has(hasTestTag("compile-sheet")) }
        val titlePage = compose.onNode(hasText("Title page") and androidx.compose.ui.test.isToggleable(), useUnmergedTree = false).fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        assertEquals(ToggleableState.Off, titlePage)
        val sceneTitles = compose.onNode(hasText("Scene titles") and androidx.compose.ui.test.isToggleable(), useUnmergedTree = false).fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        assertEquals(ToggleableState.On, sceneTitles)
        val mark = compose.onNode(hasText("§") and androidx.compose.ui.test.isToggleable()).fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        assertEquals("the scene break chosen last time", ToggleableState.On, mark)
    }

    @Test fun aChapterFolderOffersItsManuscriptNotANewOne() {
        val opened = mutableListOf<String>(); val made = mutableListOf<String>()
        val folders = listOf(Folder("book", "The Crossing", null, 0, 0), Folder("c1", "One", "book", 0, 1), Folder("res", "Research", "book", 0, 2), Folder("loose", "Recipes", null, 0, 3), Folder("deep", "Notes on one", "c1", 0, 4))
        val manuscripts = setOf("book")
        var at by androidx.compose.runtime.mutableStateOf("c1")
        compose.setContent {
            RhyloticTheme {
                val state = SampleData.list.copy(folders = folders, folderId = at)
                NotesListContent(
                    state, SampleData.paged(emptyList()), NotesListActions(onOpenManuscript = { opened += it }, onMakeManuscript = { made += it }),
                    folderIsManuscript = at in manuscripts,
                    folderManuscript = com.daffyderp.rhylotic.feature.notes.manuscriptAround(at, folders, manuscripts),
                )
            }
        }
        settle { has(hasText("Open the manuscript")) }
        assertTrue("a chapter can't be made a book of its own", !has(hasText("Make a manuscript")))
        compose.onNodeWithText("Open the manuscript").performClick()
        assertEquals(listOf("book"), opened)
        at = "res"
        settle { has(hasText("Open the manuscript")) }
        at = "loose"
        settle { has(hasText("Make a manuscript")) }
        compose.onNodeWithText("Make a manuscript").performClick()
        assertEquals(listOf("loose"), made)
        // A folder inside a chapter isn't part of the book.
        at = "deep"
        settle { has(hasText("Make a manuscript")) }
        at = "book"
        settle { has(hasText("Open as manuscript")) }
    }
}
