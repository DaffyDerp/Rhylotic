package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.scan

import java.time.LocalDate
import java.time.ZoneId

/**
 * A search with its operators taken out. What is left ([text]) goes to the full-text index; the
 * operators narrow the notes it may return. Unknown `word:value` pairs stay in the text, so a time
 * like `10:30` or a word with a colon still searches as typed.
 *
 * Operators (case doesn't matter, values may be quoted to hold spaces):
 * - `tag:novel` or `#novel` — has the tag, or one nested under it (`novel/draft`); `-tag:novel` hasn't
 * - `folder:"Novel drafts"` or `in:…` — in that folder or one inside it
 * - `title:word` — the word is in the title
 * - `-word` — leaves out notes with the word
 * - `has:task` (an open task), `has:done`, `has:image`, `has:link`, `has:comment`
 * - `no:tags` (untagged), `no:links` (links to no note, and none links to it)
 * - `is:pinned`, `is:locked`, `is:favorite` (or `is:starred`), `is:archived` (archived notes are
 *   left out of every other search)
 * - `status:draft` — has that status label (quote one with spaces)
 * - `before:2026-12-01`, `after:2026-11-30`, `on:2026-12-18` — last edited; also `today`, `yesterday`
 *   and `7d` (seven days ago)
 */
data class ParsedSearch(
    val text: String = "",
    val titleWords: List<String> = emptyList(),
    val exclude: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val notTags: List<String> = emptyList(),
    val folders: List<String> = emptyList(),
    val has: Set<Has> = emptySet(),
    val pinned: Boolean = false,
    val locked: Boolean = false,
    val favorite: Boolean = false,
    /** Only archived notes; without it, archived notes are left out. */
    val archived: Boolean = false,
    /** Has one of these status labels (any case). */
    val statuses: List<String> = emptyList(),
    /** Last edited on or after this day (inclusive). */
    val after: LocalDate? = null,
    /** Last edited before this day (exclusive). */
    val before: LocalDate? = null,
    /** Has none of these (`no:tags`, `no:links`). */
    val lacks: Set<Lacks> = emptySet(),
    /** Each operator as typed, in order, with a plain-words label: what a removable chip shows. */
    val operators: List<Operator> = emptyList(),
) {
    /** One operator: its label and where it sits in the typed search. */
    data class Operator(val label: String, val source: IntRange)

    /** The typed search without the operator at [index], spaces tidied. */
    fun without(input: String, index: Int): String {
        val r = operators.getOrNull(index)?.source ?: return input
        return (input.substring(0, r.first) + " " + input.substring(r.last + 1)).replace(Regex("\\s+"), " ").trim()
    }

    enum class Has { TASK, DONE, IMAGE, LINK, COMMENT }
    enum class Lacks { TAGS, LINKS }

    /** True when there is anything beyond free text, so results can't come from the index alone. */
    val hasFilters: Boolean
        get() = titleWords.isNotEmpty() || exclude.isNotEmpty() || tags.isNotEmpty() || notTags.isNotEmpty() ||
            folders.isNotEmpty() || has.isNotEmpty() || lacks.isNotEmpty() || pinned || locked || favorite || archived || statuses.isNotEmpty() || after != null || before != null

    /** Nothing to search for and nothing to filter by. */
    val isEmpty: Boolean get() = text.isBlank() && !hasFilters

    /** The FTS MATCH for the free text and title words; null when there are none. */
    fun match(): String? {
        val parts = listOfNotNull(SearchQuery.toMatch(text)) +
            titleWords.flatMap { w -> Regex("""[\p{L}\p{N}_]+""").scan(w).map { "title:${it.value}*" }.toList() }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" ")
    }

    /** Epoch millis bounds for [after] and [before] in [zone]. */
    fun editedRange(zone: ZoneId): LongRange {
        val lo = after?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MIN_VALUE
        val hi = before?.atStartOfDay(zone)?.toInstant()?.toEpochMilli()?.minus(1) ?: Long.MAX_VALUE
        return lo..hi
    }

    /** One short label per operator, in the order shown as chips under the search field. */
    fun labels(): List<String> = buildList {
        tags.forEach { add("#$it") }
        notTags.forEach { add("not #$it") }
        folders.forEach { add("in $it") }
        titleWords.forEach { add("title: $it") }
        exclude.forEach { add("without “$it”") }
        has.forEach { add(when (it) { Has.TASK -> "open tasks"; Has.DONE -> "done tasks"; Has.IMAGE -> "images"; Has.LINK -> "links"; Has.COMMENT -> "comments" }) }
        lacks.forEach { add(when (it) { Lacks.TAGS -> "no tags"; Lacks.LINKS -> "no links" }) }
        if (pinned) add("pinned")
        if (locked) add("locked")
        if (favorite) add("favourites")
        if (archived) add("archived")
        statuses.forEach { add("status $it") }
        if (after != null && before != null && before == after.plusDays(1)) add("edited $after")
        else {
            after?.let { add("edited since $it") }
            before?.let { add("edited before $it") }
        }
    }
}

object SearchOperators {
    /** A word, `key:value`, `key:"two words"`, `"a phrase"`, each possibly led by `-`. */
    private val piece = Regex("""(-?)(?:([A-Za-z]+):("[^"]*"|\S+)|(#[\p{L}\p{N}_/\-]+)|("[^"]*")|(\S+))""")

