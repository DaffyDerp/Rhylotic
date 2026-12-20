package com.daffyderp.rhylotic

import android.view.ActionMode
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.fakes.RoboMenu

/**
 * The dictionary and thesaurus through the real app: select a word, Look up in the selection menu,
 * its definitions and synonyms (offline, from the asset the app ships), a synonym tapped takes the
 * word's place as one Undo step, keeping its capital and the punctuation round it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class LookUpThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private class Mode : ActionMode() {
        override fun setTitle(title: CharSequence?) {}
        override fun setTitle(resId: Int) {}
        override fun setSubtitle(subtitle: CharSequence?) {}
        override fun setSubtitle(resId: Int) {}
        override fun setCustomView(view: View?) {}
        override fun invalidate() {}
        override fun finish() {}
        override fun getMenu(): Menu? = null
        override fun getTitle(): CharSequence? = null
        override fun getSubtitle(): CharSequence? = null
        override fun getCustomView(): View? = null
        override fun getMenuInflater(): MenuInflater? = null
    }

    /** Chooses [title] from the selection menu the platform would show now. */
    private fun selectionMenu(title: String) {
        val v = compose.liveEditor()
        val menu = RoboMenu(compose.activity)
        val mode = Mode()
        compose.runOnUiThread { v.customSelectionActionModeCallback!!.onCreateActionMode(mode, menu) }
        val item: MenuItem = (0 until menu.size()).map { menu.getItem(it) }.first { it.title == title }
        compose.runOnUiThread { v.customSelectionActionModeCallback!!.onActionItemClicked(mode, item) }
        app.idle(200)
    }

    /** Scrolls the sheet to [t], waiting for the look-up (it runs off the main thread). */
    private fun row(t: String) {
        app.settle("“$t” in the sheet") { runCatching { compose.onNodeWithTag("look-up").performScrollToNode(hasText(t, substring = true)) }.isSuccess }
    }

    @Test fun lookUpAWordAndPutASynonymInItsPlace() {
        app.pastWelcome()
        app.newNote("Letters")
        val start = "She was Happy, at last."
        app.type(start)
        app.settle("typed") { app.text() == start }
        // A long press would select the word; the menu's Look up takes it without its comma.
        app.select("Happy,")
        selectionMenu("Look up")
        app.settle("the look-up sheet") { app.has(hasTestTag("look-up")) }
        row("Enjoying or showing or marked by joy or pleasure.")
        assertTrue(app.shows("“a happy smile”"))
        assertTrue("the word as the dictionary has it", app.has(hasTestTag("look-up-word") and hasText("happy")))
        row("Opposite"); assertTrue(app.shows("unhappy"))
        assertTrue(app.shows(com.daffyderp.rhylotic.feature.notes.dictionary.Dictionary.CREDIT))
        // "glad" for "Happy": capitalised as the word it replaces, the comma kept.
        row("glad")
        val chip = compose.onAllNodes(hasText("glad") and hasClickAction())
        chip[chip.fetchSemanticsNodes().size - 1].performSemanticsAction(SemanticsActions.OnClick)
        app.idle(500)
        app.settle("the synonym in place") { app.text() == "She was Glad, at last." }
        assertTrue("the sheet closed", !app.has(hasTestTag("look-up")))
        // One Undo step takes it back.
        app.undo()
        app.settle("undone") { app.text() == start }
        assertEquals(start, app.text())
    }

    @Test fun aFormOfAWordFindsItsBaseAndNothingFoundOffersNearbyWords() {
        app.pastWelcome()
        app.newNote("Boats")
        app.type("The geese flew over the harbur.")
        app.settle("typed") { app.text().endsWith("harbur.") }
        app.select("geese")
        selectionMenu("Look up")
        app.settle("goose") { app.has(hasTestTag("look-up-word") and hasText("goose")) }
        row("From “geese”.")
        app.closeSheet()
        app.select("harbur")
        selectionMenu("Look up")
        row("Not in the dictionary")
        assertTrue(app.has(hasTestTag("look-up-word") and hasText("harbur")))
        row("NEARBY")
        // A nearby word looks itself up here (nothing in the note changes).
        val near = compose.onAllNodes(hasText("harbour") and hasClickAction())
        near[near.fetchSemanticsNodes().size - 1].performSemanticsAction(SemanticsActions.OnClick)
        app.settle("harbour looked up") { app.has(hasTestTag("look-up-word") and hasText("harbour")) }
        assertTrue(app.text().endsWith("harbur."))
    }
}
