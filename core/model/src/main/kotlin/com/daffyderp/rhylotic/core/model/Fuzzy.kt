package com.daffyderp.rhylotic.core.model

/**
 * Fuzzy matching for the quick switcher: the query's letters in order somewhere in the candidate,
 * scored so the matches a writer means come first — whole-word starts and runs of letters beat
 * scattered hits, earlier beats later, shorter titles beat longer ones.
 */
object Fuzzy {
    data class Match(val score: Int, /** Indices in the candidate that matched, for highlighting. */ val positions: List<Int>)

    fun match(query: String, candidate: String): Match? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return Match(0, emptyList())
        val c = candidate.lowercase()
        // Best of a greedy pass from each place the first letter appears (cheap, and good enough
        // for titles, which are short).
        var best: Match? = null
        var from = c.indexOf(q[0])
        while (from >= 0) {
            val m = greedy(q, c, from)
            if (m != null && (best == null || m.score > best.score)) best = m
            from = c.indexOf(q[0], from + 1)
        }
        return best
    }

    private fun greedy(q: String, c: String, start: Int): Match? {
        val pos = ArrayList<Int>(q.length)
        var i = start
        for (ch in q) {
            if (ch == ' ') continue
            while (i < c.length && c[i] != ch) i++
            if (i >= c.length) return null
            pos += i; i++
        }
        var score = 0
        for ((k, p) in pos.withIndex()) {
            val wordStart = p == 0 || !c[p - 1].isLetterOrDigit()
            score += 10
            if (wordStart) score += 18
            if (k > 0 && pos[k - 1] == p - 1) score += 14 // a run
            if (k > 0) score -= minOf(6, p - pos[k - 1] - 1) // gaps cost a little
        }
        if (pos.first() == 0) score += 20
        if (c.startsWith(q)) score += 40
        if (c == q) score += 60
        score -= pos.first() / 3
        score -= c.length / 8
        return Match(score, pos)
    }

    /** [items] that match [query], best first; ties keep their order (e.g. most recent first). */
    fun <T> rank(query: String, items: List<T>, text: (T) -> String): List<Pair<T, Match>> =
        items.mapIndexedNotNull { i, it -> match(query, text(it))?.let { m -> Triple(i, it, m) } }
            .sortedWith(compareByDescending<Triple<Int, T, Match>> { it.third.score }.thenBy { it.first })
            .map { it.second to it.third }
}
