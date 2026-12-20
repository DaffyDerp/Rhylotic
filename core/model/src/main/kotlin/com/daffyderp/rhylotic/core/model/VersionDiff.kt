package com.daffyderp.rhylotic.core.model

/**
 * What changed between an earlier version of a note and the text now, paragraph by paragraph,
 * with the words that changed inside a paragraph, and putting one paragraph back.
 *
 * Paragraphs are runs of non-blank lines. Restoring splices the current text at exact offsets, so
 * blank lines and everything outside the restored paragraph stay byte for byte as they are.
 */
object VersionDiff {
    data class Para(val text: String, val start: Int, val end: Int)

    enum class Kind { Same, Changed, Removed, Added }

    data class Chunk(
        val kind: Kind,
        /** The paragraph in the earlier version (null for Added). */
        val old: Para?,
        /** The paragraph now (null for Removed). */
        val new: Para?,
        /** For Removed: where in the current text it would go back. */
        val insertAt: Int = new?.start ?: 0,
    )

    data class Segment(val kind: Kind, val text: String)

    data class Restored(val text: String, /** Start of the paragraph put back (or where one was taken out). */ val at: Int)

    fun paragraphs(t: String): List<Para> {
        val out = ArrayList<Para>()
        var at = 0
        var start = -1
        var end = 0
        while (at <= t.length) {
            val nl = t.indexOf('\n', at).let { if (it < 0) t.length else it }
            val blank = t.substring(at, nl).isBlank()
            if (!blank) { if (start < 0) start = at; end = nl }
            else if (start >= 0) { out += Para(t.substring(start, end), start, end); start = -1 }
            if (nl >= t.length) break
            at = nl + 1
        }
        if (start >= 0) out += Para(t.substring(start, end), start, end)
        return out
    }

    /** The earlier version [old] against the current text [new]. */
    fun diff(old: String, new: String): List<Chunk> {
        val a = paragraphs(old)
        val b = paragraphs(new)
        val ops = lcs(a.map { it.text }, b.map { it.text })
        val out = ArrayList<Chunk>()
        var i = 0
        var j = 0
        var k = 0
        while (k < ops.size) {
            if (ops[k] == Op.Same) { out += Chunk(Kind.Same, a[i], b[j]); i++; j++; k++; continue }
            // A run of removals and additions: a paragraph is "changed" only if it pairs with one
            // that is still recognisably it (see [align]); the rest were cut or written since.
            val removed = ArrayList<Para>(); val added = ArrayList<Para>()
            while (k < ops.size && ops[k] != Op.Same) { if (ops[k] == Op.Del) removed += a[i++] else added += b[j++]; k++ }
            val firstNew = j - added.size
            // Where a cut paragraph goes back: after the current paragraph before it (or the start).
            var at = if (firstNew > 0) b[firstNew - 1].end else 0
            var ri = 0; var ai = 0
            // Between two pairs, written-since paragraphs come first and cut ones go back after them,
            // so restoring from the end keeps every earlier offset valid.
            fun gap(toR: Int, toA: Int) {
                while (ai < toA) { val p = added[ai++]; out += Chunk(Kind.Added, null, p); at = p.end }
                while (ri < toR) out += Chunk(Kind.Removed, removed[ri++], null, insertAt = at)
            }
            for ((r, n) in align(removed, added)) {
                gap(r, n)
                out += Chunk(Kind.Changed, removed[r], added[n]); at = added[n].end
                ri = r + 1; ai = n + 1
            }
            gap(removed.size, added.size)
        }
        check(i == a.size && j == b.size)
        return out
    }

    /**
     * Word-level changes inside a changed paragraph. Words are compared without the spaces around
     * them (so "inland." ending one paragraph is the same word as "inland. " inside the other), and
     * only words are marked: the spaces between a run of cut (or new) words belong to that run, so
     * a phrase reads as one mark, but a run never takes the space at either end of it. Spaces are
     * the current text's where the word is still there or new, the earlier version's after a cut word.
     */
    fun words(old: String, new: String): List<Segment> {
        val a = wordTokens(old); val b = wordTokens(new)
        val ops = lcs(a.words, b.words)
        // Each word in reading order, with its kind and the space that follows it where it came from.
        val items = ArrayList<Triple<Kind, String, String>>()
        var i = 0; var j = 0
        for (op in ops) when (op) {
            Op.Same -> { items += Triple(Kind.Same, b.words[j], b.after[j]); i++; j++ }
            Op.Del -> { items += Triple(Kind.Removed, a.words[i], a.after[i]); i++ }
            Op.Ins -> { items += Triple(Kind.Added, b.words[j], b.after[j]); j++ }
        }
        val out = ArrayList<Segment>()
        fun add(kind: Kind, s: String) {
            if (s.isEmpty()) return
            if (out.isNotEmpty() && out.last().kind == kind) out[out.size - 1] = Segment(kind, out.last().text + s) else out += Segment(kind, s)
        }
        add(Kind.Same, b.lead.ifEmpty { a.lead })
        for ((k, item) in items.withIndex()) {
            val (kind, word, after) = item
            add(kind, word)
            val next = items.getOrNull(k + 1)
            // Between two words there is always a space; at the end, only what the text had.
            val space = if (next == null) after else after.ifEmpty { " " }
            add(if (next != null && next.first == kind && kind != Kind.Same) kind else Kind.Same, space)
        }
        return out
    }

