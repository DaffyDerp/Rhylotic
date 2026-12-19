package com.daffyderp.rhylotic.feature.notes.editor

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Where each note's undo history is kept between sessions: one small file per note in the app's
 * private storage. Locked notes never get one (their text must not sit unencrypted on disk), and
 * a note's file is deleted when it is locked.
 */
class UndoStore(context: Context) {
    private val dir = File(context.filesDir, "undo")

    private fun file(key: String): File {
        val name = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
        return File(dir, "$name.json")
    }

    fun load(key: String, text: String): UndoHistory =
        UndoHistory.fromJson(runCatching { file(key).takeIf { it.exists() }?.readText() }.getOrNull(), text)

    fun save(key: String, history: UndoHistory, text: String) {
        runCatching {
            val f = file(key)
            if (!history.canUndo && !history.canRedo) { f.delete(); return }
            dir.mkdirs()
            val tmp = File(dir, f.name + ".tmp")
            tmp.writeText(history.toJson(text))
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    fun delete(key: String) { runCatching { file(key).delete() } }

    /** Removes the files of notes that no longer exist (or are locked). */
    fun keepOnly(keys: Collection<String>) {
        val keep = keys.map { file(it).name }.toSet()
        dir.listFiles()?.forEach { if (it.name !in keep) it.delete() }
    }
}
