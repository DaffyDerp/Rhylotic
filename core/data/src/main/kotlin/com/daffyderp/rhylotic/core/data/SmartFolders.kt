package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * A smart folder: a search kept as a place, with a name (and an icon and colour like a folder's).
 * Its notes are whatever the search finds now, with the search's operators ([SearchOperators]):
 * words, `#tags`, `status:`, `after:`/`before:` (edited), `is:favorite`…
 */
data class SmartFolder(
    val id: String,
    val name: String,
    val query: String,
    val icon: String? = null,
    /** A curated colour's key (NoteTint), or null. */
    val color: String? = null,
)

/** What a smart folder asks for, as chosen in its editor; [query] writes it as a search. */
data class SmartRule(
    val words: String = "",
    val tags: List<String> = emptyList(),
    val statuses: List<String> = emptyList(),
    /** Edited within this many days (null: any time). */
    val withinDays: Int? = null,
    /** Edited on or after / before these days (yyyy-mm-dd), when not [withinDays]. */
    val after: String? = null,
    val before: String? = null,
    val favoritesOnly: Boolean = false,
    /** Only notes with no tags; only notes no link leads to or from. */
    val untagged: Boolean = false,
    val unlinked: Boolean = false,
) {
    val isEmpty: Boolean get() = query().isBlank()

    fun query(): String = buildList {
        words.trim().takeIf { it.isNotEmpty() }?.let(::add)
        tags.forEach { t -> t.trim().removePrefix("#").takeIf { it.isNotEmpty() }?.let { add("#" + it.replace(' ', '-')) } }
        statuses.forEach { s -> s.trim().takeIf { it.isNotEmpty() }?.let { add("status:" + if (' ' in it) "\"$it\"" else it) } }
        if (withinDays != null) add("after:${withinDays}d")
        else {
            after?.takeIf { it.isNotBlank() }?.let { add("after:$it") }
            before?.takeIf { it.isNotBlank() }?.let { add("before:$it") }
        }
        if (favoritesOnly) add("is:favorite")
        if (untagged) add("no:tags")
        if (unlinked) add("no:links")
    }.joinToString(" ")

    companion object {
        /** Reads a smart folder's search back into its parts (for editing it); what it can't place stays in [words]. */
        fun of(query: String): SmartRule {
            val p = SearchOperators.parse(query)
            val within = Regex("""(?:^|\s)after:(\d{1,4})d(?:\s|$)""").find(query)?.groupValues?.get(1)?.toIntOrNull()
            val words = (listOf(p.text) + p.exclude.map { "-" + if (' ' in it) "\"$it\"" else it } + p.titleWords.map { "title:$it" } + p.folders.map { "in:" + if (' ' in it) "\"$it\"" else it } +
                // What the editor has no control for is kept as typed, so saving never drops it.
                p.notTags.map { "-#$it" } + p.has.map { "has:" + it.name.lowercase() } +
                listOfNotNull("is:pinned".takeIf { p.pinned }, "is:locked".takeIf { p.locked }, "is:archived".takeIf { p.archived }))
                .filter { it.isNotBlank() }.joinToString(" ")
            return SmartRule(
                words = words, tags = p.tags, statuses = p.statuses, withinDays = within,
                after = if (within == null) p.after?.toString() else null,
                before = p.before?.toString(), favoritesOnly = p.favorite,
                untagged = ParsedSearch.Lacks.TAGS in p.lacks, unlinked = ParsedSearch.Lacks.LINKS in p.lacks,
            )
        }
    }
}

/** Smart folders, kept in a small JSON file of the app's own (not in a note). */
class SmartFolderStore(private val file: File) {
    private val lock = Mutex()
    private val state = MutableStateFlow(read())
    val folders: StateFlow<List<SmartFolder>> = state.asStateFlow()

    fun get(id: String): SmartFolder? = state.value.firstOrNull { it.id == id }

    /** Adds or replaces (by id) a smart folder; a blank name or search is refused. Returns its id. */
    suspend fun save(f: SmartFolder): String? {
        if (f.name.isBlank() || f.query.isBlank()) return null
        val clean = f.copy(name = f.name.trim().take(60), query = f.query.trim())
        lock.withLock {
            val list = state.value.toMutableList()
            val i = list.indexOfFirst { it.id == clean.id }
            if (i >= 0) list[i] = clean else list += clean
            write(list)
        }
        return clean.id
    }

    suspend fun delete(id: String) = lock.withLock { write(state.value.filterNot { it.id == id }) }

    private suspend fun write(list: List<SmartFolder>) {
        state.value = list
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(encode(list))
            if (!tmp.renameTo(file)) { file.writeText(encode(list)); tmp.delete() }
        }
    }

    private fun read(): List<SmartFolder> = runCatching { if (file.exists()) decode(file.readText()) else emptyList() }.getOrDefault(emptyList())

    companion object {
        fun encode(list: List<SmartFolder>): String = JSONArray(list.map { f ->
            JSONObject().apply {
                put("id", f.id); put("name", f.name); put("query", f.query)
                f.icon?.let { put("icon", it) }; f.color?.let { put("color", it) }
            }
        }).toString()

        fun decode(text: String): List<SmartFolder> {
            val a = JSONArray(text)
            return List(a.length()) { a.getJSONObject(it) }.mapNotNull { o ->
                val id = o.optString("id"); val name = o.optString("name"); val q = o.optString("query")
                if (id.isBlank() || name.isBlank() || q.isBlank()) null
                else SmartFolder(id, name, q, o.optString("icon").takeIf { it.isNotBlank() }, o.optString("color").takeIf { it.isNotBlank() })
            }
        }
    }
}
