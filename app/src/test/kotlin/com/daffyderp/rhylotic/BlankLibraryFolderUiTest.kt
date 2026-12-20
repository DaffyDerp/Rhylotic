package com.daffyderp.rhylotic

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A brand-new library had no way to make a folder before the first note (found writing the e2e journeys). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class BlankLibraryFolderUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aBlankLibraryCanStartWithAFolder() {
        // The blank page's art animates for ever: drive the clock by hand rather than wait for idle.
        compose.mainClock.autoAdvance = false
        compose.setContent { RhyloticTheme { NotesListContent(SampleData.listEmpty, SampleData.paged(emptyList()), NotesListActions()) } }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("New folder").performSemanticsAction(SemanticsActions.OnClick)
        repeat(5) { compose.mainClock.advanceTimeBy(100); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        // The new-folder prompt asks for its name.
        assertTrue("the prompt opened", compose.onAllNodes(hasText("Create", substring = true) or hasText("Folder name", substring = true)).fetchSemanticsNodes().isNotEmpty())
    }
}
