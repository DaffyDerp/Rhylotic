package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.database.CommentEntity
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.model.NoteComment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Margin comments. They live beside a note, never in its text, and go with it into backups. */
class CommentsRepository(private val db: RhyloticDatabase) {
    fun observe(noteId: String): Flow<List<NoteComment>> = db.comments().observe(noteId).map { list -> list.map { it.toModel() } }

    suspend fun add(noteId: String, quote: String, start: Int, body: String, now: Long = System.currentTimeMillis()): Long =
        db.comments().insert(CommentEntity(noteId = noteId, quote = quote, start = start, body = body.trim(), createdAt = now))

    suspend fun edit(id: Long, body: String) = db.comments().setBody(id, body.trim())
    suspend fun resolve(id: Long, now: Long = System.currentTimeMillis()) = db.comments().setResolved(id, now)
    suspend fun reopen(id: Long) = db.comments().setResolved(id, null)
    suspend fun delete(id: Long) = db.comments().delete(id)
    suspend fun moved(id: Long, start: Int) = db.comments().setStart(id, start)

    /** Locking a note: its comments quote its words, so they go too. */
    suspend fun deleteFor(noteId: String) = db.comments().deleteFor(noteId)
}

internal fun CommentEntity.toModel() = NoteComment(id, noteId, quote, start, body, createdAt, resolvedAt)
