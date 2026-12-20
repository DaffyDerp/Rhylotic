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
    fun locate(text: String, quote: String, hint: Int): IntRange? = near(text, quote, hint) ?: everywhere(text, quote, hint)

    /**
     * The quote's occurrence nearest [hint], looked for only within [NEAR] characters of it: the
     * same cost on every keystroke however long the note is. Null if it isn't there; [everywhere]
     * then looks through the whole text (once typing pauses, off the main thread).
     */
    fun near(text: String, quote: String, hint: Int): IntRange? {
        if (quote.isEmpty()) return null
        // Typing moves words only a little, so look outward from where they were first (nearest
        // first, the earlier of two equally near, as the whole-text search below decides). Only words
        // that moved further than [NEAR] are looked for through the whole text. (A hint past the end
        // is clamped; every match then lies on one side of it, so the nearest is unchanged.)
        val last = text.length - quote.length
        if (last < 0) return null
        val h = hint.coerceIn(0, last)
        val first = quote[0]
        for (d in 0..NEAR) {
            val lo = h - d; val hi = h + d
            if (lo < 0 && hi > last) break
            if (lo >= 0 && text[lo] == first && text.regionMatches(lo, quote, 0, quote.length)) return lo until lo + quote.length
            if (d > 0 && hi <= last && text[hi] == first && text.regionMatches(hi, quote, 0, quote.length)) return hi until hi + quote.length
        }
        return null
    }

    /** How far from its last place (in characters, each way) a comment's words are looked for first. */
    private const val NEAR = 4_096

    /** How many whole-text searches have run (for tests: typing must not start one per keystroke). */
    val wholeTextSearches = java.util.concurrent.atomic.AtomicInteger()

    /** The quote's occurrence nearest [hint] anywhere in [text]: reads the whole text. */
    fun everywhere(text: String, quote: String, hint: Int): IntRange? {
        if (quote.isEmpty()) return null
        wholeTextSearches.incrementAndGet()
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
