package com.daffyderp.rhylotic.core.model

/**
 * A writing session started from a note: a timer (Pomodoro-style, say 25 minutes), a word target
 * (say 500 words), or both. Time is kept on the wall clock (when it started or last resumed, plus
 * what ran before a pause), so a session survives leaving the app and the app being killed; words
 * are the note's words now less its words when the session began (never below nothing).
 *
 * Pure state: the editor keeps it (encoded) on the phone and ticks the progress line from it.
 */
data class WritingSession(
    val noteId: String,
    val noteTitle: String,
    /** Minutes the timer runs, or null for no timer. */
    val minutes: Int?,
    /** Words to write, or null for no target. */
    val wordTarget: Int?,
    /** The note's words when the session began. */
    val startWords: Int,
    /** When the session began (wall clock, ms). */
    val startedAt: Long,
    /** Time run before the current stretch (ms), so pauses don't count. */
    val ranBefore: Long = 0,
    /** When the current stretch began, or null while paused. */
    val resumedAt: Long? = startedAt,
    /** The note's words as last counted (so a session can be summed up without the note open). */
    val lastWords: Int = startWords,
) {
    val paused: Boolean get() = resumedAt == null

    /** Time written so far (ms), pauses left out. */
    fun elapsed(now: Long): Long = ranBefore + (resumedAt?.let { (now - it).coerceAtLeast(0) } ?: 0)

    /** Time left on the timer (ms), or null without one. */
    fun remaining(now: Long): Long? = minutes?.let { (it * 60_000L - elapsed(now)).coerceAtLeast(0) }

    fun wordsAdded(words: Int = lastWords): Int = (words - startWords).coerceAtLeast(0)

    /** The timer has run out. */
    fun timeUp(now: Long): Boolean = minutes != null && elapsed(now) >= minutes * 60_000L

    /** The word target is met (a target-only session ends there; with a timer it runs on). */
    fun targetMet(words: Int = lastWords): Boolean = wordTarget != null && wordsAdded(words) >= wordTarget

    /** Whether the session is over by itself: its time is up, or (with no timer) its words are written. */
    fun finished(now: Long, words: Int = lastWords): Boolean = timeUp(now) || (minutes == null && targetMet(words))

    /** How far along it is (0–1): by time with a timer, else by words. */
    fun progress(now: Long, words: Int = lastWords): Float = when {
        minutes != null -> (elapsed(now).toFloat() / (minutes * 60_000L)).coerceIn(0f, 1f)
        wordTarget != null -> (wordsAdded(words).toFloat() / wordTarget).coerceIn(0f, 1f)
        else -> 0f
    }

    fun pause(now: Long): WritingSession = if (paused) this else copy(ranBefore = elapsed(now), resumedAt = null)
    fun resume(now: Long): WritingSession = if (!paused) this else copy(resumedAt = now)
    fun counted(words: Int): WritingSession = if (words == lastWords) this else copy(lastWords = words)

    /**
     * The session ended at [now] with the note at [words]: what it comes to. A timer's time is
     * capped at the timer (a session left to run out while away counts only its own minutes).
     */
    fun end(now: Long, words: Int = lastWords): Record {
        val ms = minutes?.let { minOf(elapsed(now), it * 60_000L) } ?: elapsed(now)
        val added = wordsAdded(words)
        return Record(
            noteId = noteId, noteTitle = noteTitle, endedAt = now, durationMs = ms, words = added,
            minutes = minutes, wordTarget = wordTarget,
            reached = (minutes == null || ms >= minutes * 60_000L) && (wordTarget == null || added >= wordTarget),
        )
    }

    /** One line, the way the editor's quiet progress line reads it. */
    fun line(now: Long, words: Int = lastWords): List<String> {
        val parts = mutableListOf<String>()
        parts += if (paused) "Session paused" else "Session"
        remaining(now)?.let { parts += minutesLeft(it) }
        if (minutes == null) parts += duration(elapsed(now))
        val added = wordsAdded(words)
        parts += wordTarget?.let { "%,d of %,d words".format(added, it) } ?: words(added)
        return parts
    }

    fun encode(): String = listOf(
        noteId, noteTitle.replace('\t', ' ').replace('\n', ' '), minutes?.toString().orEmpty(), wordTarget?.toString().orEmpty(),
        startWords.toString(), startedAt.toString(), ranBefore.toString(), resumedAt?.toString().orEmpty(), lastWords.toString(),
    ).joinToString("\t")

    /** A session as it ended, kept for Statistics. */
    data class Record(
        val noteId: String,
        val noteTitle: String,
        val endedAt: Long,
        val durationMs: Long,
        val words: Int,
        val minutes: Int?,
        val wordTarget: Int?,
        /** Ran its full time and met its target (whichever it had). */
        val reached: Boolean,
    ) {
        /** Words a minute, over the time written (a session under a minute counts as one). */
        val pace: Int get() = if (words == 0) 0 else Math.round(words / maxOf(1.0, durationMs / 60_000.0)).toInt()

        fun encode(): String = listOf(
            noteId, noteTitle.replace('\t', ' ').replace('\n', ' '), endedAt.toString(), durationMs.toString(), words.toString(),
            minutes?.toString().orEmpty(), wordTarget?.toString().orEmpty(), if (reached) "1" else "0",
        ).joinToString("\t")

        companion object {
            fun decode(s: String): Record? = runCatching {
                val f = s.split('\t')
                Record(f[0], f[1], f[2].toLong(), f[3].toLong(), f[4].toInt(), f[5].toIntOrNull(), f[6].toIntOrNull(), f[7] == "1")
            }.getOrNull()
        }
    }

    companion object {
        /** Ready-made lengths and targets, the ones the start slip offers first. */
        val MINUTES = listOf(15, 25, 45, 60)
        val TARGETS = listOf(250, 500, 1000, 2000)

        fun decode(s: String?): WritingSession? = s?.takeIf { it.isNotBlank() }?.let {
            runCatching {
                val f = it.split('\t')
                WritingSession(
                    noteId = f[0], noteTitle = f[1], minutes = f[2].toIntOrNull(), wordTarget = f[3].toIntOrNull(),
                    startWords = f[4].toInt(), startedAt = f[5].toLong(), ranBefore = f[6].toLong(), resumedAt = f[7].toLongOrNull(),
                    lastWords = f.getOrNull(8)?.toIntOrNull() ?: f[4].toInt(),
                ).takeIf { s -> s.noteId.isNotEmpty() && (s.minutes != null || s.wordTarget != null) }
            }.getOrNull()
        }

        fun words(n: Int) = if (n == 1) "1 word" else "%,d words".format(n)

        /** "12 min left", "Under a minute left" (counted up, so 24:01 reads "25 min left"). */
        fun minutesLeft(ms: Long): String {
            if (ms <= 0) return "Time's up"
            if (ms < 60_000) return "Under a minute left"
            val m = (ms + 59_999) / 60_000
            return "$m min left"
        }

        /** "25 min", "1 h 5 min", "40 s". */
        fun duration(ms: Long): String {
            val s = ms / 1000
            if (s < 60) return "$s s"
            val m = (s + 30) / 60
            return if (m < 60) "$m min" else "${m / 60} h" + if (m % 60 != 0L) " ${m % 60} min" else ""
        }

        /** The sessions kept on the phone: newest first, at most [KEEP]. */
        fun decodeHistory(s: String?): List<Record> = s.orEmpty().split('\n').mapNotNull { if (it.isBlank()) null else Record.decode(it) }
        fun encodeHistory(records: List<Record>): String = records.sortedByDescending { it.endedAt }.take(KEEP).joinToString("\n") { it.encode() }
        const val KEEP = 400
    }
}
