package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.scan

/**
 * Turns what the user typed into a safe SQLite FTS4 MATCH expression.
 *
 * Every word becomes a prefix term (`word*`), so results appear while typing.
 * Quoted phrases stay phrases. FTS operators and punctuation typed by the user
 * are stripped, so a stray quote or dash never causes an SQL error.
 */
object SearchQuery {
    private val phrase = Regex("\"([^\"]+)\"")
    private val token = Regex("""[\p{L}\p{N}_]+""")

    /** The words a search looks for (lower case), for highlighting titles. */
    fun terms(input: String): List<String> =
        token.scan(input.replace("\"", " ")).map { it.value.lowercase() }
            .filterNot { it.uppercase() in setOf("AND", "OR", "NOT", "NEAR") }.distinct().toList()

    fun toMatch(input: String): String? {
        val parts = mutableListOf<String>()
        var rest = input
        phrase.scan(input).forEach { m ->
            val words = token.scan(m.groupValues[1]).map { it.value }.toList()
            if (words.isNotEmpty()) parts += "\"" + words.joinToString(" ") + "\""
        }
        rest = rest.replace(phrase, " ")
        token.scan(rest).map { it.value }
            .filterNot { it.uppercase() in setOf("AND", "OR", "NOT", "NEAR") }
            .forEach { parts += "$it*" }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }
}
