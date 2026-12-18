package com.daffyderp.rhylotic.feature.notes

import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EditorTagsTest : EditorTestBase() {
    @Test fun addAndRemoveHandMadeTagsWithoutTouchingInlineOnes() = runTest(dispatcher) {
        val id = repo.createNote(title = "T", body = "text #inline")
        val vm = EditorViewModel(id, isNew = false, notes = repo, appScope = appScope)
        advanceUntilIdle()
        vm.addTag("#Big idea")
        vm.addTag("big-IDEA") // same tag, different case: ignored
        vm.addTag("work")
        advanceUntilIdle()
        assertEquals(listOf("Big-idea", "work"), repo.getNote(id)!!.tags)
        assertEquals(listOf("inline"), repo.getNote(id)!!.inlineTags)

        vm.removeTag("big-idea")
        advanceUntilIdle()
        assertEquals(listOf("work"), repo.getNote(id)!!.tags)
    }

    @Test fun normalizeTagRules() {
        assertEquals("reading-list", normalizeTag("  #reading list "))
        assertEquals("ideas/later", normalizeTag("ideas/later/"))
        assertNull(normalizeTag("2024"))
        assertNull(normalizeTag("#!?"))
    }
}
