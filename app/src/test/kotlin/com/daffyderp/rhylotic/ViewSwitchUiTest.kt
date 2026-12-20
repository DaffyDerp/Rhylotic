package com.daffyderp.rhylotic

import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The editor says in words which view it is in: Write or Read, side by side. */
// One graphics mode for the whole class: Robolectric loads its native libraries once per JVM, so a
// class mixing modes fails in whichever mode comes second.
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class ViewSwitchUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun writeAndReadAreLabelledAndSwitch() {
        var asked: Boolean? = null
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = false), emptyList(), emptyList(), EditorActions(onFormatted = { asked = it })) } }
        compose.onNodeWithText("Write").assertIsOn()
        compose.onNodeWithText("Read").assertIsOff()
        // Compact: the menu still fits beside it.
        val w = compose.onNode(androidx.compose.ui.test.hasTestTag("view-switch")).fetchSemanticsNode().boundsInRoot.width / compose.density.density
        org.junit.Assert.assertTrue("switch is ${w}dp wide", w < 140f)
        compose.onNode(androidx.compose.ui.test.hasContentDescription("More options")).assertExists()
        compose.onNodeWithText("Read").performClick()
        assertEquals(true, asked)
    }

    /**
     * At double text size on a 360dp phone, back, undo, redo, the switch and the menu share one row
     * without touching: each control's bounds clear its neighbour's, all inside the window.
     */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-hdpi", fontScale = 2.0f)
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun theTopBarFitsAt2xOnASmallPhone() {
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = false), emptyList(), emptyList(), EditorActions()) } }
        fun b(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onNode(m).fetchSemanticsNode().boundsInRoot
        val row = listOf(
            b(androidx.compose.ui.test.hasContentDescription("Back to notes")),
            b(androidx.compose.ui.test.hasContentDescription("Undo")),
            b(androidx.compose.ui.test.hasContentDescription("Redo")),
            b(androidx.compose.ui.test.hasTestTag("view-switch")),
            b(androidx.compose.ui.test.hasContentDescription("More options")),
        )
        // The window's root (the editor's header is a second root inside the native scroll view).
        val window = compose.onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().maxBy { it.boundsInRoot.height }.boundsInRoot
        row.zipWithNext().forEach { (a, c) -> org.junit.Assert.assertTrue("$a ends before $c starts", a.right <= c.left + 0.5f) }
        org.junit.Assert.assertTrue("all inside the window", row.first().left >= -0.5f && row.last().right <= window.right + 0.5f)
    }
}
