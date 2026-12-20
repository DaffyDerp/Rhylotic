package com.daffyderp.rhylotic.feature.notes.editor

import org.json.JSONArray
import org.json.JSONObject

/**
 * Undo and redo for the editor, kept per note and saved to disk so it survives closing the app.
 *
 * Each step records a replacement (at [Step.start], [Step.removed] became [Step.inserted]) and the
 * selection before and after. Typing is merged into word-sized steps: consecutive single-character
 * insertions or deletions join the previous step until a pause of [mergeWindowMs], a change of
 * direction, a newline, or a jump of the cursor.
 */
class UndoHistory(
    private val limit: Int = 500,
    private val mergeWindowMs: Long = 1_500,
    /** Saved history larger than this many characters drops its oldest steps first. */
    private val maxStoredChars: Int = 400_000,
) {
    data class Step(
        val start: Int, val removed: String, val inserted: String,
        val selBefore: Int, val selAfter: Int, val at: Long,
    )

    private val undo = ArrayDeque<Step>()
    private val redo = ArrayDeque<Step>()

    val canUndo get() = undo.isNotEmpty()
    val canRedo get() = redo.isNotEmpty()
    val size get() = undo.size

    /** Records that [removed] at [start] was replaced by [inserted]. */
    fun record(start: Int, removed: String, inserted: String, selBefore: Int, selAfter: Int, now: Long) {
        if (removed == inserted) return
        redo.clear()
        val last = undo.lastOrNull()
        if (last != null && now - last.at <= mergeWindowMs && mergeable(last, start, removed, inserted)) {
            undo.removeLast()
            undo.addLast(
                if (inserted.isNotEmpty()) last.copy(inserted = last.inserted + inserted, selAfter = selAfter, at = now)
                else last.copy(start = start, removed = removed + last.removed, selAfter = selAfter, at = now),
            )
            return
        }
        undo.addLast(Step(start, removed, inserted, selBefore, selAfter, now))
        while (undo.size > limit) undo.removeFirst()
    }

    private fun mergeable(last: Step, start: Int, removed: String, inserted: String): Boolean {
        // Typing: one more character right after the previous insertion, not starting a new line or word after a space.
        if (removed.isEmpty() && inserted.length == 1 && last.removed.isEmpty() && last.inserted.isNotEmpty()) {
            if (start != last.start + last.inserted.length) return false
            if (inserted == "\n") return false
            val prev = last.inserted.last()
            return !(prev.isWhitespace() && !inserted[0].isWhitespace())
        }
        // Backspacing: one more character just before the previous deletion.
        if (inserted.isEmpty() && removed.length == 1 && last.inserted.isEmpty() && last.removed.isNotEmpty()) {
            return start + 1 == last.start && removed != "\n"
        }
        return false
    }

    /** Undoes one step on [text]; returns the new text and selection, or null if there is nothing. */
    fun undo(text: String, now: Long = 0): Pair<String, Int>? {
        val s = undo.removeLastOrNull() ?: return null
        if (s.start + s.inserted.length > text.length || text.substring(s.start, s.start + s.inserted.length) != s.inserted) {
            // The text no longer matches this history (edited elsewhere): drop it rather than corrupt the note.
            clear(); return null
        }
        redo.addLast(s.copy(at = now))
        return text.substring(0, s.start) + s.removed + text.substring(s.start + s.inserted.length) to s.selBefore
    }

    fun redo(text: String, now: Long = 0): Pair<String, Int>? {
        val s = redo.removeLastOrNull() ?: return null
        if (s.start + s.removed.length > text.length || text.substring(s.start, s.start + s.removed.length) != s.removed) {
            clear(); return null
        }
        undo.addLast(s.copy(at = 0)) // never merge with later typing
        return text.substring(0, s.start) + s.inserted + text.substring(s.start + s.removed.length) to s.selAfter
    }

    fun clear() { undo.clear(); redo.clear() }

    /** An independent copy (steps are immutable), to save on another thread while typing goes on. */
    fun copy(): UndoHistory = UndoHistory(limit, mergeWindowMs, maxStoredChars).also { it.undo.addAll(undo); it.redo.addAll(redo) }

    /** Stops the next edit from merging into the last step (e.g. after the cursor moved). */
    fun seal() { undo.lastOrNull()?.let { undo.removeLast(); undo.addLast(it.copy(at = Long.MIN_VALUE / 2)) } }

    /**
     * Saves the history for a note whose current text is [text]; on load, it is used only if the
     * note's text still matches (so an edit made elsewhere can never be "undone" into garbage).
     */
    fun toJson(text: String): String {
        val steps = ArrayList(undo)
        var total = steps.sumOf { it.removed.length + it.inserted.length }
        while (steps.isNotEmpty() && total > maxStoredChars) { val f = steps.removeAt(0); total -= f.removed.length + f.inserted.length }
        fun arr(list: Collection<Step>) = JSONArray().apply {
            list.forEach { put(JSONObject().put("s", it.start).put("r", it.removed).put("i", it.inserted).put("b", it.selBefore).put("a", it.selAfter)) }
        }
        return JSONObject().put("v", 1).put("hash", text.hashCode()).put("len", text.length)
            .put("undo", arr(steps)).put("redo", arr(if (total > maxStoredChars) emptyList() else redo)).toString()
    }

    companion object {
        /** Restores history saved by [toJson], or an empty one if it is missing, damaged or out of date. */
        fun fromJson(json: String?, text: String): UndoHistory {
            val h = UndoHistory()
            if (json.isNullOrBlank()) return h
            runCatching {
                val o = JSONObject(json)
                if (o.optInt("v") != 1 || o.optInt("hash") != text.hashCode() || o.optInt("len") != text.length) return h
                fun read(a: JSONArray?, into: ArrayDeque<Step>) {
                    if (a == null) return
                    for (k in 0 until a.length()) a.getJSONObject(k).let { s ->
                        into.addLast(Step(s.getInt("s"), s.getString("r"), s.getString("i"), s.getInt("b"), s.getInt("a"), Long.MIN_VALUE / 2))
                    }
                }
                read(o.optJSONArray("undo"), h.undo); read(o.optJSONArray("redo"), h.redo)
            }.onFailure { h.clear() }
            return h
        }
    }
}