    /** A paragraph's words (as written, punctuation and all), the space before the first, and the space after each. */
    private class WordTokens(val lead: String, val words: List<String>, val after: List<String>)

    private fun wordTokens(s: String): WordTokens {
        val words = ArrayList<String>(); val after = ArrayList<String>()
        val found = Regex("\\S+").findAll(s).toList()
        for ((k, m) in found.withIndex()) {
            words += m.value
            after += s.substring(m.range.last + 1, found.getOrNull(k + 1)?.range?.first ?: s.length)
        }
        return WordTokens(s.substring(0, found.firstOrNull()?.range?.first ?: s.length), words, after)
    }

    /** Puts [chunk] back as it was in the earlier version, in [current] (the text the diff was made against). */
    fun restore(current: String, chunk: Chunk): Restored? = when (chunk.kind) {
        Kind.Same -> null
        Kind.Changed -> Restored(current.replaceRange(chunk.new!!.start, chunk.new.end, chunk.old!!.text), chunk.new.start)
        Kind.Added -> {
            val n = chunk.new!!
            // Take the paragraph and the blank lines before it (or after it, if it opens the note).
            var a = n.start; var b = n.end
            if (current.substring(0, n.start).isBlank()) { a = 0; while (b < current.length && current[b].isWhitespace()) b++ }
            else while (a > 0 && current[a - 1].isWhitespace()) a--
            Restored(current.removeRange(a, b), a)
        }
        Kind.Removed -> {
            val at = chunk.insertAt.coerceIn(0, current.length)
            val text = chunk.old!!.text
            if (at == 0) {
                val rest = current.trimStart('\n')
                Restored(text + (if (rest.isEmpty()) "" else "\n\n") + rest, 0)
            } else Restored(current.substring(0, at) + "\n\n" + text + current.substring(at), at + 2)
        }
    }

    /** How much changed, for the list of versions: paragraphs added, removed and changed. */
    data class Summary(val added: Int, val removed: Int, val changed: Int) { val none get() = added + removed + changed == 0 }
    fun summary(chunks: List<Chunk>) = Summary(chunks.count { it.kind == Kind.Added }, chunks.count { it.kind == Kind.Removed }, chunks.count { it.kind == Kind.Changed })

    /**
     * Which cut paragraphs [r] became which new ones [n], in order: pairs whose words are at least
     * [SIMILAR] alike (see [similarity]), chosen to make the pairs as alike as possible overall
     * (a small dynamic programme). Paragraphs not paired were cut or written since. A very long
     * run (a rewrite of a whole chapter) only pairs paragraphs near the same place in it.
     */
    private fun align(r: List<Para>, n: List<Para>): List<Pair<Int, Int>> {
        if (r.isEmpty() || n.isEmpty()) return emptyList()
        val rw = r.map { wordsOf(it.text) }; val nw = n.map { wordsOf(it.text) }
        val rows = r.size; val cols = n.size
        if (rows.toLong() * cols > MAX_PAIRS) {
            // Too many to weigh each against each: pair by place in the run, only where alike.
            return (0 until rows).map { x -> x to (x.toLong() * cols / rows).toInt() }
                .distinctBy { it.second }.filter { (x, y) -> similarity(rw[x], nw[y]) >= SIMILAR }
        }
        val s = Array(rows) { x -> DoubleArray(cols) { y -> similarity(rw[x], nw[y]).takeIf { it >= SIMILAR } ?: 0.0 } }
        // best[x][y]: the most likeness pairing r[x..] with n[y..] in order.
        val best = Array(rows + 1) { DoubleArray(cols + 1) }
        for (x in rows - 1 downTo 0) for (y in cols - 1 downTo 0) {
            best[x][y] = maxOf(best[x + 1][y], best[x][y + 1], if (s[x][y] > 0) s[x][y] + best[x + 1][y + 1] else 0.0)
        }
        val out = ArrayList<Pair<Int, Int>>()
        var x = 0; var y = 0
        while (x < rows && y < cols) when {
            s[x][y] > 0 && best[x][y] == s[x][y] + best[x + 1][y + 1] -> { out += x to y; x++; y++ }
            best[x][y] == best[x + 1][y] -> x++
            else -> y++
        }
        return out
    }