    fun parse(input: String, today: LocalDate = LocalDate.now()): ParsedSearch {
        val text = StringBuilder()
        val title = mutableListOf<String>(); val exclude = mutableListOf<String>()
        val tags = mutableListOf<String>(); val notTags = mutableListOf<String>(); val folders = mutableListOf<String>()
        val has = linkedSetOf<ParsedSearch.Has>(); val lacks = linkedSetOf<ParsedSearch.Lacks>()
        var pinned = false; var locked = false; var favorite = false; var archived = false
        val statuses = mutableListOf<String>()
        var after: LocalDate? = null; var before: LocalDate? = null
        val ops = mutableListOf<ParsedSearch.Operator>()

        fun keepText(s: String) { if (text.isNotEmpty()) text.append(' '); text.append(s) }

        for (m in piece.scan(input)) {
            val before0 = listOf(tags.size, notTags.size, folders.size, title.size, exclude.size, has.size, if (pinned) 1 else 0, if (locked) 1 else 0, after, before, if (favorite) 1 else 0, if (archived) 1 else 0, statuses.size, lacks.size)
            val neg = m.groupValues[1] == "-"
            val key = m.groupValues[2].lowercase()
            val rawValue = m.groupValues[3]
            val value = rawValue.removeSurrounding("\"").trim()
            val hash = m.groupValues[4]
            val phrase = m.groupValues[5]
            val word = m.groupValues[6]
            when {
                hash.isNotEmpty() -> hash.drop(1).trim('/').takeIf { it.isNotEmpty() }?.let { if (neg) notTags += it else tags += it }
                key.isNotEmpty() -> {
                    val handled = when (key) {
                        "tag" -> value.removePrefix("#").takeIf { it.isNotEmpty() }?.let { if (neg) notTags += it else tags += it } != null
                        "folder", "in" -> value.takeIf { it.isNotEmpty() }?.let { folders += it } != null
                        "title" -> value.takeIf { it.isNotEmpty() }?.let { title += it } != null
                        "has" -> when (value.lowercase()) {
                            "task", "tasks", "todo" -> has.add(ParsedSearch.Has.TASK).let { true }
                            "done" -> has.add(ParsedSearch.Has.DONE).let { true }
                            "image", "images", "picture", "photo" -> has.add(ParsedSearch.Has.IMAGE).let { true }
                            "link", "links" -> has.add(ParsedSearch.Has.LINK).let { true }
                            "comment", "comments" -> has.add(ParsedSearch.Has.COMMENT).let { true }
                            else -> false
                        }
                        "no" -> when (value.lowercase()) {
                            "tag", "tags" -> lacks.add(ParsedSearch.Lacks.TAGS).let { true }
                            "link", "links" -> lacks.add(ParsedSearch.Lacks.LINKS).let { true }
                            else -> false
                        }
                        "is" -> when (value.lowercase()) {
                            "pinned" -> { pinned = true; true }
                            "locked" -> { locked = true; true }
                            "favorite", "favourite", "favorites", "favourites", "starred", "star" -> { favorite = true; true }
                            "archived", "archive" -> { archived = true; true }
                            else -> false
                        }
                        "status" -> value.takeIf { it.isNotEmpty() }?.let { statuses += it } != null
                        "before" -> day(value, today)?.let { before = it } != null
                        "after", "since" -> day(value, today)?.let { after = it } != null
                        "on" -> day(value, today)?.let { after = it; before = it.plusDays(1) } != null
                        else -> false
                    }
                    if (!handled) keepText(m.value.removePrefix("-"))
                }
                phrase.isNotEmpty() -> if (neg) phrase.removeSurrounding("\"").trim().takeIf { it.isNotEmpty() }?.let { exclude += it } else keepText(phrase)
                word.isNotEmpty() -> if (neg) exclude += word else keepText(m.value)
            }
            val after0 = listOf(tags.size, notTags.size, folders.size, title.size, exclude.size, has.size, if (pinned) 1 else 0, if (locked) 1 else 0, after, before, if (favorite) 1 else 0, if (archived) 1 else 0, statuses.size, lacks.size)
            if (after0 != before0) {
                val label = ParsedSearch(
                    tags = tags.drop(before0[0] as Int), notTags = notTags.drop(before0[1] as Int), folders = folders.drop(before0[2] as Int),
                    titleWords = title.drop(before0[3] as Int), exclude = exclude.drop(before0[4] as Int), has = has.drop(before0[5] as Int).toSet(), lacks = lacks.drop(before0[13] as Int).toSet(),
                    pinned = pinned && before0[6] == 0, locked = locked && before0[7] == 0,
                    favorite = favorite && before0[10] == 0, archived = archived && before0[11] == 0, statuses = statuses.drop(before0[12] as Int),
                    after = after.takeIf { it != before0[8] }, before = before.takeIf { it != before0[9] },
                ).labels().joinToString(" ")
                ops += ParsedSearch.Operator(label, m.range)
            }
        }
        return ParsedSearch(
            text.toString().trim(), title, exclude, tags.distinct(), notTags.distinct(), folders.distinct(), has, pinned, locked,
            lacks = lacks, favorite = favorite, archived = archived, statuses = statuses.distinctBy { it.lowercase() }, after = after, before = before, operators = ops,
        )
    }

    private val daysAgo = Regex("""^(\d{1,4})d$""")

    private fun day(value: String, today: LocalDate): LocalDate? = when (value.lowercase()) {
        "today" -> today
        "yesterday" -> today.minusDays(1)
        else -> daysAgo.matchEntire(value.lowercase())?.let { today.minusDays(it.groupValues[1].toLong()) }
            ?: runCatching { LocalDate.parse(value) }.getOrNull()
    }
}
