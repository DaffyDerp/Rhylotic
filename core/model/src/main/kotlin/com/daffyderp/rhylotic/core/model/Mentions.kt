package com.daffyderp.rhylotic.core.model

/**
 * Unlinked mentions: places where another note names this one in plain words, not as a [[link]].
 * Whole words only, any case, outside code, links and URLs. Linking one wraps those words as
 * `[[Title|words]]` (or `[[Title]]` when they are the title exactly), so the sentence still reads
 * as written.
 */
object Mentions {
    fun find(body: String, title: String): List<IntRange> {
        val t = title.trim()
        if (t.length < 2) return emptyList()
        val skip = protectedRanges(body)
        val out = ArrayList<IntRange>()
        val re = Regex("(?<![\\p{L}\\p{N}_])" + Regex.escape(t) + "(?![\\p{L}\\p{N}_])", RegexOption.IGNORE_CASE)
        for (m in re.findAll(body)) if (skip.none { m.range.first < it.last + 1 && it.first < m.range.last + 1 }) out += m.range
        return out
    }

    /** The body with the mention at [range] made into a link to [title]. */
    fun link(body: String, range: IntRange, title: String): String {
        val words = body.substring(range.first, range.last + 1)
        val link = if (words == title) "[[$title]]" else "[[$title|$words]]"
        return body.replaceRange(range.first, range.last + 1, link)
    }

    /** The sentence around a mention, for showing it in context (at most [max] characters). */
    fun context(body: String, range: IntRange, max: Int = 160): String {
        var a = range.first; var b = range.last + 1
        while (a > 0 && body[a - 1] != '\n' && !(body[a - 1] in ".!?" && a - 1 < range.first - 1 && body.getOrNull(a) == ' ')) a--
        while (b < body.length && body[b] != '\n' && body[b - 1] !in ".!?") b++
        var s = body.substring(a, b).trim()
        if (s.length > max) {
            val centre = range.first - a
            val from = (centre - max / 2).coerceIn(0, s.length - max)
            s = (if (from > 0) "…" else "") + s.substring(from, from + max).trim() + "…"
        }
        return s
    }

    private val CODE_FENCE = Regex("(?m)^(```|~~~)[^\n]*\n[\\s\\S]*?(^\\1[^\n]*$|\\z)")
    private val INLINE = Regex("`[^`\n]*`|\\[\\[[^\\]\n]*]]|\\[[^\\]\n]*]\\([^)\n]*\\)|https?://\\S+")

    private fun protectedRanges(body: String): List<IntRange> =
        (CODE_FENCE.findAll(body) + INLINE.findAll(body)).map { it.range }.toList()
}
