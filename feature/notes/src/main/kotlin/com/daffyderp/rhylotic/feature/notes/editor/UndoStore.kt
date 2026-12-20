package com.daffyderp.rhylotic.feature.notes.editor

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Where each note's undo history is kept between sessions: one small file per note in the app's
 * private storage. Locked notes never get one (their text must not sit unencrypted on disk): a
 * note's file is deleted when it is locked, and from then on saves for it are refused, so a save
 * queued on the write thread before the lock can't land after the delete. All file work is
 * serialized on one process-wide lock, so a save and a delete never interleave.
 */
class UndoStore(context: Context) {
    private companion object {
        /** Keys of notes locked in this process: their saves are refused even if already queued. */
        val refused = HashSet<String>()
        val files = Any()
    }
    private val dir = File(context.filesDir, "undo")

    private fun file(key: String): File {
        val name = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$name.json")
    }

    fun load(key: String, text: String): UndoHistory = synchronized(files) {
        UndoHistory.fromJson(runCatching { file(key).takeIf { it.exists() }?.readText() }.getOrNull(), text)
    }

    fun save(key: String, history: UndoHistory, text: String): Unit = synchronized(files) {
        if (key in refused) return
        runCatching {
            val f = file(key)
            if (!history.canUndo && !history.canRedo) { f.delete(); return }
            dir.mkdirs()
            val tmp = File(dir, f.name + ".tmp")
            tmp.writeText(history.toJson(text))
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    fun delete(key: String): Unit = synchronized(files) { runCatching { file(key).delete() } }

    /** The note is locked: its history file goes, and no save for it is written from now on. */
    fun refuse(key: String): Unit = synchronized(files) { refused += key; runCatching { file(key).delete() } }

    /** The note's lock was taken off: its history may be kept again. */
    fun allow(key: String): Unit = synchronized(files) { refused -= key }

    /** Removes the files of notes that no longer exist (or are locked), and any half-written file. */
    fun keepOnly(keys: Collection<String>): Unit = synchronized(files) {
        val keep = keys.filter { it !in refused }.map { file(it).name }.toSet()
        dir.listFiles()?.forEach { if (it.name !in keep) it.delete() }
    }
}
