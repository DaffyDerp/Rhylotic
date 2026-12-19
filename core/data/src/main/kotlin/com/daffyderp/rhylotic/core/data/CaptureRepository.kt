package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.TaskLine
import java.util.UUID

/** Something captured alongside the text: a photo, a recording or a shared file. */
data class Captured(val name: String, val mime: String, val bytes: ByteArray, val durationMs: Long? = null) {
    override fun equals(other: Any?) = other is Captured && other.name == name && other.mime == mime && other.bytes.contentEquals(bytes)
    override fun hashCode() = name.hashCode() * 31 + bytes.contentHashCode()
}

/** Turns quick captures (typed, shared, photographed, spoken) into notes or tasks. */
class CaptureRepository(private val notes: NotesRepository, private val attachments: AttachmentRepository, private val tasks: TasksRepository) {
    companion object {
        const val TITLE_MAX = 80

        /** First line becomes the title (shortened at a word), the rest the body; a share's subject wins. */
        fun split(text: String, subject: String?): Pair<String, String> {
            val clean = text.trim()
            subject?.trim()?.takeIf { it.isNotEmpty() }?.let { return it.take(TITLE_MAX) to clean }
            val first = clean.lineSequence().firstOrNull().orEmpty().trim()
            if (first.length <= TITLE_MAX) return first to clean.substringAfter('\n', "").trim()
            val cut = first.take(TITLE_MAX).substringBeforeLast(' ').ifBlank { first.take(TITLE_MAX) }
            return "$cut…" to clean
        }

        fun duration(ms: Long): String { val s = ms / 1000; return "%d:%02d".format(s / 60, s % 60) }

        /** How an attachment appears in the note: pictures inline, recordings and files as links. */
        fun markdown(c: Captured, id: String): String = when {
            c.mime.startsWith("image/") -> "![${c.name.substringBeforeLast('.')}](att:$id)"
            c.mime.startsWith("audio/") -> "[🎙 Voice note" + (c.durationMs?.let { ", ${duration(it)}" } ?: "") + "](att:$id)"
            else -> "[📎 ${c.name}](att:$id)"
        }
    }

    /** Saves a new note from text and attachments; returns its id, or null when there is nothing to save. */
    suspend fun saveNote(text: String, subject: String?, items: List<Captured>, folderId: String? = null, now: Long = System.currentTimeMillis()): String? {
        if (text.isBlank() && subject.isNullOrBlank() && items.isEmpty()) return null
        val (title, body) = split(text, subject)
        val parts = mutableListOf<String>()
        if (body.isNotBlank()) parts += body
        for (c in items) {
            val id = UUID.randomUUID().toString()
            attachments.put(id, c.name, c.mime, now, c.bytes)
            parts += markdown(c, id)
        }
        val fallback = when {
            items.any { it.mime.startsWith("audio/") } -> "Voice note"
            items.any { it.mime.startsWith("image/") } -> "Photo"
            else -> "Captured"
        }
        return notes.createNote(folderId = folderId, title = title.ifBlank { fallback }, body = parts.joinToString("\n\n"), now = now)
    }

    /** Adds the text as a task in "My tasks" (attachments aren't part of a task line). */
    suspend fun saveTask(text: String, due: TaskLine.When?): Boolean = tasks.add(text.lineSequence().joinToString(" ").trim(), due) != null
}
