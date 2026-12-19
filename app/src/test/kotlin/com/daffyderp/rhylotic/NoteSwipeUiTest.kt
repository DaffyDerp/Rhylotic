package com.daffyderp.rhylotic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.NoteSummary
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class NoteSwipeUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun swipeRightPinsAndSwipeLeftTrashes() {
        var pinned: NoteSummary? = null
        var trashed: NoteSummary? = null
        compose.setContent { RhyloticTheme { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(onPin = { pinned = it }, onTrash = { trashed = it })) } }
        val first = SampleData.summaries.first { !it.pinned }
        compose.onNodeWithText(first.displayTitle).performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(first.id, pinned?.id)
        assertNull(trashed)
        // Pinning springs back, so the same row can be swiped again.
        compose.onNodeWithText(first.displayTitle).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(first.id, trashed?.id)
    }

    /** A quick flick commits (as everywhere on Android); a short, unhurried drag springs back. */
    @Test fun aShortSlowSwipeDoesNothing() {
        var pinned: NoteSummary? = null
        compose.setContent { RhyloticTheme { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions(onPin = { pinned = it })) } }
        val first = SampleData.summaries.first { !it.pinned }
        compose.onNodeWithText(first.displayTitle).performTouchInput { swipeRight(startX = centerX, endX = centerX + width * 0.12f, durationMillis = 1200) }
        compose.waitForIdle()
        assertNull(pinned)
    }
}
