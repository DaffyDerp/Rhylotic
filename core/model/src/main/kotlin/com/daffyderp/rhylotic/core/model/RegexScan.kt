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
    while (m.find()) {
        val n = m.groupCount()
        val values = ArrayList<String>(n + 1)
        val ranges = ArrayList<IntRange?>(n + 1)
        for (g in 0..n) {
            val s = m.start(g)
            if (s < 0) { values += ""; ranges += null } else { values += input.subSequence(s, m.end(g)).toString(); ranges += s until m.end(g) }
        }
        yield(ScannedMatch(values, ranges))
    }
}

private class ScannedMatch(override val groupValues: List<String>, private val ranges: List<IntRange?>) : MatchResult {
    override val range: IntRange get() = ranges[0]!!
    override val value: String get() = groupValues[0]
    override val groups: MatchGroupCollection = object : AbstractCollection<MatchGroup?>(), MatchGroupCollection {
        override val size: Int get() = groupValues.size
        override fun iterator(): Iterator<MatchGroup?> = groupValues.indices.asSequence().map { get(it) }.iterator()
        override fun get(index: Int): MatchGroup? = ranges[index]?.let { MatchGroup(groupValues[index], it) }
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
