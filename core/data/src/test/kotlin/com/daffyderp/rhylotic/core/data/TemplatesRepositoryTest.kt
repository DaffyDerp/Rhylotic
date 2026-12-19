package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.BuiltInTemplates
import com.daffyderp.rhylotic.core.model.TemplateEngine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
class TemplatesRepositoryTest : RepoTestBase() {
    private val templates by lazy { TemplatesRepository(db, repo) }
    private val now = LocalDateTime.of(2026, 12, 18, 9, 0)

    @Test fun creatingFromAStarterFillsTitleBodyAndCursor() = runBlocking {
        val folder = repo.createFolder("Work", null)
        val (id, cursor) = templates.createFrom(BuiltInTemplates.byId("b:decision")!!, mapOf("What needs deciding?" to "New shed"), folder, now)
        val note = repo.getNote(id)!!
        assertEquals("Decision: New shed", note.title)
        assertEquals(folder, note.folderId)
        assertTrue(note.body.startsWith("| Decision | New shed |"))
        assertEquals("- ", note.body.substring(cursor!! - 2, cursor))
    }

    @Test fun yourTemplatesAreNotesInTheTemplatesFolder() = runBlocking {
        val src = repo.createNote(title = "Plant card", body = "## {{ask:Plant}}\nSown {{date:MMM D}}")
        val tid = templates.saveAsTemplate(repo.getNote(src)!!)
        val again = templates.saveAsTemplate(repo.getNote(src)!!)
        val yours = templates.yours.first()
        assertEquals(setOf("Plant card", "Plant card 2"), yours.map { it.name }.toSet())
        assertEquals(TemplatesRepository.FOLDER_ID, repo.getNote(tid)!!.folderId)
        assertEquals(listOf("Plant"), yours.first { it.id == tid }.questions)
        // A note made from a template in that folder lands outside it.
        val (made, _) = templates.createFrom(yours.first { it.id == again }, mapOf("Plant" to "Fern"), TemplatesRepository.FOLDER_ID, now)
        assertNull(repo.getNote(made)!!.folderId)
        assertEquals("## Fern\nSown Dec 18", repo.getNote(made)!!.body)
    }

    @Test fun copiedStarterKeepsItsSettingsAndIsEditable() = runBlocking {
        val id = templates.copyStarter(BuiltInTemplates.byId("b:meeting")!!)
        val t = templates.yours.first().single()
        assertEquals(id, t.id)
        assertEquals("{{ask:Meeting}} {{date:MMM D}}", t.newTitle)
        assertEquals(mapOf("date" to "{{date:YYYY-MM-DD}}"), t.props)
        assertEquals(BuiltInTemplates.byId("b:meeting")!!.body, t.body)
        assertTrue(TemplateEngine.fill(t, mapOf("Meeting" to "Sync"), now).body.startsWith("---\ndate: 2026-12-18\n---\n"))
    }

    @Test fun trashedTemplatesDisappear() = runBlocking {
        val id = templates.newTemplate()
        assertEquals(1, templates.yours.first().size)
        repo.trash(id)
        assertEquals(0, templates.yours.first().size)
    }
}
