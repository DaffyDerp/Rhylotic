package com.daffyderp.rhylotic.feature.notes

/**
 * The title repeated as the body's opening heading (`# The north bed` under the title
 * "The north bed") is shown once in reading mode: the heading is dropped from what is drawn.
 * The stored body is never changed, so raw mode still shows it.
 */

/**
 * True when [heading] says the same as [title]: compared without case, surrounding space,
 * Markdown emphasis or links, a closing `#` run, or trailing punctuation.
 */
internal fun repeatsTitle(heading: String, title: String): Boolean {
    val t = titleKey(title)
    return t.isNotEmpty() && titleKey(heading) == t
}

/** [blocks] without an opening heading (any level) that repeats [title]. */
internal fun withoutRepeatedTitle(blocks: List<MdBlock>, title: String?): List<MdBlock> {
    val first = blocks.firstOrNull() as? MdBlock.Heading ?: return blocks
    return if (title != null && repeatsTitle(first.text, title)) blocks.drop(1) else blocks
}

private val closingHashes = Regex("""\s+#+\s*$""")
private val spaces = Regex("""\s+""")

private fun Char.isTrailingPunctuation(): Boolean = when (Character.getType(this).toByte()) {
    Character.OTHER_PUNCTUATION, Character.DASH_PUNCTUATION -> true
    else -> false
}

/** The comparable form of a title or heading. */
internal fun titleKey(text: String): String =
    spokenText(text.replace(closingHashes, ""))
        .trimEnd { it.isWhitespace() || it.isTrailingPunctuation() }
        .replace(spaces, " ")
        .trim()
        .lowercase()
