package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TitleSuggestionTest : RepoTestBase() {
    @Test fun prefixMatchesFirstThenNewestAndWildcardsAreLiteral() = runBlocking {
        repo.createNote(title = "Old garden notes", body = "", now = 1)
        repo.createNote(title = "Garden plan", body = "", now = 2)
        repo.createNote(title = "Gardening", body = "", now = 3)
        repo.createNote(title = "100% rye", body = "", now = 4)
        repo.createNote(title = "100 days", body = "", now = 5)
        val self = repo.createNote(title = "Garden diary", body = "", now = 6)
        repo.trash(repo.createNote(title = "Garden (trashed)", body = "", now = 7))

        assertEquals(listOf("Gardening", "Garden plan", "Old garden notes"), repo.titlesMatching("gard", excludeId = self))
        assertEquals(listOf("100% rye"), repo.titlesMatching("100%"))
    }
}
