package com.daffyderp.rhylotic.core.data

import androidx.paging.testing.asSnapshot
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.datastore.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchPolishTest : RepoTestBase() {
    @Test fun snippetShowsTheMatchEvenDeepInALongNote() = runBlocking {
        val filler = (1..400).joinToString(" ") { "word$it" }
        repo.createNote(title = "Long", body = "$filler and then the **quillwort** appears near the end")
        val item = repo.pagedSearch("quillwort")!!.asSnapshot().single()
        assertTrue(item.preview, "\u0001quillwort\u0002" in item.preview)
        assertTrue("Markdown punctuation is tidied away", "**" !in item.preview)
    }

    @Test fun searchCanBeNarrowedToAFolderTreeOrATag() = runBlocking {
        val garden = repo.createFolder("Garden", null)
        val beds = repo.createFolder("Beds", garden)
        val a = repo.createNote(folderId = beds, title = "A", body = "moss here")
        val b = repo.createNote(title = "B", body = "moss there #wall")
        val c = repo.createNote(folderId = garden, title = "C", body = "moss too")
        val all = repo.pagedSearch("moss")!!.asSnapshot().map { it.id }.toSet()
        assertEquals(setOf(a, b, c), all)
        val inGarden = repo.pagedSearch("moss", SearchScope.InFolder(setOf(garden, beds), "Garden"))!!.asSnapshot().map { it.id }.toSet()
        assertEquals(setOf(a, c), inGarden)
        assertEquals(listOf(b), repo.pagedSearch("moss", SearchScope.WithTag("WALL"))!!.asSnapshot().map { it.id })
    }

    @Test fun savedSearchesKeepTheirOrderWithoutRepeatsUpToTwelve() = runBlocking {
        val settings = SettingsRepository(SettingsStore(ApplicationProvider.getApplicationContext()))
        settings.savedSearches.first().forEach { settings.removeSavedSearch(it) }
        assertTrue(settings.addSavedSearch("tag:novel has:task"))
        assertTrue(settings.addSavedSearch("in:Letters"))
        assertTrue("saving again is fine and changes nothing", settings.addSavedSearch("TAG:NOVEL has:task"))
        assertEquals(listOf("tag:novel has:task", "in:Letters"), settings.savedSearches.first())
        (1..10).forEach { settings.addSavedSearch("s$it") }
        assertEquals(12, settings.savedSearches.first().size)
        assertEquals(false, settings.addSavedSearch("one too many"))
        settings.removeSavedSearch("in:letters")
        assertEquals(11, settings.savedSearches.first().size)
        assertTrue("in:Letters" !in settings.savedSearches.first())
    }

    @Test fun recentSearchesKeepTheNewestFiveWithoutRepeats() = runBlocking {
        val settings = SettingsRepository(SettingsStore(ApplicationProvider.getApplicationContext()))
        settings.clearRecentSearches()
        listOf("moss", "ink", "Moss", "seed", "frost", "cat", "lamp").forEach { settings.addRecentSearch(it) }
        assertEquals(listOf("lamp", "cat", "frost", "seed", "Moss"), settings.recentSearches.first())
    }
}
