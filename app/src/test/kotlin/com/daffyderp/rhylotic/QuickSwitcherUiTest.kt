package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.feature.notes.PaletteCommand
import com.daffyderp.rhylotic.feature.notes.QuickSwitcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Ctrl+P: go to a note by a few letters, create one, or run a command after `>`. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class QuickSwitcherUiTest {
    @get:Rule val compose = createComposeRule()

    private val notes = listOf("1" to "Chapter 12 — The storm", "2" to "Storm notes", "3" to "Characters", "4" to "The ferry")

    @Test fun goesToTheBestMatchOnEnter() {
        var opened: String? = null; var dismissed = false
        compose.setContent { RhyloticTheme { QuickSwitcher(notes, emptyList(), { opened = it }, {}, { dismissed = true }) } }
        compose.onNodeWithTag("switcher-field").performTextInput("storm")
        compose.onNodeWithTag("switcher-row-0").assertExists()
        compose.onNodeWithTag("switcher-field").performImeAction()
        assertEquals("2", opened)
        assertEquals(true, dismissed)
    }

    @Test fun createsANoteThatDoesNotExist() {
        var created: String? = null
        compose.setContent { RhyloticTheme { QuickSwitcher(notes, emptyList(), {}, { created = it }, {}) } }
        compose.onNodeWithTag("switcher-field").performTextInput("Ada's letters")
        compose.onNodeWithText("Create “Ada's letters”").performClick()
        assertEquals("Ada's letters", created)
    }

    @Test fun commandsAfterAChevron() {
        var ran = ""
        val commands = listOf(PaletteCommand("New note", RhyIcons.Quill, "Ctrl N") { ran = "new" }, PaletteCommand("Settings", RhyIcons.Settings) { ran = "settings" })
        compose.setContent { RhyloticTheme { QuickSwitcher(notes, commands, {}, {}, {}) } }
        compose.onNodeWithTag("switcher-field").performTextReplacement(">set")
        compose.onNodeWithText("Settings").performClick()
        assertEquals("settings", ran)
    }
}
