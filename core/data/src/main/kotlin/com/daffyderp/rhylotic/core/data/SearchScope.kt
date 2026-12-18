package com.daffyderp.rhylotic.core.data

/** Where a search looks. */
sealed interface SearchScope {
    data object Everywhere : SearchScope
    /** A folder and everything inside it. */
    data class InFolder(val folderIds: Set<String>, val name: String) : SearchScope
    data class WithTag(val tag: String) : SearchScope
}

internal object Snippets {
    const val START = '\u0001'
    const val END = '\u0002'

    /** Tidies an FTS snippet for a one-line preview: no Markdown punctuation, front matter or line breaks; markers kept. */
    fun tidy(raw: String): String = raw
        .replace(Regex("(?m)^---$"), " ")
        .replace(Regex("(?m)^#{1,6}\\s+"), "")
        .replace(Regex("(?m)^\\s*[-*+]\\s+(\\[[ xX]]\\s+)?"), "")
        .replace(Regex("\\[\\[([^\\]|]+)(\\|[^\\]]*)?]]"), "$1")
        .replace(Regex("[*_~`>]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
}
