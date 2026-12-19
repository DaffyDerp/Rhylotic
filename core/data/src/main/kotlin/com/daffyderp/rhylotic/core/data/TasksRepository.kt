package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.TaskBucket
import com.daffyderp.rhylotic.core.model.TaskItem
import com.daffyderp.rhylotic.core.model.TaskLine
import com.daffyderp.rhylotic.core.model.Tasks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Tasks live inside notes, so every change is an ordinary note edit: it is versioned,
 * searchable, backed up, and shows in the note exactly as written.
 */
class TasksRepository(private val db: RhyloticDatabase, private val notes: NotesRepository) {
    companion object {
        /** Where tasks typed into the Tasks screen go (Libraries 2 had one inbox note too). */
        const val INBOX_ID = "rhy:tasks"
        const val INBOX_TITLE = "My tasks"
    }

    val tasks: Flow<List<TaskItem>> = db.notes().observeWithFields().map { rows ->
        rows.flatMap { r -> r.toModel().let { n -> Tasks.extract(n.id, n.title, n.folderId, n.body) } }
    }

    private suspend fun edit(noteId: String, change: (MutableList<String>) -> Boolean): Boolean {
        val n = notes.getNote(noteId) ?: return false
        val lines = n.body.split("\n").toMutableList()
        if (!change(lines)) return false
        notes.saveEdit(n.copy(body = lines.joinToString("\n")))
        return true
    }

    private suspend fun takenIds(): Set<String> = tasks.first().mapNotNull { it.id }.toSet()

    suspend fun toggle(t: TaskItem, today: LocalDate = LocalDate.now()): Boolean {
        val taken = takenIds().toMutableSet()
        return edit(t.noteId) { lines ->
            val i = Tasks.locate(lines, t)
            i >= 0 && Tasks.toggle(lines, i, today) { Tasks.newId(taken).also { taken += it } }
        }
    }

    /** Sets fields on a task (null removes one); the task gets an id so it can be found again. */
    suspend fun update(t: TaskItem, changes: Map<String, String?>, text: String? = null): Boolean {
        val id = t.id ?: Tasks.newId(takenIds())
        return edit(t.noteId) { lines ->
            val i = Tasks.locate(lines, t)
            if (i < 0) return@edit false
            var line = TaskLine.write(lines[i], changes + if (t.id == null) mapOf("id" to id) else emptyMap())
            if (text != null) {
                val p = TaskLine.parse(line)!!
                line = TaskLine.write(p.prefix + text.trim() + line.substring((p.prefix + p.title).length.coerceAtMost(line.length)), emptyMap())
            }
            lines[i] = line
            true
        }
    }

    /** Moves the due date, counting postponements as Libraries 2 did. */
    suspend fun reschedule(t: TaskItem, due: TaskLine.When?) =
        update(t, mapOf("due" to due?.toString(), "postponed" to if (t.due != null && due != null) (t.postponed + 1).toString() else t.postponed.takeIf { it > 0 }?.toString()))

    /** Adds a task to the inbox note, creating it the first time. */
    suspend fun add(text: String, due: TaskLine.When?): TaskItem? {
        val clean = text.trim().ifEmpty { return null }
        if (notes.getNote(INBOX_ID) == null) {
            notes.save(Note(INBOX_ID, INBOX_TITLE, "", null, emptyList(), false, false, System.currentTimeMillis(), System.currentTimeMillis()))
        }
        val id = Tasks.newId(takenIds())
        val line = TaskLine.write("- [ ] $clean", mapOf("due" to due?.toString(), "id" to id))
        val n = notes.getNote(INBOX_ID)!!
        notes.saveEdit(n.copy(body = if (n.body.isBlank()) line else n.body.trimEnd('\n') + "\n" + line))
        return tasks.first().firstOrNull { it.id == id }
    }

    /** Plan my day: every overdue task moves to today. Returns how many moved. */
    suspend fun moveOverdueToToday(today: LocalDate = LocalDate.now(), now: java.time.LocalTime = java.time.LocalTime.now()): Int {
        val overdue = tasks.first().filter { it.bucket(today, now) == TaskBucket.OVERDUE && it.due!!.date.isBefore(today) }
        for (t in overdue) reschedule(t, TaskLine.When(today, t.due?.time))
        return overdue.size
    }
}
