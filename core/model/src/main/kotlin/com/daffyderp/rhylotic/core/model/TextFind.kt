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

    /** How to find: the default ignores case and accents; regex uses Java/Kotlin regular expressions. */
    data class Options(val matchCase: Boolean = false, val wholeWord: Boolean = false, val regex: Boolean = false) {
        val plain get() = !matchCase && !wholeWord && !regex
    }

    /** What's wrong with [query] as a regular expression, in a few words, or null if it's fine. */
    fun regexError(query: String): String? = if (query.isEmpty()) null else try { Regex(query); null } catch (e: Exception) {
        (e.message?.lineSequence()?.firstOrNull() ?: "Not a valid pattern").substringBefore(" near index").take(80)
    }

    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '_'
    private fun atWordEdges(text: String, r: IntRange) =
        (r.first == 0 || !isWordChar(text[r.first - 1])) && (r.last + 1 >= text.length || !isWordChar(text[r.last + 1]))

    /** Every match of [query] in [text] under [options]. Plain options behave like [matches]. */
    fun matches(text: String, query: String, options: Options, limit: Int = 5_000): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        val found: List<IntRange> = when {
            options.regex -> {
                val re = try { Regex(query, if (options.matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE)) } catch (e: Exception) { return emptyList() }
                re.findAll(text).filter { !it.range.isEmpty() }.map { it.range }.take(limit * 2).toList()
            }
            options.matchCase -> {
                val out = ArrayList<IntRange>(); var at = text.indexOf(query)
                while (at >= 0 && out.size < limit * 2) { out += at until at + query.length; at = text.indexOf(query, at + query.length) }
                out
            }
            else -> matches(text, query, limit * 2)
        }
        return (if (options.wholeWord) found.filter { atWordEdges(text, it) } else found).take(limit)
    }

    /**
     * What [match] becomes when replaced with [replacement]. With regex on, `$1`, `${name}` and
     * `$0` refer to the match's groups (as in most editors); otherwise the replacement is literal.
     */
    fun replacementFor(text: String, match: IntRange, query: String, replacement: String, options: Options): String {
        if (!options.regex) return replacement
        val re = Regex(query, if (options.matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE))
        val m = re.find(text, match.first)?.takeIf { it.range == match } ?: return replacement
        return buildReplacement(m, replacement)
    }

    private fun buildReplacement(m: MatchResult, replacement: String): String {
        val sb = StringBuilder(); var i = 0
        while (i < replacement.length) {
            val c = replacement[i]
            if (c == '\\' && i + 1 < replacement.length) { sb.append(replacement[i + 1]); i += 2; continue }
            if (c == '$' && i + 1 < replacement.length) {
                if (replacement[i + 1].isDigit()) {
                    var j = i + 1; while (j < replacement.length && replacement[j].isDigit()) j++
                    val g = replacement.substring(i + 1, j).toInt()
                    sb.append(m.groupValues.getOrNull(g) ?: ""); i = j; continue
                }
                if (replacement[i + 1] == '{') {
                    val close = replacement.indexOf('}', i + 2)
                    if (close > 0) {
                        val name = replacement.substring(i + 2, close)
                        sb.append(name.toIntOrNull()?.let { m.groupValues.getOrNull(it) } ?: runCatching { m.groups[name]?.value }.getOrNull() ?: "")
                        i = close + 1; continue
                    }
                }
            }
            sb.append(c); i++
        }
        return sb.toString()
    }

    /** Replaces the match at [index]; returns the new text and where the cursor goes (after the replacement). */
    fun replaceOne(text: String, query: String, replacement: String, options: Options, index: Int): Pair<String, Int>? {
        val all = matches(text, query, options)
        val r = all.getOrNull(index) ?: return null
        val with = replacementFor(text, r, query, replacement, options)
        return text.substring(0, r.first) + with + text.substring(r.last + 1) to r.first + with.length
    }

    /** Replaces every match; returns the new text and how many were replaced. */
    fun replaceAll(text: String, query: String, replacement: String, options: Options): Pair<String, Int> {
        val all = matches(text, query, options, limit = Int.MAX_VALUE / 4)
        if (all.isEmpty()) return text to 0
        val sb = StringBuilder(text.length); var last = 0
        for (r in all) { sb.append(text, last, r.first).append(replacementFor(text, r, query, replacement, options)); last = r.last + 1 }
        sb.append(text, last, text.length)
        return sb.toString() to all.size
    }

    /** The match to show first: the one at or after [cursor], else the first. */
    fun nearest(matches: List<IntRange>, cursor: Int): Int = matches.indexOfFirst { it.first >= cursor }.let { if (it < 0) 0 else it }

    /** Minutes to read at 200 words a minute, at least 1 once there are words. */
    fun readingMinutes(words: Int): Int = if (words == 0) 0 else maxOf(1, Math.round(words / 200.0).toInt())
}
