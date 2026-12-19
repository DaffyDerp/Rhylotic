package com.daffyderp.rhylotic

import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
}
