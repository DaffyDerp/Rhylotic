package com.daffyderp.rhylotic.core.model

import java.text.Normalizer

/**
 * Find in note: every place [query] occurs in [text], ignoring case and accents (so "cafe"
 * finds "Café"). Ranges index the original text, so they can be selected and highlighted.
 */
object TextFind {
    private val marks = Regex("\\p{M}+")

    /** Folded forms of non-ASCII characters, worked out once each (Unicode normalisation is slow). */
    private val folded = java.util.concurrent.ConcurrentHashMap<Char, String>()

    /**
     * [text] folded char by char, with the original index each folded char came from. Plain ASCII
     * takes a fast path, so a 50,000-word note folds in a few milliseconds.
     */
    private fun fold(text: String): Pair<String, IntArray> {
        val sb = StringBuilder(text.length); var map = IntArray(text.length + 16); var n = 0
        for (i in text.indices) {
            val ch = text[i]
            if (ch.code < 128) {
                if (n == map.size) map = map.copyOf(map.size * 2)
                sb.append(if (ch in 'A'..'Z') ch + 32 else ch); map[n++] = i
                continue
            }
            val f = folded.getOrPut(ch) { marks.replace(Normalizer.normalize(ch.toString(), Normalizer.Form.NFD), "").lowercase() }
            for (c in f) { if (n == map.size) map = map.copyOf(map.size * 2); sb.append(c); map[n++] = i }
        }
        return sb.toString() to map.copyOf(n)
    }

    fun matches(text: String, query: String, limit: Int = 5_000): List<IntRange> {
        val q = fold(query.trim()).first
        if (q.isEmpty()) return emptyList()
        val (t, map) = fold(text)
        val out = ArrayList<IntRange>()
        var at = t.indexOf(q)
        while (at >= 0 && out.size < limit) {
            out += map[at]..map[at + q.length - 1]
            at = t.indexOf(q, at + q.length)
        }
        return out
    }

    /** The match to show first: the one at or after [cursor], else the first. */
    fun nearest(matches: List<IntRange>, cursor: Int): Int = matches.indexOfFirst { it.first >= cursor }.let { if (it < 0) 0 else it }

    /** Minutes to read at 200 words a minute, at least 1 once there are words. */
    fun readingMinutes(words: Int): Int = if (words == 0) 0 else maxOf(1, Math.round(words / 200.0).toInt())
}
