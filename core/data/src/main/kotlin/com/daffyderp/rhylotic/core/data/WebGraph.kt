package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.database.RhyloticDatabase

/** Notes as nodes and resolved [[links]] as undirected edges (indexes into [nodes]). */
data class WebGraph(val nodes: List<WebNode>, val edges: List<Pair<Int, Int>>) {
    val isEmpty: Boolean get() = edges.isEmpty()

    /** Index of the note with [id], or -1. */
    fun indexOf(id: String): Int = nodes.indexOfFirst { it.id == id }

    /** The note and everything within [depth] links of it. */
    fun neighbourhood(id: String, depth: Int = 2): WebGraph {
        val start = indexOf(id)
        if (start < 0) return this
        val adj = Array(nodes.size) { mutableListOf<Int>() }
        edges.forEach { (a, b) -> adj[a] += b; adj[b] += a }
        val keep = LinkedHashSet<Int>().apply { add(start) }
        var frontier = listOf(start)
        repeat(depth) { frontier = frontier.flatMap { adj[it] }.filter { keep.add(it) } }
        val newIndex = keep.withIndex().associate { (i, old) -> old to i }
        return WebGraph(
            keep.map { nodes[it] },
            edges.mapNotNull { (a, b) -> val na = newIndex[a]; val nb = newIndex[b]; if (na != null && nb != null) na to nb else null },
        )
    }
}

/** A note in the Web. [group] is its folder (null at the top level), for colour and clustering. */
data class WebNode(val id: String, val title: String, val degree: Int, val group: String? = null)

internal object WebGraphBuilder {
    /**
     * Links point at titles; they become edges when a live note has that title.
     * Only notes with at least one link are included (unlinked notes would just
     * scatter dots). Duplicate and self links are dropped. With more than [maxNodes]
     * linked notes, the most-linked are kept.
     */
    suspend fun build(db: RhyloticDatabase, maxNodes: Int): WebGraph {
        val titles = db.notes().allTitlesWithFolder()
        val byTitle = HashMap<String, String>(titles.size * 2)
        titles.forEach { if (it.title.isNotBlank()) byTitle.putIfAbsent(it.title.trim().lowercase(), it.id) }
        val titleOf = titles.associate { it.id to it.title }
        val folderOf = titles.associate { it.id to it.folderId }
        val pairs = LinkedHashSet<Pair<String, String>>()
        for (l in db.notes().allLinks()) {
            val to = byTitle[l.toTitleKey] ?: continue
            if (to == l.fromId) continue
            pairs += if (l.fromId < to) l.fromId to to else to to l.fromId
        }
        val degree = HashMap<String, Int>()
        pairs.forEach { (a, b) -> degree.merge(a, 1, Int::plus); degree.merge(b, 1, Int::plus) }
        val kept = degree.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(maxNodes).map { it.key }
        val index = kept.withIndex().associate { (i, id) -> id to i }
        return WebGraph(
            kept.map { WebNode(it, titleOf[it].orEmpty().ifBlank { "Untitled" }, degree.getValue(it), folderOf[it]) },
            pairs.mapNotNull { (a, b) -> val ia = index[a]; val ib = index[b]; if (ia != null && ib != null) ia to ib else null },
        )
    }
}
