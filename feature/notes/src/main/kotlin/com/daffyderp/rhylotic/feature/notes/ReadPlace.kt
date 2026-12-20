package com.daffyderp.rhylotic.feature.notes

/**
 * Keeping the writer's place between Write and Read: which of Read's blocks holds a place in the
 * text, and where in the text a block of Read begins. Read's blocks don't carry their source, so
 * both are worked out by parsing the text up to a line (the blocks before a line are the same
 * whether or not the rest follows). Called off the main thread, once per switch.
 */
internal object ReadPlace {
    /** The index (in Read's blocks for [md] under [title]) of the block holding [offset]. */
    fun blockAt(md: String, title: String?, offset: Int): Int {
        val at = offset.coerceIn(0, md.length)
        val end = md.indexOf('\n', at).let { if (it < 0) md.length else it }
        return (countBlocks(md.substring(0, end), title) - 1).coerceAtLeast(0)
    }

    /** Where in [md] the block at [index] of Read's blocks begins: the start of the first line that reaches it. */
    fun offsetOf(md: String, title: String?, index: Int): Int {
        if (index <= 0 && countBlocks(md.substring(0, md.indexOf('\n').let { if (it < 0) md.length else it }), title) > 0) return 0
        // Line starts, then the first line whose text-so-far holds index + 1 blocks (the count only grows).
        val starts = ArrayList<Int>().apply { add(0); md.forEachIndexed { i, c -> if (c == '\n') add(i + 1) } }
        var lo = 0; var hi = starts.size - 1
        while (lo < hi) {
            val mid = (lo + hi) / 2
            val end = md.indexOf('\n', starts[mid]).let { if (it < 0) md.length else it }
            if (countBlocks(md.substring(0, end), title) >= index + 1) hi = mid else lo = mid + 1
        }
        return starts[lo]
    }

    private fun countBlocks(prefix: String, title: String?): Int =
        withoutRepeatedTitle(parseBlocks(prefix), title).count { it !is MdBlock.Footnotes }
}
