package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.database.RhyloticDatabase

/**
 * Notes as nodes and resolved [[links]] as undirected edges (indexes into [nodes]).
 * [lonely] holds notes with no links (degree 0), newest first and capped: they are not in [nodes],
 * not in the layout and not counted toward the node cap; the chart draws them apart (a ring).
 * [folders] are the folders that hold a note of the Web, with their parents, for the filter's tree.
 */
data class WebGraph(
    val nodes: List<WebNode>,
    val edges: List<Pair<Int, Int>>,
    val lonely: List<WebNode> = emptyList(),
    val folders: List<WebFolder> = emptyList(),
) {
    val isEmpty: Boolean get() = edges.isEmpty()

    /** Index of the note with [id], or -1. */
    fun indexOf(id: String): Int = nodes.indexOfFirst { it.id == id }

    /**
     * The note and everything within [depth] links of it. No lonely notes: none is within reach.
     */
    fun neighbourhood(id: String, depth: Int = 2): WebGraph {
        val start = indexOf(id)
        if (start < 0) return this
        val adj = Array(nodes.size) { mutableListOf<Int>() }
        edges.forEach { (a, b) -> adj[a] += b; adj[b] += a }
        val keep = LinkedHashSet<Int>().apply { add(start) }
        var frontier = listOf(start)
        repeat(depth) { frontier = frontier.flatMap { adj[it] }.filter { keep.add(it) } }
        return subgraph(keep.toList(), lonely = emptyList())
    }

    /**
     * Only the notes [filter] matches and the links between them (and its matching lonely notes).
     * [keep] stays whether or not it matches: the note a neighbourhood is around.
     * Degrees are left as they are: a star's size and its card say how linked the note is overall.
     */
    fun filtered(filter: WebFilter, keep: String? = null): WebGraph {
        if (!filter.isActive) return this
        val within = foldersWithin(filter.folderIds)
        val tagKeys = filter.tags.map { it.lowercase() }
        fun matches(n: WebNode): Boolean =
            (within.isEmpty() || n.group in within) &&
                (tagKeys.isEmpty() || n.tags.any { t -> val k = t.lowercase(); tagKeys.any { k == it || k.startsWith("$it/") } })
        return subgraph(nodes.indices.filter { matches(nodes[it]) || nodes[it].id == keep }, lonely = lonely.filter(::matches))
    }

    /** [ids] and every folder under them. */
    fun foldersWithin(ids: Set<String>): Set<String> {
        if (ids.isEmpty()) return emptySet()
        val children = folders.groupBy { it.parentId }
        val out = HashSet<String>()
        val stack = ArrayDeque(ids)
        while (stack.isNotEmpty()) { val f = stack.removeLast(); if (out.add(f)) children[f]?.forEach { stack += it.id } }
        return out
    }

    /**
     * The folder tree for the filter sheet: parents before children, each by name, with its depth
     * and the number of notes (linked or lonely) in it and its subfolders. Empty folders are left out.
     */
    fun folderTree(): List<WebFolderRow> {
        val counts = HashMap<String, Int>()
        val parent = folders.associate { it.id to it.parentId }
        for (n in nodes.asSequence() + lonely.asSequence()) {
            var f = n.group
            val seen = HashSet<String>()
            while (f != null && seen.add(f)) { counts.merge(f, 1, Int::plus); f = parent[f] }
        }
        val known = folders.mapTo(HashSet()) { it.id }
        val children = folders.filter { (counts[it.id] ?: 0) > 0 }
            .groupBy { it.parentId?.takeIf { p -> p in known } }
            .mapValues { (_, v) -> v.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }) }
        val out = ArrayList<WebFolderRow>()
        fun walk(p: String?, depth: Int) { children[p]?.forEach { out += WebFolderRow(it, depth, counts.getValue(it.id)); if (depth < 8) walk(it.id, depth + 1) } }
        walk(null, 0)
        return out
    }

    /** Every tag on a note of the Web (case folded, the first spelling kept), the most used first. */
    fun tagCounts(): List<Pair<String, Int>> {
        val spelling = LinkedHashMap<String, String>()
        val counts = HashMap<String, Int>()
        for (n in nodes.asSequence() + lonely.asSequence()) for (t in n.tags) {
            val k = t.lowercase()
            spelling.putIfAbsent(k, t); counts.merge(k, 1, Int::plus)
        }
        return spelling.entries.map { (k, t) -> t to counts.getValue(k) }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.first })
    }

    private fun subgraph(keep: List<Int>, lonely: List<WebNode>): WebGraph {
        val newIndex = HashMap<Int, Int>(keep.size * 2)
        keep.forEachIndexed { i, old -> newIndex[old] = i }
        return WebGraph(
            keep.map { nodes[it] },
            edges.mapNotNull { (a, b) -> val na = newIndex[a]; val nb = newIndex[b]; if (na != null && nb != null) na to nb else null },
            lonely,
            folders,
        )
    }
}

