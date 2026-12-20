package com.daffyderp.rhylotic

import android.view.ActionMode
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
 * The text selection menu through the real app: with words selected, the floating menu holds the
 * writing tools (Format, Link to a note, Make it a task, Comment, Copy as Markdown, Search for it)
 * and each does what it says to the words chosen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class SelectionMenuThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private val start = "Buy **fresh** bread\nCall the harbour master"

    /** A stand-in for the platform's floating action mode (it only needs to be finished). */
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

    /** The selection menu the platform would show now: its items, and a way to choose one. */
    private fun menu(): Pair<RoboMenu, (String) -> Unit> {
        val v = compose.liveEditor()
        val menu = RoboMenu(compose.activity)
        val mode = Mode()
        compose.runOnUiThread { v.customSelectionActionModeCallback!!.onCreateActionMode(mode, menu) }
        return menu to { title: String ->
            val item: MenuItem = (0 until menu.size()).map { menu.getItem(it) }.first { it.title == title }
            compose.runOnUiThread { v.customSelectionActionModeCallback!!.onActionItemClicked(mode, item) }
            app.idle(200)
        }
    }

    private fun write() { app.pastWelcome(); app.newNote("Errands"); app.type(start); app.settle("typed") { app.text() == start } }

    @Test fun theMenuHoldsTheWritingTools() {
        write()
        app.select("fresh")
        val (m, _) = menu()
        val titles = (0 until m.size()).map { m.getItem(it).title.toString() }
        assertEquals(listOf("Format", "Look up", "Link to a note", "Make it a task", "Comment", "Copy as Markdown", "Search for it"), titles)
    }

    @Test fun copyLinkTaskAndFormatActOnTheSelection() {
        write()
        // Copy as Markdown: the visible words, with the bold's marks they cut into.
        app.select("fresh** bread")
        menu().second("Copy as Markdown")
        val clip = compose.activity.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        assertEquals("**fresh** bread", clip)
        assertEquals("copying changes nothing", start, app.text())

        app.select("harbour master")
        menu().second("Link to a note")
        assertEquals("Buy **fresh** bread\nCall the [[harbour master]]", app.text())
        app.undo()
        app.settle("one step") { app.text() == start }

        app.select("Buy **fresh** bread\nCall")
        menu().second("Make it a task")
        assertEquals("- [ ] Buy **fresh** bread\n- [ ] Call the harbour master", app.text())
        app.undo()
        app.settle("one step") { app.text() == start }

        // Format: its slip over the format bar; Underline acts on the words still selected.
        app.select("harbour")
        menu().second("Format")
        app.settle("the Format slip") { app.has(hasTestTag("format-slip")) }
        app.tap(hasText("Underline") and androidx.compose.ui.test.hasClickAction())
        assertEquals("Buy **fresh** bread\nCall the <u>harbour</u> master", app.text())
    }

    @Test fun searchForItSearchesEveryNote() {
        write()
        app.select("harbour master")
        menu().second("Search for it")
        app.settle("the notes list searching for the words") { !app.has(hasContentDescription("Note text")) && app.has(hasText("harbour master")) }
    }
}
