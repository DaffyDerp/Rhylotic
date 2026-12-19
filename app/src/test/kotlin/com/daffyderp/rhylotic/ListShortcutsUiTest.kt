package com.daffyderp.rhylotic

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A hardware keyboard on the notes list: Ctrl+N, Ctrl+F, Ctrl+/. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class ListShortcutsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun keyboardShortcutsOnTheList() {
        var created = 0
        compose.setContent { RhyloticTheme { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(onCreateNote = { created++ })) } }
        compose.waitForIdle()
        compose.onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.N) } }
        assertEquals(1, created)
        compose.onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.Slash) } }
        compose.waitForIdle()
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasText("Keyboard shortcuts")).fetchSemanticsNodes().isNotEmpty())
    }
}
