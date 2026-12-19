package com.daffyderp.rhylotic.core.model

/**
 * A note's word-count goal, kept in its front matter as `goal: 1000` so it travels with the note
 * (and reads as an ordinary property in Libraries 2 or any Markdown app).
 */
object WordGoal {
    const val KEY = "goal"

    data class Progress(val goal: Int, val words: Int) {
        val fraction: Float get() = (words.toFloat() / goal).coerceIn(0f, 1f)
        val reached: Boolean get() = words >= goal
        val text: String get() = if (reached) "Goal reached · %,d words".format(words) else "%,d of %,d words".format(words, goal)
    }

    fun goal(md: String): Int? = (Props.read(md)[KEY] as? PropValue.One)?.value?.trim()?.replace(",", "")?.toIntOrNull()?.takeIf { it > 0 }

    fun progress(md: String): Progress? = goal(md)?.let { Progress(it, Markdown.wordCount(md)) }

    /** Sets (or with null, removes) the goal. */
    fun set(md: String, goal: Int?): String = Props.write(md, KEY, goal?.takeIf { it > 0 }?.let { PropValue.One(it.toString()) })
}
