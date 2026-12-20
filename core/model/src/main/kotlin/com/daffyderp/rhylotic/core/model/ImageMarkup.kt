package com.daffyderp.rhylotic.core.model

/**
 * An image on its own line, `![Caption|60](att:id)`: the alt text is the caption, and an optional
 * `|N` (10–100) after it is the width as a percentage of the page (Obsidian writes sizes the same
 * place). Without one the image fills the page.
 */
object ImageMarkup {
    data class Image(val caption: String, val width: Int?, val target: String)

    private val LINE = Regex("""^\s*!\[([^\]\n]*)]\(([^)\s]+)\)\s*$""")
    private val SIZE = Regex("""^(.*?)\|\s*(\d{1,3})\s*%?\s*$""")

    fun parseLine(line: String): Image? {
        val m = LINE.matchEntire(line) ?: return null
        val (caption, width) = splitAlt(m.groupValues[1])
        return Image(caption, width, m.groupValues[2])
    }

    /** Caption and width from alt text. */
    fun splitAlt(alt: String): Pair<String, Int?> {
        val m = SIZE.matchEntire(alt) ?: return alt.trim() to null
        val w = m.groupValues[2].toInt()
        return if (w in 10..100) m.groupValues[1].trim() to (if (w == 100) null else w) else alt.trim() to null
    }

    /** The same line with the image at [width] percent (null or 100: full width). */
    fun withWidth(line: String, width: Int?): String? {
        val img = parseLine(line) ?: return null
        val indent = line.takeWhile { it.isWhitespace() }
        val alt = if (width == null || width >= 100) img.caption else "${img.caption}|${width.coerceIn(10, 100)}"
        return "$indent![$alt](${img.target})"
    }
}
