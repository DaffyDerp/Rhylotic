package com.daffyderp.rhylotic.feature.notes.editor

import android.content.Context
import java.time.LocalDate

/**
 * Words written per day, for the editor's session line ("312 words today · 4-day streak").
 *
 * Counted as words added while writing (deleting doesn't subtract below what was written that
 * day, so revising never feels like losing ground). A streak is consecutive days, ending today
 * or yesterday, on each of which at least [STREAK_MIN] words were written. Kept on this phone
 * only, as a small map of date to count; days older than a year are dropped.
 */
class WritingStats(private val days: MutableMap<LocalDate, Int> = mutableMapOf()) {

    /** Records that a note went from [before] to [after] words on [day]. */
    fun record(before: Int, after: Int, day: LocalDate) {
        val added = after - before
        if (added <= 0) return
        days[day] = (days[day] ?: 0) + added
        val cutoff = day.minusDays(366)
        days.keys.removeAll { it.isBefore(cutoff) }
    }

    fun wordsOn(day: LocalDate): Int = days[day] ?: 0

    /** Consecutive writing days ending today (or yesterday, if today hasn't started yet). */
    fun streak(today: LocalDate): Int {
        var d = if (wordsOn(today) >= STREAK_MIN) today else today.minusDays(1)
        var n = 0
        while (wordsOn(d) >= STREAK_MIN) { n++; d = d.minusDays(1) }
        return n
    }

    /** The line shown under the title while writing, or null on a day with nothing written yet. */
    fun line(today: LocalDate): String? {
        val words = wordsOn(today)
        val streak = streak(today)
        if (words == 0 && streak < 2) return null
        val parts = mutableListOf<String>()
        if (words > 0) parts += "%,d word%s today".format(words, if (words == 1) "" else "s")
        if (streak >= 2) parts += "$streak-day streak"
        return parts.joinToString("  ·  ")
    }

    fun encode(): String = days.entries.sortedBy { it.key }.joinToString(";") { "${it.key}=${it.value}" }

    companion object {
        /** Words a day must have to keep a streak going. */
        const val STREAK_MIN = 50

        fun decode(s: String?): WritingStats = WritingStats(
            s.orEmpty().split(';').mapNotNull { p ->
                val (d, n) = p.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                runCatching { LocalDate.parse(d) to n.toInt() }.getOrNull()
            }.toMap().toMutableMap(),
        )

        private const val KEY = "days"
        fun load(context: Context): WritingStats = decode(context.getSharedPreferences("writing-stats", Context.MODE_PRIVATE).getString(KEY, null))
        fun save(context: Context, stats: WritingStats) {
            context.getSharedPreferences("writing-stats", Context.MODE_PRIVATE).edit().putString(KEY, stats.encode()).apply()
        }
    }
}
