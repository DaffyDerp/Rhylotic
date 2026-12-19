package com.daffyderp.rhylotic.core.model

/** A margin comment: about [quote] in note [noteId], last found at [start]. */
data class NoteComment(
    val id: Long,
    val noteId: String,
    val quote: String,
    val start: Int,
    val body: String,
    val createdAt: Long,
    val resolvedAt: Long? = null,
)

/**
 * Finding a comment's words again after the text has changed: the occurrence of the quote nearest
 * to where it was. If the words were rewritten, the comment is not lost; it is shown as detached
 * (still readable, with the words it was on) until resolved or deleted.
 */
object CommentAnchor {
    fun locate(text: String, quote: String, hint: Int): IntRange? {
        if (quote.isEmpty()) return null
        var best = -1
        var bestDistance = Int.MAX_VALUE
        var at = text.indexOf(quote)
        while (at >= 0) {
            val d = kotlin.math.abs(at - hint)
            if (d < bestDistance) { best = at; bestDistance = d }
            at = text.indexOf(quote, at + 1)
        }
        return if (best < 0) null else best until best + quote.length
    }

    /** A comment needs some words to hang on: the selection, trimmed, at most [MAX_QUOTE] characters. */
    fun quoteFor(text: String, start: Int, end: Int): Pair<String, Int>? {
        var a = minOf(start, end).coerceIn(0, text.length)
        var b = maxOf(start, end).coerceIn(0, text.length)
        while (a < b && text[a].isWhitespace()) a++
        while (b > a && text[b - 1].isWhitespace()) b--
        if (a == b) {
            // No selection: the word at the cursor.
            while (a > 0 && text[a - 1].isLetterOrDigit()) a--
            while (b < text.length && text[b].isLetterOrDigit()) b++
            if (a == b) return null
        }
        if (b - a > MAX_QUOTE) b = a + MAX_QUOTE
        return text.substring(a, b) to a
    }

    const val MAX_QUOTE = 400
}
