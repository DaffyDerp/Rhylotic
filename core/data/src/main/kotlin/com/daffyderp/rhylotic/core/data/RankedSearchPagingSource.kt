package com.daffyderp.rhylotic.core.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import androidx.room.InvalidationTracker
import com.daffyderp.rhylotic.core.database.NoteListRow
import com.daffyderp.rhylotic.core.database.RhyloticDatabase

/**
 * Pages through search results in relevance order. The full ranked id list is
 * computed once per source (ids + matchinfo only, never bodies); each page then
 * loads just its rows. Any change to notes invalidates the source, so results
 * stay current.
 */
internal class RankedSearchPagingSource(
    private val db: RhyloticDatabase,
    private val match: String,
    private val scope: SearchScope = SearchScope.Everywhere,
) : PagingSource<Int, NoteListRow>() {
    private var ranked: List<String>? = null

    private val observer = object : InvalidationTracker.Observer(arrayOf("notes", "note_tags")) {
        override fun onInvalidated(tables: Set<String>) = invalidate()
    }

    init {
        db.invalidationTracker.addObserver(observer)
        registerInvalidatedCallback { db.invalidationTracker.removeObserver(observer) }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, NoteListRow> = try {
        val ids = ranked ?: run {
            val all = db.notes().searchMatches(match)
            val inScope = when (scope) {
                SearchScope.Everywhere -> all
                is SearchScope.InFolder -> all.filter { it.folderId in scope.folderIds }
                is SearchScope.WithTag -> db.notes().idsWithTag(scope.tag).toHashSet().let { tagged -> all.filter { it.id in tagged } }
            }
            SearchRanking.rank(inScope, { m -> m.info }, { m -> m.updatedAt }, { m -> m.id })
        }.also { ranked = it }
        val start = params.key ?: 0
        val pageIds = ids.drop(start).take(params.loadSize)
        val byId = db.notes().rowsByIds(pageIds).associateBy { it.id }
        // Show where the words matched: a snippet with markers replaces the stored opening preview.
        val snippets = db.notes().snippets(match, pageIds).associate { it.id to Snippets.tidy(it.snippet) }
        val rows = pageIds.mapNotNull { id ->
            byId[id]?.let { row -> snippets[id]?.takeIf { s -> Snippets.START in s }?.let { row.copy(preview = it) } ?: row }
        }
        val next = start + pageIds.size
        LoadResult.Page(
            data = rows,
            prevKey = if (start == 0) null else maxOf(0, start - params.loadSize),
            nextKey = if (next >= ids.size) null else next,
        )
    } catch (e: Exception) {
        LoadResult.Error(e)
    }

    override fun getRefreshKey(state: PagingState<Int, NoteListRow>): Int? =
        state.anchorPosition?.let { anchor -> (anchor - state.config.pageSize / 2).coerceAtLeast(0) }
}