    /** A paragraph's words, lower-cased, without punctuation, for telling whether two are alike. */
    private fun wordsOf(s: String): List<String> = Regex("[\\p{L}\\p{N}]+(?:['’][\\p{L}\\p{N}]+)*").findAll(s.lowercase()).map { it.value }.toList()

    /** How alike two paragraphs' words are: 2 × the longest common subsequence ÷ both lengths (0..1). */
    internal fun similarity(a: List<String>, b: List<String>): Double {
        if (a.isEmpty() && b.isEmpty()) return 1.0
        if (a.isEmpty() || b.isEmpty()) return 0.0
        // Can't beat the words they share: skip the full comparison when even that is too few.
        val counts = HashMap<String, Int>(); a.forEach { counts.merge(it, 1, Int::plus) }
        var shared = 0; for (w in b) { val c = counts[w] ?: 0; if (c > 0) { shared++; counts[w] = c - 1 } }
        if (2.0 * shared / (a.size + b.size) < SIMILAR) return 0.0
        val (p, q) = if (a.size >= b.size) a to b else b to a
        var prev = IntArray(q.size + 1); var cur = IntArray(q.size + 1)
        for (x in p.indices) {
            for (y in q.indices) cur[y + 1] = if (p[x] == q[y]) prev[y] + 1 else maxOf(prev[y + 1], cur[y])
            val t = prev; prev = cur; cur = t
        }
        return 2.0 * prev[q.size] / (a.size + b.size)
    }

    /** Paragraphs at least this alike (see [similarity]) are one paragraph changed, not one cut and one written. */
    const val SIMILAR = 0.4
    private const val MAX_PAIRS = 40_000L

    private enum class Op { Same, Del, Ins }

    /**
     * The shortest edit script (Myers' O(ND) algorithm) as operations. Common ends are trimmed first;
     * the work grows with the number of differences, not the length, so a few changes in a long
     * novel are instant. Past [MAX_EDITS] differences it gives up gracefully: "everything changed".
     */
    private fun lcs(a: List<String>, b: List<String>): List<Op> {
        var pre = 0
        while (pre < a.size && pre < b.size && a[pre] == b[pre]) pre++
        var suf = 0
        while (suf < a.size - pre && suf < b.size - pre && a[a.size - 1 - suf] == b[b.size - 1 - suf]) suf++
        val x = a.subList(pre, a.size - suf); val y = b.subList(pre, b.size - suf)
        val mid = myers(x, y) ?: (List(x.size) { Op.Del } + List(y.size) { Op.Ins })
        return List(pre) { Op.Same } + mid + List(suf) { Op.Same }
    }

    private fun myers(x: List<String>, y: List<String>): List<Op>? {
        val n = x.size; val m = y.size
        if (n == 0) return List(m) { Op.Ins }
        if (m == 0) return List(n) { Op.Del }
        val max = n + m
        val off = max + 1
        val v = IntArray(2 * max + 3)
        // trace[d] holds v[-d..d] after step d.
        val trace = ArrayList<IntArray>()
        var found = -1
        loop@ for (d in 0..minOf(max, MAX_EDITS)) {
            var k = -d
            while (k <= d) {
                var px = if (k == -d || (k != d && v[off + k - 1] < v[off + k + 1])) v[off + k + 1] else v[off + k - 1] + 1
                var py = px - k
                while (px < n && py < m && x[px] == y[py]) { px++; py++ }
                v[off + k] = px
                if (px >= n && py >= m) { trace += v.copyOfRange(off - d, off + d + 1); found = d; break@loop }
                k += 2
            }
            trace += v.copyOfRange(off - d, off + d + 1)
        }
        if (found < 0) return null
        val ops = ArrayList<Op>(n + m)
        var cx = n; var cy = m
        for (d in found downTo 1) {
            val prev = trace[d - 1]
            fun pv(k: Int) = prev[k + d - 1]
            val k = cx - cy
            val prevK = if (k == -d || (k != d && pv(k - 1) < pv(k + 1))) k + 1 else k - 1
            val prevX = pv(prevK); val prevY = prevX - prevK
            while (cx > prevX && cy > prevY) { ops += Op.Same; cx--; cy-- }
            if (prevK == k + 1) { ops += Op.Ins; cy-- } else { ops += Op.Del; cx-- }
        }
        while (cx > 0 && cy > 0) { ops += Op.Same; cx--; cy-- }
        ops.reverse()
        return ops
    }

    /** At most this many differences are worked out (the trace is ~D² ints: 2,000 → 16 MB). */
    private const val MAX_EDITS = 2_000
}
