package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import java.time.ZoneId

/** Runs a [ParsedSearch]: the full-text match first (when there is text), then every operator. */
internal object SearchFilter {
    suspend fun rankedIds(db: RhyloticDatabase, q: ParsedSearch, scope: SearchScope, zone: ZoneId = ZoneId.systemDefault()): List<String> {
        if (q.isEmpty) return emptyList()
        val notes = db.notes()
        val match = q.match()
        val matches = match?.let { notes.searchMatches(it) }
        // Facets are needed for most operators and for the no-text case (newest first).
        val needFacets = matches == null || q.pinned || q.locked || q.favorite || q.archived || q.statuses.isNotEmpty() || q.after != null || q.before != null
        val facets = if (needFacets) notes.liveFacets().associateBy { it.id } else emptyMap()

        var ids: List<String> = matches?.map { it.id } ?: facets.values.sortedByDescending { it.updatedAt }.map { it.id }
        val folderOf: (String) -> String? = if (matches != null) matches.associate { it.id to it.folderId }::get else { id -> facets[id]?.folderId }

        when (scope) {
            SearchScope.Everywhere -> Unit
            is SearchScope.InFolder -> ids = ids.filter { folderOf(it) in scope.folderIds }
            is SearchScope.WithTag -> notes.idsWithTag(scope.tag).toHashSet().let { t -> ids = ids.filter { it in t } }
        }
        for (tag in q.tags) { val t = notes.idsWithTagOrNested(tag).toHashSet(); ids = ids.filter { it in t } }
        for (tag in q.notTags) { val t = notes.idsWithTagOrNested(tag).toHashSet(); ids = ids.filterNot { it in t } }
        if (q.folders.isNotEmpty()) {
            val all = db.folders().allActive()
            for (name in q.folders) {
                val roots = all.filter { it.name.equals(name, ignoreCase = true) }.map { it.id }
                val inside = descendants(roots, all.map { it.id to it.parentId })
                ids = ids.filter { folderOf(it) in inside }
            }
        }
        for (word in q.exclude) {
            val m = SearchQuery.toMatch(if (' ' in word) "\"$word\"" else word) ?: continue
            val out = notes.searchMatches(m).mapTo(HashSet()) { it.id }
            ids = ids.filterNot { it in out }
        }
        for (h in q.has) {
            val with: Set<String> = when (h) {
                ParsedSearch.Has.TASK -> notes.idsWithBodyText("[ ]").toHashSet()
                ParsedSearch.Has.DONE -> (notes.idsWithBodyText("[x]") + notes.idsWithBodyText("[X]")).toHashSet()
                ParsedSearch.Has.IMAGE -> notes.idsWithBodyText("![").toHashSet()
                ParsedSearch.Has.LINK -> notes.idsWithBodyText("[[").toHashSet()
                ParsedSearch.Has.COMMENT -> notes.idsWithOpenComments().toHashSet()
            }
            ids = ids.filter { it in with }
        }
        for (l in q.lacks) {
            val with = (when (l) { ParsedSearch.Lacks.TAGS -> notes.idsWithAnyTag(); ParsedSearch.Lacks.LINKS -> linked(db) }).toHashSet()
            ids = ids.filterNot { it in with }
        }
        // Archived notes wait in Archive: only `is:archived` finds them.
        if (q.archived) ids = ids.filter { facets[it]?.archived == true }
        else notes.archivedIds().takeIf { it.isNotEmpty() }?.toHashSet()?.let { out -> ids = ids.filterNot { it in out } }
        if (q.favorite) ids = ids.filter { facets[it]?.favorite == true }
        if (q.statuses.isNotEmpty()) {
            val want = q.statuses.map { it.lowercase() }.toSet()
            ids = ids.filter { facets[it]?.status?.lowercase() in want }
        }
        if (q.pinned) ids = ids.filter { facets[it]?.pinned == true }
        if (q.locked) ids = ids.filter { facets[it]?.locked == true }
        if (q.after != null || q.before != null) {
            val range = q.editedRange(zone)
            ids = ids.filter { id -> facets[id]?.updatedAt?.let { it in range } == true }
        }

        if (matches == null) return ids
        val keep = ids.toHashSet()
        return SearchRanking.rank(matches.filter { it.id in keep }, { it.info }, { it.updatedAt }, { it.id })
    }

    /** Notes with a link in them, and notes that a live note (not themselves) links to. */
    private suspend fun linked(db: RhyloticDatabase): List<String> {
        val links = db.notes().allLinks()
        val from = links.groupBy({ it.toTitleKey }, { it.fromId })
        return links.map { it.fromId } + db.notes().allTitles().filter { n -> from[n.title.trim().lowercase()]?.any { it != n.id } == true }.map { it.id }
    }

    /** [roots] and every folder inside them. */
    private fun descendants(roots: List<String>, parentOf: List<Pair<String, String?>>): Set<String> {
        val out = roots.toHashSet()
        var grew = true
        while (grew) { grew = false; for ((id, parent) in parentOf) if (parent in out && out.add(id)) grew = true }
        return out
    }
}
