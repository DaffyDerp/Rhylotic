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
        val ids = ranked ?: db.notes().searchMatches(match)
            .let { SearchRanking.rank(it, { m -> m.info }, { m -> m.updatedAt }, { m -> m.id }) }
            .also { ranked = it }
        val start = params.key ?: 0
        val pageIds = ids.drop(start).take(params.loadSize)
        val byId = db.notes().rowsByIds(pageIds).associateBy { it.id }
        val rows = pageIds.mapNotNull(byId::get)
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
