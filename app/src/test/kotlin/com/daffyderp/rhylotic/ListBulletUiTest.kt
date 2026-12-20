package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.editor.LIST_BULLET
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A bullet list looks the same in Read as in Write: Read drew an en dash where Write draws a dot. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class ListBulletUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun readUsesWritesBullet() {
        assertEquals("\u2022", LIST_BULLET)
        compose.setContent {
            RhyloticTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    EditorContent(SampleData.editorFormatted.copy(title = "List", body = "Packing:\n\n- oilskin\n- tide tables", formatted = true), emptyList(), emptyList(), EditorActions())
                }
            }
        }
        compose.waitForIdle()
        assertEquals("two dots", 2, compose.onAllNodes(hasText(LIST_BULLET)).fetchSemanticsNodes().size)
        assertTrue("no en dash bullets", compose.onAllNodes(hasText("\u2013")).fetchSemanticsNodes().isEmpty())
    }
}
