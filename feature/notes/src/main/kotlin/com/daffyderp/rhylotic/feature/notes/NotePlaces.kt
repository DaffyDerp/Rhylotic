package com.daffyderp.rhylotic.feature.notes

import android.content.Context

/**
 * Where each note was left while writing: its cursor. A note left in Write opens in Write again,
 * the cursor where it was (a note left in Read, or never written in, opens in Read as before).
 * Kept on this phone only, and never for a locked note.
 */
internal object NotePlaces {
    private fun store(context: Context) = context.getSharedPreferences("note-places", Context.MODE_PRIVATE)

    /** The cursor a note was left at while writing, or null if it was left reading. */
    fun writingAt(context: Context, id: String): Int? = store(context).getInt(id, -1).takeIf { it >= 0 }

    fun leftWriting(context: Context, id: String, cursor: Int) { store(context).edit().putInt(id, cursor.coerceAtLeast(0)).apply() }

    fun leftReading(context: Context, id: String) { store(context).edit().remove(id).apply() }
}
