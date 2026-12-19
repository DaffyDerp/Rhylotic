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
        // Where a removed paragraph would go back: just after the last current paragraph seen.
        fun anchor(): Int = if (j > 0) b[j - 1].end else 0
        var k = 0
        while (k < ops.size) {
            if (ops[k] == Op.Same) { out += Chunk(Kind.Same, a[i], b[j]); i++; j++; k++; continue }
            // A run of removals and additions: pair them up as changes, the rest stay as they are.
            val removed = ArrayList<Para>(); val added = ArrayList<Para>()
            while (k < ops.size && ops[k] != Op.Same) { if (ops[k] == Op.Del) removed += a[i++] else added += b[j++]; k++ }
            val firstNew = j - added.size
            val at0 = if (firstNew > 0) b[firstNew - 1].end else 0
            val pairs = minOf(removed.size, added.size)
            for (p in 0 until pairs) out += Chunk(Kind.Changed, removed[p], added[p])
            for (p in pairs until added.size) out += Chunk(Kind.Added, null, added[p])
            val at = if (added.isNotEmpty()) added.last().end else at0
            for (p in pairs until removed.size) out += Chunk(Kind.Removed, removed[p], null, insertAt = at)
        }
        check(i == a.size && j == b.size)
        return out
    }

    /** Word-level changes inside a changed paragraph; spaces travel with the word before them. */
    fun words(old: String, new: String): List<Segment> {
        val a = tokens(old); val b = tokens(new)
        val ops = lcs(a, b)
        val out = ArrayList<Segment>()
        var i = 0; var j = 0
        fun add(kind: Kind, s: String) { if (out.isNotEmpty() && out.last().kind == kind) out[out.size - 1] = Segment(kind, out.last().text + s) else out += Segment(kind, s) }
        for (op in ops) when (op) {
            Op.Same -> { add(Kind.Same, a[i]); i++; j++ }
            Op.Del -> add(Kind.Removed, a[i++])
            Op.Ins -> add(Kind.Added, b[j++])
        }
        return out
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

    private fun tokens(s: String): List<String> = Regex("\\S+\\s*|\\s+").findAll(s).map { it.value }.toList()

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
