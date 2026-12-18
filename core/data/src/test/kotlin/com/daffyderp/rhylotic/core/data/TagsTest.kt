package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TagsTest : RepoTestBase() {

    @Test fun removingAnInlineTagFromTheBodyRemovesTheTag() = runBlocking {
        val id = repo.createNote(title = "t", body = "about #reading")
        val n = repo.getNote(id)!!
        assertEquals(listOf("reading"), n.inlineTags)
        repo.saveEdit(n.copy(body = "about nothing"))
        val after = repo.getNote(id)!!
        assertEquals(emptyList<String>(), after.allTags)
        assertEquals(emptyList<String>(), repo.tagCounts.first().map { it.tag })
    }

    @Test fun halfTypedTagIsReplacedNotKept() = runBlocking {
        val id = repo.createNote(title = "t", body = "#wo")
        repo.saveEdit(repo.getNote(id)!!.copy(body = "#word"))
        assertEquals(listOf("word"), repo.getNote(id)!!.allTags)
    }

    @Test fun inlineTagsNeverBecomeExplicit() = runBlocking {
        val id = repo.createNote(title = "t", body = "#idea")
        // Load and save repeatedly, as the editor does; the inline tag must stay inline.
        repeat(3) { repo.saveEdit(repo.getNote(id)!!) }
        val n = repo.getNote(id)!!
        assertEquals(emptyList<String>(), n.tags)
        assertEquals(listOf("idea"), n.inlineTags)
    }

    @Test fun explicitTagsSurviveBodyEdits() = runBlocking {
        val id = repo.createNote(title = "t", body = "#idea")
        repo.save(repo.getNote(id)!!.copy(tags = listOf("work")))
        repo.saveEdit(repo.getNote(id)!!.copy(body = "no tags in text"))
        val n = repo.getNote(id)!!
        assertEquals(listOf("work"), n.tags)
        assertEquals(emptyList<String>(), n.inlineTags)
    }
}
