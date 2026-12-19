package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.TagSheetContent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class TagRenameUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun eachTagHasARenameButton() {
        var renaming: String? = null
        var picked: String? = null
        compose.setContent { RhyloticTheme { TagSheetContent(SampleData.tags, selected = null, onPick = { picked = it }, onRename = { renaming = it }) } }
        compose.onNodeWithContentDescription("Rename #garden").performClick()
        assertEquals("garden", renaming)
        assertEquals(null, picked) // the pencil doesn't also filter
    }
}
