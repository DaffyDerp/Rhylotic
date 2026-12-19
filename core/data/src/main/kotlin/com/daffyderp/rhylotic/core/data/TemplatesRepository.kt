package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.database.FolderEntity
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.model.BuiltInTemplates
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.NoteTemplate
import com.daffyderp.rhylotic.core.model.TemplateEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDateTime

/**
 * Templates are ordinary notes in the Templates folder, so they can be written, linked,
 * searched and backed up like any note. The starters (from Libraries 2) live in code.
 */
class TemplatesRepository(private val db: RhyloticDatabase, private val notes: NotesRepository) {
    companion object {
        const val FOLDER_ID = "rhy:templates"
        const val FOLDER_NAME = "Templates"
    }

    /** The user's templates, most recently edited first. */
    val yours: Flow<List<NoteTemplate>> = db.notes().observeInFolder(FOLDER_ID).map { list ->
        list.map { TemplateEngine.fromNote(it.note.id, it.note.title, it.note.body) }
    }

    val starters: List<NoteTemplate> get() = BuiltInTemplates.all

    private suspend fun ensureFolder() {
        if (db.folders().get(FOLDER_ID) == null) {
            db.folders().upsert(FolderEntity(FOLDER_ID, FOLDER_NAME, null, 0, System.currentTimeMillis(), null))
        }
    }

    /** Makes a note from [template]; returns its id and where the cursor should start. */
    suspend fun createFrom(template: NoteTemplate, answers: Map<String, String>, folderId: String?, now: LocalDateTime = LocalDateTime.now()): Pair<String, Int?> {
        val filled = TemplateEngine.fill(template, answers, now)
        // A note made from a template never lands in the Templates folder itself.
        val target = folderId.takeIf { it != FOLDER_ID }
        val id = notes.createNote(folderId = target, title = filled.title, body = filled.body)
        return id to filled.cursor
    }

    /** Saves a copy of a note as a new template (named after the note), returning its id. */
    suspend fun saveAsTemplate(note: Note): String {
        ensureFolder()
        val name = uniqueName(note.title.ifBlank { "My template" })
        // The note's front matter stays part of the template text, under the template's own.
        val body = TemplateEngine.toNoteBody(NoteTemplate("", name, body = note.body))
        return notes.createNote(folderId = FOLDER_ID, title = name, body = body)
    }

    /** Copies a starter into the Templates folder so it can be changed. */
    suspend fun copyStarter(t: NoteTemplate): String {
        ensureFolder()
        val name = uniqueName(t.name)
        return notes.createNote(folderId = FOLDER_ID, title = name, body = TemplateEngine.toNoteBody(t.copy(name = name)))
    }

    /** A blank template to fill in (the editor offers placeholder buttons for notes in this folder). */
    suspend fun newTemplate(): String {
        ensureFolder()
        val guide = NoteTemplate(
            "", "", description = "What this template is for",
            newTitle = "{{date:MMM D}}",
            body = "## {{date}}\n\n- {{cursor}}\n",
        )
        return notes.createNote(folderId = FOLDER_ID, title = uniqueName("New template"), body = TemplateEngine.toNoteBody(guide))
    }

    private suspend fun uniqueName(base: String): String {
        val taken = db.notes().titlesInFolder(FOLDER_ID).map { it.lowercase() }.toSet()
        if (base.lowercase() !in taken) return base
        var n = 2
        while ("$base $n".lowercase() in taken) n++
        return "$base $n"
    }
}
