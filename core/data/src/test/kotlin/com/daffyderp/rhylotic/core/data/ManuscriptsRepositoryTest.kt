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

    @Test fun stoppingBeingAManuscriptKeepsTheArrangedOrderForNextTime() = runBlocking {
        val book = repo.createFolder("The Crossing", null)
        val one = repo.createFolder("One", book)
        val two = repo.createFolder("Two", book)
        val research = repo.createFolder("Research", book)
        val a = repo.createNote(folderId = one, title = "Departure", body = "The ferry left late.", now = 10)
        val b = repo.createNote(folderId = one, title = "On deck", body = "Wind and spray.", now = 20)
        repo.createNote(folderId = research, title = "Tide tables", body = "High water at six.", now = 30)
        m.make(book, "Jade")
        m.moveChapter(book, two, 0)
        m.moveScene(book, one, b, 0)
        m.setResearch(book, research)
        val arranged = m.state(book).first()!!
        assertEquals(listOf(b, a), arranged.planned.chapters.first { it.id == one }.scenes.map { it.id })
        m.unmake(book)
        assertNull("not a manuscript now", m.state(book).first())
        assertTrue("not listed as a manuscript", m.manuscripts.first().none { it.id == book })
        assertNull("no research pane for a folder that stopped being a manuscript", m.research(one).first())
        m.make(book)
        val back = m.state(book).first()!!
        assertEquals("chapter order back", arranged.planned.chapters.map { it.id }, back.planned.chapters.map { it.id })
        assertEquals("scene order back", listOf(b, a), back.planned.chapters.first { it.id == one }.scenes.map { it.id })
        assertEquals("author and research back", "Jade" to research, back.plan.author to back.plan.research)
        assertEquals(listOf(book), m.manuscripts.first().map { it.id })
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

    @Test fun aSceneMovesIntoAnotherChapterFolder() = runBlocking {
        val book = repo.createFolder("Book", null)
        m.make(book)
        val one = m.newChapter(book, "One")
        val two = m.newChapter(book, "Two")
        val a = repo.createNote(folderId = one, title = "A", body = "a a", now = 10)
        val b = repo.createNote(folderId = one, title = "B", body = "b", now = 20)
        val c = repo.createNote(folderId = two, title = "C", body = "c", now = 30)
        m.moveSceneTo(book, one, a, two, 1)
        assertEquals("the note is in the other chapter's folder now", two, repo.getNote(a)!!.folderId)
        val s = m.state(book).first()!!
        assertEquals(listOf(b), s.planned.chapters.first { it.id == one }.scenes.map { it.id })
        assertEquals(listOf(c, a), s.planned.chapters.first { it.id == two }.scenes.map { it.id })
        assertEquals(mapOf(one to listOf(b), two to listOf(c, a)), m.plan(book)!!.scenes)
        assertEquals("words follow the scene", 3, s.planned.chapters.first { it.id == two }.words)
        // To the front of its old chapter again, and a move within a chapter keeps its folder.
        m.moveSceneTo(book, two, a, one, 0)
        m.moveSceneTo(book, one, b, one, 0)
        assertEquals(one, repo.getNote(a)!!.folderId)
        assertEquals(listOf(b, a), m.state(book).first()!!.planned.chapters.first { it.id == one }.scenes.map { it.id })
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

    @Test fun researchIsFoundFromAnyNoteOfTheManuscriptAndOnlyThere() = runBlocking {
        val book = repo.createFolder("Book", null)
        val one = repo.createFolder("One", book)
        val elsewhere = repo.createFolder("Recipes", null)
        m.make(book)
        assertNull("no research folder yet", m.research(one).first())
        val research = m.setResearch(book, null, make = true)!!
        val tides = repo.createNote(folderId = research, title = "Tide tables", body = "High water 06:10.", now = 10)
        val museum = repo.createNote(folderId = research, title = "Museum interview", body = "The night boat ran until 1964.", now = 20)
        val sealed = repo.createNote(folderId = research, title = "Letters", body = "", now = 30)
        repo.getNote(sealed)!!.let { repo.save(it.copy(lockPayload = "rv1:x")) }
        val expected = listOf(ResearchNote(tides, "Tide tables"), ResearchNote(museum, "Museum interview"), ResearchNote(sealed, "Letters", locked = true))
        // From a scene in a chapter, from a note in the manuscript itself, and from the research folder.
        suspend fun listed(from: String?) = m.research(from).first()?.map { it.copy(updatedAt = 0) }
        assertEquals(expected, listed(one))
        assertEquals(expected, listed(book))
        assertEquals(expected, listed(research))
        // Any other note, or one in no folder at all, has none.
        assertNull(m.research(elsewhere).first())
        assertNull(m.research(null).first())
        // Turned off: none again; and an ordinary folder that was a manuscript keeps none.
        m.setResearch(book, null)
        assertNull(m.research(one).first())
        m.setResearch(book, research)
        m.unmake(book)
        assertNull(m.research(one).first())
    }

    @Test fun jsonRoundTripsAndToleratesJunk() {
        val p = ManuscriptPlan(author = "A", order = listOf("x", "y"), scenes = mapOf("x" to listOf("1", "2")), research = "r", target = 1000, sceneTitles = true, sceneBreak = "* * *")
        assertEquals(p, ManuscriptJson.parse(ManuscriptJson.encode(p)))
        assertEquals(ManuscriptPlan(), ManuscriptJson.parse(ManuscriptJson.encode(ManuscriptPlan())))
        assertNull(ManuscriptJson.parse("not json"))
        assertEquals(ManuscriptPlan(order = listOf("a")), ManuscriptJson.parse("""{"order":["a"],"future":42}"""))
    }

    @Test fun authorAndTargetAreSetAndTheRestOfThePlanStays() = runBlocking {
        val book = repo.createFolder("Book", null)
        m.make(book)
        val one = m.newChapter(book, "One")
        val two = m.newChapter(book, "Two")
        m.moveChapter(book, two, 0)
        repo.createNote(folderId = one, title = "A", body = "one two three", now = 10)
        m.setAuthorAndTarget(book, "  Jade Ledbetter ", 90_000)
        val s = m.state(book).first()!!
        assertEquals("Jade Ledbetter", s.plan.author)
        assertEquals(90_000, s.plan.target)
        assertEquals("the order is untouched", listOf(two, one), s.planned.chapters.map { it.id })
        assertEquals("3 words · 0% of 90,000", com.daffyderp.rhylotic.core.model.Manuscripts.progress(s.planned.words, s.plan.target))
        m.setAuthorAndTarget(book, "", 0)
        assertEquals("cleared" , ManuscriptPlan(order = listOf(two, one)), m.plan(book))
    }

    @Test fun compileChoicesAreKept() = runBlocking {
        val book = repo.createFolder("Book", null)
        m.make(book, "Jade")
        m.saveCompileChoices(book, "epub", titlePage = false, sceneTitles = true, sceneBreak = "§")
        val p = m.plan(book)!!
        assertEquals("epub", p.compileFormat)
        assertEquals(false, p.titlePage)
        assertEquals(true, p.sceneTitles)
        assertEquals("§", p.sceneBreak)
        assertEquals("and the author with them", "Jade", p.author)
        // Kept through stopping and starting again, as the rest of the plan is.
        m.unmake(book); m.make(book)
        assertEquals(p, m.plan(book))
    }

    @Test fun aPlanFromBeforeCompileChoicesReadsTheSame() {
        // Written by v0.1.93: no titlePage or format field.
        val old = ManuscriptJson.parse("""{"v":1,"author":"A","order":["x"],"scenes":{},"sceneTitles":true}""")!!
        assertEquals(true, old.titlePage)
        assertEquals("", old.compileFormat)
        assertEquals(ManuscriptPlan(author = "A", order = listOf("x"), sceneTitles = true), old)
        val p = ManuscriptPlan(titlePage = false, compileFormat = "docx")
        assertEquals(p, ManuscriptJson.parse(ManuscriptJson.encode(p)))
        assertTrue("defaults aren't written", !ManuscriptJson.encode(ManuscriptPlan()).contains("titlePage") && !ManuscriptJson.encode(ManuscriptPlan()).contains("format"))
    }

    @Test fun aChapterOrResearchFolderCantBecomeAManuscript() = runBlocking {
        val book = repo.createFolder("Book", null)
        m.make(book)
        val one = m.newChapter(book, "One")
        val research = m.setResearch(book, null, make = true)!!
        val inner = repo.createFolder("Notes on one", one)
        assertEquals(false, m.make(one))
        assertEquals(false, m.make(research))
        assertNull("still a chapter", m.plan(one))
        assertNull(m.plan(research))
        assertEquals(listOf(book), m.manuscripts.first().map { it.id })
        // A folder further down isn't part of the book: it may be one.
        assertEquals(true, m.make(inner))
        // Once the book is an ordinary folder again, its folders may be manuscripts.
        m.unmake(book)
        assertEquals(true, m.make(one))
    }

    @Test fun aNewSceneGoesAtTheEndOfAnyChapter() = runBlocking {
        val book = repo.createFolder("Book", null)
        m.make(book)
        val one = m.newChapter(book, "One")
        val two = m.newChapter(book, "Two")
        val a = repo.createNote(folderId = one, title = "A", body = "a", now = 10)
        val b = repo.createNote(folderId = one, title = "B", body = "b", now = 20)
        repo.createNote(folderId = two, title = "C", body = "c", now = 30)
        m.moveScene(book, one, b, 0)
        val added = m.newScene(one, "")
        val s = m.state(book).first()!!
        assertEquals("into the first chapter, after its arranged scenes", listOf(b, a, added), s.planned.chapters.first { it.id == one }.scenes.map { it.id })
        assertEquals(one, repo.getNote(added)!!.folderId)
    }

    @Test fun lockedScenesAreMarked() = runBlocking {
        val book = repo.createFolder("Book", null)
        m.make(book)
        val one = m.newChapter(book, "One")
        val open = repo.createNote(folderId = one, title = "Open", body = "words here", now = 10)
        val sealed = repo.createNote(folderId = one, title = "Sealed", body = "", now = 20)
        repo.getNote(sealed)!!.let { repo.save(it.copy(lockPayload = "rv1:x")) }
        val s = m.state(book).first()!!
        assertEquals(listOf(sealed), s.planned.lockedScenes.map { it.id })
        assertEquals(false, s.planned.chapters[0].scenes.first { it.id == open }.locked)
    }
}
