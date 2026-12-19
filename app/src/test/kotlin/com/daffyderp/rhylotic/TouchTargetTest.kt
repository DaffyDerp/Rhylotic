package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.daffyderp.rhylotic.feature.settings.SettingsContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every clickable thing on the main screens offers at least a 48dp touch target. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-hdpi")
class TouchTargetTest {
    @get:Rule val compose = createComposeRule()

    private fun assertAllClickablesAtLeast48dp(screen: String) {
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick), useUnmergedTree = false).fetchSemanticsNodes()
        assertTrue("$screen has clickables", nodes.isNotEmpty())
        val density = compose.density
        // Nodes scrolled out of view report 0x0 bounds; they are measured by the tall-screen test instead.
        val laidOut = nodes.filter { it.touchBoundsInRoot.width > 0f && it.touchBoundsInRoot.height > 0f }
        val small = laidOut.filter { node ->
            val minPx = with(density) { 48.dp.toPx() } - 0.5f
            // touchBoundsInRoot includes the minimum interactive size Material adds around small controls.
            node.touchBoundsInRoot.height < minPx || node.touchBoundsInRoot.width < minPx
        }
        assertTrue(
            "$screen: touch targets under 48dp: " + small.joinToString { n ->
                "${n.config.toString().take(80)} ${with(density) { n.touchBoundsInRoot.width.toDp() }}x${with(density) { n.touchBoundsInRoot.height.toDp() }}"
            },
            small.isEmpty(),
        )
    }

    @Test fun notesList() {
        compose.setContent { RhyloticTheme { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()) } }
        assertAllClickablesAtLeast48dp("notes list")
    }

    /** Tall screen so the whole note, including "Linked from", is laid out and measured. */
    @Config(qualifiers = "w360dp-h1800dp-hdpi")
    @Test fun editorFormattedWithTasksAndLinks() {
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorFormatted, SampleData.backlinks, emptyList(), EditorActions()) } }
        assertAllClickablesAtLeast48dp("editor")
    }

    @Test fun webWithSelection() {
        compose.setContent { RhyloticTheme { com.daffyderp.rhylotic.feature.web.WebContent(SampleData.webLoaded(), focusId = "w1") } }
        assertAllClickablesAtLeast48dp("web")
    }

    @Test fun settings() {
        compose.setContent { RhyloticTheme { SettingsContent(UserSettings(), "0.1") } }
        assertAllClickablesAtLeast48dp("settings")
    }
}
