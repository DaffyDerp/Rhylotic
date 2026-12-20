package com.daffyderp.rhylotic.core.model

/**
 * Highlighter colours. The default is `==marked==` (Obsidian's, Bear's); a named colour is written
 * `<mark class="green">marked</mark>`, the HTML every Markdown app shows as a highlight (in its own
 * colour where it knows the name), so a note keeps its marks wherever it goes.
 */
object Highlights {
    /** The colours offered, in the order the toolbar shows them; the first is the default. */
    val NAMES = listOf("yellow", "green", "blue", "pink", "purple")

    /** What a colour is called on screen. */
    fun label(name: String): String = name.replaceFirstChar { it.uppercase() }

    /** [words] marked in [name] (the default yellow as `==words==`). */
    fun markup(words: String, name: String): String =
        if (name == NAMES.first()) "==$words==" else "<mark class=\"$name\">$words</mark>"
}
