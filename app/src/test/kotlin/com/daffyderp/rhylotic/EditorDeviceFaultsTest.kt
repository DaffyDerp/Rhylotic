package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.editor.LiveMarkdownEditor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Faults the journeys met on an emulator, each held here so the desk tests catch it next time. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class EditorDeviceFaultsTest {
    @get:Rule val compose = createComposeRule()

    /**
     * Choosing Format closes Android's selection menu, which collapses the selection; the page puts
     * it back in the same frame. The screen kept the collapsed one, so Underline marked nothing
     * ("harbour<u></u>", journey 42).
     */
    @Test fun aSelectionPutBackInTheSameFrameReachesTheScreen() {
        var value by mutableStateOf(TextFieldValue("Call the harbour master"))
        compose.setContent { RhyloticTheme { LiveMarkdownEditor(value = value, onValueChange = { value = it }) } }
        compose.runOnUiThread { compose.liveEditor().requestFocus(); compose.liveEditor().setSelection(9, 16) }
        compose.waitForIdle()
        assertEquals(TextRange(9, 16), value.selection)
        compose.runOnUiThread { val v = compose.liveEditor(); v.setSelection(16); v.setDocSelection(9, 16) }
        compose.waitForIdle()
        assertEquals("the screen", TextRange(9, 16), value.selection)
        assertEquals("the page", 9 to 16, compose.liveEditor().let { it.selectionStart to it.selectionEnd })
    }

    /** Note info works its facts out while the sheet slides in; the sheet stayed at the height it began with (journey 43). */
    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun aSheetWhoseContentsGrowWhileItOpensStillShowsThem() {
        var after by mutableStateOf(0)
        compose.setContent {
            RhyloticTheme {
                androidx.compose.runtime.key(after) {
                    com.daffyderp.rhylotic.core.designsystem.RhySheet(onDismissRequest = {}) {
                        var ready by remember { mutableStateOf(false) }
                        LaunchedEffect(Unit) { repeat(after) { withFrameNanos { } }; ready = true }
                        Box(Modifier.fillMaxWidth().height(if (ready) 700.dp else 160.dp).testTag("contents"))
                    }
                }
            }
        }
        val low = mutableListOf<String>()
        for (n in listOf(1, 2, 3, 5, 8, 12, 16, 20, 30, 60)) {
            compose.runOnUiThread { after = n }
            compose.waitForIdle()
            val top = compose.onNodeWithTag("contents").fetchSemanticsNode().positionOnScreen.y / compose.density.density
            if (top > 480f) low += "after $n frames: $top dp"
        }
        assertTrue("left low (of 891 dp): $low", low.isEmpty())
    }
}
