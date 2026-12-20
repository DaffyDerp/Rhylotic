package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.ManuscriptPlan
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ManuscriptsRepositoryTest : RepoTestBase() {
    private val m get() = ManuscriptsRepository(db, repo)

    @Test fun aFolderBecomesAManuscriptAndBackWithoutLosingAWord() = runBlocking {
        val book = repo.createFolder("The Crossing", null)
        val one = repo.createFolder("One", book)
        val a = repo.createNote(folderId = one, title = "Departure", body = "The ferry left late.", now = 10)
        val b = repo.createNote(folderId = one, title = "On deck", body = "Wind and spray, and the lamps.", now = 20)
        val prologue = repo.createNote(folderId = book, title = "Prologue", body = "Before.", now = 5)
        assertNull("not a manuscript yet", m.state(book).first())
        m.make(book, "Jade Ledbetter")
        assertEquals(listOf(book), m.manuscripts.first().map { it.id })
        val s = m.state(book).first()!!
        assertEquals("Jade Ledbetter", s.plan.author)
        // No order yet: oldest first. The prologue note is dated earlier than the chapter folder.
        assertEquals(listOf("Prologue", "One"), s.planned.chapters.map { it.title })
        assertEquals(listOf(a, b), s.planned.chapters[1].scenes.map { it.id })
        assertEquals(4 + 6 + 1, s.planned.words)
        assertEquals("The ferry left late.", s.bodies[a])
        m.unmake(book)
        assertNull(m.state(book).first())
        assertEquals("notes untouched", 3, repo.activeNotes.first().size)
        assertTrue(prologue.isNotEmpty())
    }

    @Test fun orderIsKeptAndNewPiecesGoAtTheEnd() = runBlocking {
        val book = repo.createFolder("Book", null)
        m.make(book)
        val one = m.newChapter(book, "One")
        val two = m.newChapter(book, "Two")
        val s1 = m.newScene(one, "First")
        val s2 = m.newScene(one, "Second")
        m.moveChapter(book, two, 0)
        m.moveScene(book, one, s2, 0)
        val s = m.state(book).first()!!
        assertEquals(listOf(two, one), s.planned.chapters.map { it.id })
        assertEquals(listOf(s2, s1), s.planned.chapters[1].scenes.map { it.id })
        val three = m.newChapter(book, "Three")
        assertEquals(listOf(two, one, three), m.state(book).first()!!.planned.chapters.map { it.id })
    }

    @Test fun researchIsKeptOutOfTheDraft() = runBlocking {
        val book = repo.createFolder("Book", null)
        m.make(book)
        val one = m.newChapter(book, "One")
        m.newScene(one, "Scene")
        val research = m.setResearch(book, null, make = true)!!
        repo.createNote(folderId = research, title = "Tide tables", body = "lots of words here")
        val s = m.state(book).first()!!
        assertEquals(listOf(one), s.planned.chapters.map { it.id })
        assertEquals("Research", s.planned.research?.name)
        assertEquals(listOf("Tide tables"), s.planned.researchNotes.map { it.title })
        assertEquals(0, s.planned.words)
    }

    @Test fun jsonRoundTripsAndToleratesJunk() {
        val p = ManuscriptPlan(author = "A", order = listOf("x", "y"), scenes = mapOf("x" to listOf("1", "2")), research = "r", target = 1000, sceneTitles = true, sceneBreak = "* * *")
        assertEquals(p, ManuscriptJson.parse(ManuscriptJson.encode(p)))
        assertEquals(ManuscriptPlan(), ManuscriptJson.parse(ManuscriptJson.encode(ManuscriptPlan())))
        assertNull(ManuscriptJson.parse("not json"))
        assertEquals(ManuscriptPlan(order = listOf("a")), ManuscriptJson.parse("""{"order":["a"],"future":42}"""))
    }
}
