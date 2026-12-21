package com.daffyderp.rhylotic.feature.notes.editor

/**
 * What the editor has handed on to be saved and not yet seen come back.
 *
 * Every keystroke goes to the view model and returns as the note's body a moment later. By then more
 * may have been typed, so a returning body that differs from the page is not proof of a change from
 * outside (Undo from elsewhere, a restored version, a ticked box): it may be the page's own text of
 * two letters ago. Taking that for an outside change put the older text back under the writer's hands.
 *
 * Texts are remembered by length and hash, not kept: a 100,000-word note is a megabyte a keystroke.
 */
class SentBodies {
    private val waiting = ArrayDeque<Long>()
    private var last: String? = null

    private fun key(text: String): Long = (text.length.toLong() shl 32) or (text.hashCode().toLong() and 0xffffffffL)

    /** Whether [text] still has to be handed on; [body] is the note as last seen, for before anything was sent. */
    fun needsSending(text: String, body: String): Boolean = text != (last ?: body)

    fun sent(text: String) {
        last = text
        waiting.addLast(key(text))
        if (waiting.size > MAX) waiting.removeFirst()
    }

    /**
     * True if [body] is the page's own text coming back. It and everything sent before it are then
     * settled (returns can skip some), so the same words arriving again later count as from outside.
     */
    fun isReturn(body: String): Boolean {
        val i = waiting.indexOf(key(body))
        if (i < 0) return false
        repeat(i + 1) { waiting.removeFirst() }
        return true
    }

    /** The page took a text from outside: nothing it sent before matters any more. */
    fun outside() { waiting.clear(); last = null }

    private companion object { const val MAX = 1024 }
}
