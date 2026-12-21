package com.daffyderp.rhylotic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The device journeys find text fields by id (UI Automator reads Compose test tags as resource ids):
 * the editable node itself must carry a tag. A field with no tag of its own answers to
 * "rhy-field-text"; a caller's own tag wins on the field it was given to.
 */
@RunWith(RobolectricTestRunner::class)
class FieldTagTest {
    @get:Rule val compose = createComposeRule()

    private fun editableTags(): List<String?> = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText))
        .fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.TestTag) }

    @Test fun theEditableNodeCarriesATag() {
        compose.setContent {
            RhyloticTheme {
                var a by remember { mutableStateOf("") }
                var b by remember { mutableStateOf("") }
                androidx.compose.foundation.layout.Column {
                    RhyTextField(a, { a = it })
                    RhyTextField(b, { b = it }, modifier = Modifier.testTag("own-tag"))
                }
            }
        }
        assertEquals(listOf("rhy-field-text", "own-tag"), editableTags())
    }
}
