package com.daffyderp.rhylotic.core.data

import androidx.paging.testing.asSnapshot
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchOperatorsRepoTest : RepoTestBase() {
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 3_600_000

    @Test fun operatorsNarrowTheTextSearch() = runBlocking {
        val novel = repo.createFolder("Novel drafts", null)
        val part = repo.createFolder("Part one", novel)
        val a = repo.createNote(folderId = part, title = "Chapter 1", body = "The storm came in. #novel/draft\n- [ ] fix the ending")
        val b = repo.createNote(folderId = novel, title = "Storm notes", body = "Storm research, see [[Chapter 1]] #research")
        val c = repo.createNote(title = "Letters", body = "A storm on the coast. - [x] posted\n![Gull|50](att:g1)")

        assertEquals(setOf(a, b, c), repo.rankedSearchIds("storm").toSet())
        assertEquals(listOf(a), repo.rankedSearchIds("storm tag:novel"))
        assertEquals(listOf(a), repo.rankedSearchIds("storm #NOVEL"))
        assertEquals(setOf(a, c), repo.rankedSearchIds("storm -#research").toSet())
        assertEquals(setOf(a, b), repo.rankedSearchIds("storm folder:\"novel drafts\"").toSet())
        assertEquals(listOf(a), repo.rankedSearchIds("storm in:\"Part one\""))
        assertEquals(listOf(b), repo.rankedSearchIds("title:storm"))
        assertEquals(setOf(b, c), repo.rankedSearchIds("storm -ending").toSet())
        assertEquals(listOf(a), repo.rankedSearchIds("has:task"))
        assertEquals(listOf(c), repo.rankedSearchIds("has:done"))
        assertEquals(listOf(c), repo.rankedSearchIds("has:image"))
        assertEquals(listOf(b), repo.rankedSearchIds("has:link"))
    }

    @Test fun onlyOperatorsListNewestFirst() = runBlocking {
        val old = repo.createNote(title = "Old", body = "x", now = day(2026, 11, 2))
        val mid = repo.createNote(title = "Mid", body = "x", now = day(2026, 12, 10))
        val new = repo.createNote(title = "New", body = "x", now = day(2026, 12, 18))
        repo.setPinned(old, true); repo.setPinned(new, true)
        assertEquals(listOf(new, old), repo.rankedSearchIds("is:pinned"))
        assertEquals(listOf(new, mid), repo.rankedSearchIds("after:2026-12-01"))
        assertEquals(listOf(old), repo.rankedSearchIds("before:2026-12-01"))
        assertEquals(listOf(mid), repo.rankedSearchIds("on:2026-12-10"))
        // The paged search the list uses gives the same, and none for a blank query.
        assertEquals(listOf(new, old), repo.pagedSearch("is:pinned")!!.asSnapshot().map { it.id })
        assertNull(repo.pagedSearch("   "))
        assertNotNull(repo.pagedSearch("tag:anything"))
    }

    @Test fun anUnknownFolderOrTagFindsNothingRatherThanEverything() = runBlocking {
        repo.createNote(title = "A", body = "moss")
        assertEquals(emptyList<String>(), repo.rankedSearchIds("moss folder:Nowhere"))
        assertEquals(emptyList<String>(), repo.rankedSearchIds("tag:nothing"))
    }

    @Test fun commentsOperatorFindsOpenComments() = runBlocking {
        val a = repo.createNote(title = "A", body = "a line to comment on")
        repo.createNote(title = "B", body = "no comments")
        db.comments().insert(com.daffyderp.rhylotic.core.database.CommentEntity(noteId = a, quote = "line", start = 2, body = "Cut?", createdAt = 1))
        assertEquals(listOf(a), repo.rankedSearchIds("has:comment"))
    }
}
