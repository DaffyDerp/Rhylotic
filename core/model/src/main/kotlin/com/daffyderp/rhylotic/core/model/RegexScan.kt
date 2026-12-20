package com.daffyderp.rhylotic.core.model

/**
 * Every match of this pattern in [input], in order: what `Regex.findAll` gives, without its cost on
 * Android. Kotlin's `findAll` makes a new `java.util.regex.Matcher` for each next match, and on
 * Android a new matcher copies the whole input into ICU, so scanning a long note costs the whole
 * text once per match: a 100,000-word manuscript froze the app (the system's "not responding" trace
 * stopped in `MatcherNative.setInputImpl`). This walks one matcher with `find()`, copying the input
 * once. `StockRegexScanTest` keeps `findAll` out of the app's sources.
 */
fun Regex.scan(input: CharSequence): Sequence<MatchResult> = sequence {
    val m = toPattern().matcher(input)
    val names = groupNames(pattern)
    while (m.find()) {
        val n = m.groupCount()
        val values = ArrayList<String>(n + 1)
        val ranges = ArrayList<IntRange?>(n + 1)
        for (g in 0..n) {
            val s = m.start(g)
            if (s < 0) { values += ""; ranges += null } else { values += input.subSequence(s, m.end(g)).toString(); ranges += s until m.end(g) }
        }
        // Named groups (a Replace's ${name}): their place, if they took part in this match.
        val named = if (names.isEmpty()) emptyMap() else names.associateWith { name ->
            val s = m.start(name)
            if (s < 0) null else MatchGroup(input.subSequence(s, m.end(name)).toString(), s until m.end(name))
        }
        yield(ScannedMatch(values, ranges, named))
    }
}

/** The names of a pattern's named groups, `(?<name>…)` (not the look-behinds `(?<=` and `(?<!`). */
internal fun groupNames(pattern: String): List<String> {
    val out = ArrayList<String>()
    var i = 0
    while (i < pattern.length) {
        val c = pattern[i]
        if (c == '\\') { i += 2; continue }
        if (c == '(' && pattern.startsWith("(?<", i) && i + 3 < pattern.length && pattern[i + 3].isLetter()) {
            val end = pattern.indexOf('>', i + 3)
            if (end > 0) out += pattern.substring(i + 3, end)
        }
        i++
    }
    return out
}

private class ScannedMatch(override val groupValues: List<String>, private val ranges: List<IntRange?>, private val named: Map<String, MatchGroup?>) : MatchResult {
    override val range: IntRange get() = ranges[0]!!
    override val value: String get() = groupValues[0]
    override val groups: MatchGroupCollection = object : AbstractCollection<MatchGroup?>(), MatchNamedGroupCollection {
        override val size: Int get() = groupValues.size
        override fun iterator(): Iterator<MatchGroup?> = groupValues.indices.asSequence().map { get(it) }.iterator()
        override fun get(index: Int): MatchGroup? = ranges[index]?.let { MatchGroup(groupValues[index], it) }
        override fun get(name: String): MatchGroup? {
            require(name in named) { "No group named $name" }
            return named[name]
        }
    }
    /** Not supported: [scan] gives the matches as a sequence; walk that instead. */
    override fun next(): MatchResult? = throw UnsupportedOperationException("walk Regex.scan's sequence instead of next()")
}

/** How many times this pattern matches in [input]: one matcher, no match objects (word counts of long notes). */
fun Regex.countIn(input: CharSequence): Int {
    val m = toPattern().matcher(input)
    var n = 0
    while (m.find()) n++
    return n
}
