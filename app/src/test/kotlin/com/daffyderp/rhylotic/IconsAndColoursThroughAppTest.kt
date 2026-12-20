package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.daffyderp.rhylotic.core.model.NoteLooks
import com.daffyderp.rhylotic.core.model.NoteTint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Icons and colours through the real app: a note's More → Icon and colour… writes `icon:` and
 * `color:` into its front matter and its card in the list wears the mark; a folder chip's long
 * press → Icon and colour… gives the folder its own, shown on its chip.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class IconsAndColoursThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    /** A choice in a slip or sheet: scrolled into view, then chosen through its click action. */
    private fun choose(desc: String) {
        app.settle("the choice $desc") { app.hasMerged(hasContentDescription(desc) and hasClickAction()) }
        val n = compose.onAllNodes(hasContentDescription(desc) and hasClickAction())[0]
        runCatching { n.performScrollTo() }
        n.performSemanticsAction(SemanticsActions.OnClick)
        app.idle(100)
    }

    @Test fun aNoteGetsAnIconAndColourShownOnItsCard() {
        foldHome(compose.activity) // the list's own cards, not the home's
        val id = runBlocking { app.data.settings.setOnboarded(true); app.data.notes.createNote(title = "Harbour lights", body = "The lamps along the quay.") }
        app.settle("the list") { app.hasMerged(hasText("Harbour lights", substring = true) and hasClickAction()) }
        app.tap(hasText("Harbour lights", substring = true) and hasClickAction())
        app.settle("the note") { app.has(hasContentDescription("More options")) }
        app.menu("Icon and colour…")
        app.settle("the slip") { app.has(hasTestTag("looks-slip")) }
        choose("Icon Lightbulb")
        choose("Colour Sage")
        assertTrue("the preview names the choice", app.shows("Lightbulb · Sage"))
        app.tap(hasTestTag("looks-done"))
        app.settle("the slip to go and the note to save") {
            !app.has(hasTestTag("looks-slip")) && runBlocking { app.data.notes.getNote(id)!!.body.let { NoteLooks.read(it).icon == "lightbulb" && NoteLooks.read(it).color == "sage" } }
        }
        // The words are untouched; only the front matter was added.
        assertTrue(runBlocking { app.data.notes.getNote(id)!!.body.endsWith("The lamps along the quay.") })
        app.back()
        app.settle("the card wearing its mark") { app.has(hasTestTag("look:lightbulb:sage")) }
    }

    @Test fun aFolderGetsAnIconAndColourShownOnItsChip() {
        foldHome(compose.activity) // the list's own cards, not the home's
        val folder = runBlocking { app.data.settings.setOnboarded(true); app.data.notes.createNote(title = "Loose note"); app.data.notes.createFolder("Letters", null) }
        app.settle("the folder chip") { app.hasMerged(hasText("Letters") and hasClickAction()) }
        compose.onAllNodes(hasText("Letters") and hasClickAction())[0].performTouchInput { longClick() }
        app.idle(300)
        app.settle("the chip's menu") { app.has(hasText("Icon and colour…")) }
        compose.onAllNodes(hasText("Icon and colour…") and hasClickAction()).let { it[it.fetchSemanticsNodes().size - 1] }.performSemanticsAction(SemanticsActions.OnClick)
        app.idle(300)
        app.settle("the sheet") { app.has(hasTestTag("folder-looks")) }
        choose("Icon Quill")
        choose("Colour Plum")
        compose.onAllNodes(hasTestTag("folder-looks-done"))[0].let { runCatching { it.performScrollTo() }; it.performSemanticsAction(SemanticsActions.OnClick) }
        app.idle(500)
        app.settle("the folder saved") { runBlocking { app.data.notes.folderList.first().single { it.id == folder }.let { it.icon == "quill" && it.color == NoteTint.PLUM.index } } }
        app.settle("the chip wearing its mark") { app.has(hasTestTag("look:quill:plum")) }
        assertEquals("quill", runBlocking { app.data.notes.folderList.first().single { it.id == folder }.icon })
    }
}