/**
 * A note in the Web. [group] is its folder id (null at the top level), for colour and clustering;
 * [folderName] that folder's name; [tags] its tags, explicit and inline.
 */
data class WebNode(
    val id: String,
    val title: String,
    val degree: Int,
    val group: String? = null,
    val tags: List<String> = emptyList(),
    val folderName: String? = null,
)

data class WebFolder(val id: String, val name: String, val parentId: String?)

/** A row of the filter sheet's folder tree. */
data class WebFolderRow(val folder: WebFolder, val depth: Int, val notes: Int)

/**
 * What the Web shows: notes in any of [folderIds] (or their subfolders) and carrying any of [tags]
 * (or a tag nested under one, `research/sources`). Within a kind any one matches; both kinds set,
 * a note needs both (research notes in Novel drafts). Empty shows everything.
 */
data class WebFilter(val folderIds: Set<String> = emptySet(), val tags: Set<String> = emptySet()) {
    val isActive: Boolean get() = folderIds.isNotEmpty() || tags.isNotEmpty()
    fun toggleFolder(id: String) = copy(folderIds = if (id in folderIds) folderIds - id else folderIds + id)
    fun toggleTag(tag: String): WebFilter {
        val had = tags.firstOrNull { it.equals(tag, ignoreCase = true) }
        return copy(tags = if (had != null) tags - had else tags + tag)
    }
}

internal object WebGraphBuilder {
    /**
     * Links point at titles; they become edges when a live note has that title.
     * Notes with at least one link are the nodes; duplicate and self links are dropped.
     * With more than [maxNodes] linked notes, the most-linked are kept. Up to [maxLonely]
     * unlinked notes (newest first, templates left out) go to [WebGraph.lonely].
     */
    suspend fun build(db: RhyloticDatabase, maxNodes: Int, maxLonely: Int = NotesRepository.WEB_MAX_LONELY): WebGraph {
        val titles = db.notes().allTitlesWithFolder() // newest first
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

        val folderRows = db.folders().allActive().associateBy { it.id }
        val tagsOf = HashMap<String, MutableList<String>>()
        for (t in db.notes().liveTags()) {
            val list = tagsOf.getOrPut(t.noteId) { ArrayList(2) }
            if (list.none { it.equals(t.tag, ignoreCase = true) }) list += t.tag
        }
        fun node(id: String, degree: Int): WebNode {
            val folder = folderOf[id]
            return WebNode(id, titleOf[id].orEmpty().ifBlank { "Untitled" }, degree, folder, tagsOf[id].orEmpty(), folder?.let { folderRows[it]?.name })
        }
        val nodes = kept.map { node(it, degree.getValue(it)) }
        val lonely = titles.asSequence()
            .filter { it.id !in degree && it.folderId != TemplatesRepository.FOLDER_ID }
            .take(maxLonely).map { node(it.id, 0) }.toList()

        // The folders the notes sit in, and the folders above those (a subfolder's parent may hold no note itself).
        val used = LinkedHashSet<String>()
        for (n in nodes.asSequence() + lonely.asSequence()) {
            var f = n.group
            while (f != null && f in folderRows && used.add(f)) f = folderRows.getValue(f).parentId
        }
        return WebGraph(
            nodes,
            pairs.mapNotNull { (a, b) -> val ia = index[a]; val ib = index[b]; if (ia != null && ib != null) ia to ib else null },
            lonely,
            used.map { val f = folderRows.getValue(it); WebFolder(f.id, f.name, f.parentId?.takeIf { p -> p in folderRows }) },
        )
    }
}
