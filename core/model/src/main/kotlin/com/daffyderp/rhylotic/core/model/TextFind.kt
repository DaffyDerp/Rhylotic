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

    fun matches(text: String, query: String, limit: Int = 5_000): List<IntRange> = folded(text, query, limit, wholeWord = false)

    /** Accent- and case-blind matches; with [wholeWord], only those standing as whole words (checked as found, so none are missed). */
    private fun folded(text: String, query: String, limit: Int, wholeWord: Boolean): List<IntRange> {
        val q = fold(query.trim()).first
        if (q.isEmpty()) return emptyList()
        val (t, map) = fold(text)
        val out = ArrayList<IntRange>()
        var at = t.indexOf(q)
        while (at >= 0 && out.size < limit) {
            val r = map[at]..map[at + q.length - 1]
            if (!wholeWord || atWordEdges(text, r)) { out += r; at = t.indexOf(q, at + q.length) }
            else at = t.indexOf(q, at + 1)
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

    /** The pattern for [query] under regex [options]; with Whole words, a match must stand alone (no letter, digit or _ either side). */
    private fun pattern(query: String, options: Options): Regex {
        val src = if (options.wholeWord) "(?<![\\p{L}\\p{Nd}_])(?:$query)(?![\\p{L}\\p{Nd}_])" else query
        return Regex(src, if (options.matchCase) emptySet() else setOf(RegexOption.IGNORE_CASE))
    }

    /** Every match of [query] in [text] under [options]. Plain options behave like [matches]. */
    fun matches(text: String, query: String, options: Options, limit: Int = 5_000): List<IntRange> =
        matches(text, query, options, limit, deadline = Long.MAX_VALUE)

    /**
     * As [matches], but a regular expression that runs past [deadline] ([System.nanoTime]) throws
     * [TooSlow] instead of freezing whoever asked (a pattern like `(a+)+b` can take years).
     */
    fun matches(text: String, query: String, options: Options, limit: Int, deadline: Long): List<IntRange> {
        if (query.isEmpty()) return emptyList()
        return when {
            options.regex -> {
                val re = try { pattern(query, options) } catch (e: Exception) { return emptyList() }
                val input: CharSequence = if (deadline == Long.MAX_VALUE) text else Budgeted(text, deadline)
                try {
                    re.scan(input).filter { !it.range.isEmpty() }.map { it.range }.take(limit).toList()
                } catch (e: StackOverflowError) { throw TooSlow("Pattern too complex") }
            }
            options.matchCase -> {
                val out = ArrayList<IntRange>(); var at = text.indexOf(query)
                while (at >= 0 && out.size < limit) {
                    val r = at until at + query.length
                    if (!options.wholeWord || atWordEdges(text, r)) { out += r; at = text.indexOf(query, at + query.length) }
                    else at = text.indexOf(query, at + 1)
                }
                out
            }
            else -> folded(text, query, limit, options.wholeWord)
        }
    }

    /** What finding gave: the matches, or why there are none ("Pattern too slow", a bad pattern). */
    data class Found(val matches: List<IntRange>, val error: String? = null)

    /**
     * Matches for the find bar, within [budgetMs] of work: a pattern that would take longer reports
     * "Pattern too slow" rather than hold up the note. Safe to run off the main thread.
     */
    fun find(text: String, query: String, options: Options, budgetMs: Long = 300, limit: Int = 5_000): Found {
        if (options.regex) regexError(query)?.let { return Found(emptyList(), it) }
        return try { Found(matches(text, query, options, limit, System.nanoTime() + budgetMs * 1_000_000)) } catch (e: TooSlow) { Found(emptyList(), e.message) }
    }

    /** A regular expression ran out of time (or stack). */
    class TooSlow(message: String = "Pattern too slow") : RuntimeException(message, null, false, false)

    /** [s] for a regex to read, which gives up (throws [TooSlow]) once [deadline] has passed. */
    private class Budgeted(private val s: String, private val deadline: Long) : CharSequence {
        private var reads = 0
        override val length: Int get() = s.length
        override fun get(index: Int): Char {
            // The clock is read every 4,096 characters looked at: cheap, and still within a millisecond.
            if (++reads and 0xFFF == 0 && System.nanoTime() > deadline) throw TooSlow()
            return s[index]
        }
        override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = s.subSequence(startIndex, endIndex)
        override fun toString(): String = s
    }

    /**
     * What [match] becomes when replaced with [replacement]. With regex on, `$1`, `${name}` and
     * `$0` refer to the match's groups (as in most editors); otherwise the replacement is literal.
     */
    fun replacementFor(text: String, match: IntRange, query: String, replacement: String, options: Options, deadline: Long = Long.MAX_VALUE): String {
        if (!options.regex) return replacement
        val re = try { pattern(query, options) } catch (e: Exception) { return replacement }
        // Matched at the match's own place (lookbehind still sees the text before it), within the
        // budget: a runaway pattern throws [TooSlow] rather than hold up the note.
        val input: CharSequence = if (deadline == Long.MAX_VALUE) text else Budgeted(text, deadline)
        val m = try { re.matchAt(input, match.first) } catch (e: StackOverflowError) { throw TooSlow("Pattern too complex") }
            ?.takeIf { it.range == match } ?: return replacement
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
        return replaceAt(text, all.getOrNull(index) ?: return null, query, replacement, options)
    }

    /**
     * Replaces every match; returns the new text and how many were replaced. A regular expression
     * that runs past [deadline] ([System.nanoTime]) throws [TooSlow] and replaces nothing.
     */
    fun replaceAll(text: String, query: String, replacement: String, options: Options, deadline: Long = Long.MAX_VALUE): Pair<String, Int> =
        replaceAll(text, query, replacement, options, deadline, cursor = 0).let { it.text to it.count }

    /** What Replace all made: the new text, how many it replaced, and where a cursor in the old text is now. */
    data class Replaced(val text: String, val count: Int, val cursor: Int)

    /**
     * Replace all, keeping track of [cursor]: it moves with the words it was among (replacements
     * before it shift it by their change in length; one around it puts it after the new words), so
     * renaming a character doesn't leave the cursor in the middle of a different word.
     */
    fun replaceAll(text: String, query: String, replacement: String, options: Options, deadline: Long = Long.MAX_VALUE, cursor: Int): Replaced {
        if (query.isEmpty()) return Replaced(text, 0, cursor)
        val sb = StringBuilder(text.length); var last = 0; var n = 0
        var at = cursor.coerceIn(0, text.length)
        fun replaced(r: IntRange, with: String) {
            sb.append(text, last, r.first).append(with); last = r.last + 1; n++
            when {
                r.last + 1 <= cursor -> at += with.length - (r.last + 1 - r.first)
                // The cursor was inside this match: it goes after the new words (the builder ends with them).
                r.first < cursor -> at = sb.length
            }
        }
        if (options.regex) {
            val re = try { pattern(query, options) } catch (e: Exception) { return Replaced(text, 0, cursor) }
            val input: CharSequence = if (deadline == Long.MAX_VALUE) text else Budgeted(text, deadline)
            try {
                for (m in re.scan(input)) {
                    if (m.range.isEmpty()) continue
                    replaced(m.range, buildReplacement(m, replacement))
                }
            } catch (e: StackOverflowError) { throw TooSlow("Pattern too complex") }
        } else {
            for (r in matches(text, query, options, limit = Int.MAX_VALUE / 4)) replaced(r, replacement)
        }
        if (n == 0) return Replaced(text, 0, cursor)
        sb.append(text, last, text.length)
        return Replaced(sb.toString(), n, at.coerceIn(0, sb.length))
    }

    /** Replaces [match] (one of [matches]' results for this text) with [replacement]; returns the new text and where the cursor goes. */
    fun replaceAt(text: String, match: IntRange, query: String, replacement: String, options: Options, deadline: Long = Long.MAX_VALUE): Pair<String, Int>? {
        if (match.first < 0 || match.last >= text.length) return null
        val with = replacementFor(text, match, query, replacement, options, deadline)
        return text.substring(0, match.first) + with + text.substring(match.last + 1) to match.first + with.length
    }

    /**
     * [ranges] (in order, as found) carried through an edit that replaced [removed] characters at
     * [at] with [inserted] ones: those after it move by the difference, those before stay, and any
     * the edit touched (overlapping it, or right against it, where it may have changed the match)
     * are dropped. So highlights stay put while typing until the next search says where they are.
     */
    fun shifted(ranges: List<IntRange>, at: Int, removed: Int, inserted: Int): List<IntRange> {
        if (ranges.isEmpty()) return ranges
        val end = at + removed; val delta = inserted - removed
        val out = ArrayList<IntRange>(ranges.size)
        for (r in ranges) when {
            r.last + 1 < at -> out += r
            r.first > end -> out += (r.first + delta)..(r.last + delta)
            else -> {} // touched
        }
        return out
    }

    /** The match to show first: the one at or after [cursor], else the first. */
    fun nearest(matches: List<IntRange>, cursor: Int): Int = matches.indexOfFirst { it.first >= cursor }.let { if (it < 0) 0 else it }

    /** Minutes to read at 200 words a minute, at least 1 once there are words. */
    fun readingMinutes(words: Int): Int = if (words == 0) 0 else maxOf(1, Math.round(words / 200.0).toInt())
}
