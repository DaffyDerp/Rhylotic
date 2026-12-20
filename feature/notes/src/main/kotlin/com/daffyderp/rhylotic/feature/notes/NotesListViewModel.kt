package com.daffyderp.rhylotic.feature.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.data.SearchScope
import com.daffyderp.rhylotic.core.data.SettingsRepository
import com.daffyderp.rhylotic.core.database.TagCount
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.NoteSort
import com.daffyderp.rhylotic.core.model.NoteSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything about the list except the notes themselves, which are paged separately. */
data class NotesListState(
    val loading: Boolean = true,
    val folders: List<Folder> = emptyList(),
    val folderId: String? = null,
    val query: String = "",
    val sort: NoteSort = NoteSort.UPDATED,
    val totalNotes: Int = 0,
    val tags: List<TagCount> = emptyList(),
    /** When set, the list shows notes with this tag from every folder. */
    val tagFilter: String? = null,
    val recentSearches: List<String> = emptyList(),
    /** Searches kept on purpose, shown above the recent ones. */
    val savedSearches: List<String> = emptyList(),
    /** True when the search is narrowed to the current folder or tag. */
    val searchHere: Boolean = false,
) {
    /** What "here" means for search, or null at the top level. */
    val scopeLabel: String? get() = tagFilter?.let { "#$it" } ?: currentFolder?.name
    /** The search with its operators read (tag:, folder:, has:…). */
    val parsedSearch: com.daffyderp.rhylotic.core.data.ParsedSearch get() = com.daffyderp.rhylotic.core.data.SearchOperators.parse(query)
    /** The words to highlight: the free text and title words, not the operators. */
    val searchTerms: List<String> get() = parsedSearch.let { p -> com.daffyderp.rhylotic.core.data.SearchQuery.terms((listOf(p.text) + p.titleWords).joinToString(" ")) }
    /** True when this exact search (any case) is already saved. */
    val searchSaved: Boolean get() = savedSearches.any { it.equals(query.trim(), ignoreCase = true) }
    val currentFolder: Folder? get() = folders.firstOrNull { it.id == folderId }
    val childFolders: List<Folder> get() = folders.filter { it.parentId == folderId }
    val searching: Boolean get() = query.isNotBlank()
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class NotesListViewModel(
    private val notes: NotesRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val folderId = MutableStateFlow<String?>(null)
    private val tagFilter = MutableStateFlow<String?>(null)
    private val searchHere = MutableStateFlow(false)
    private val sort = settings.settings.map { it.sort }.distinctUntilChanged()

    /**
     * 150 ms while typing: fast enough to feel live, slow enough not to run a
     * query on every keystroke. An empty query (the normal list, including at
     * launch) goes through at once so the list never waits on a timer.
     */
    private val debouncedQuery = query.debounce { if (it.isBlank()) 0L else 150L }.distinctUntilChanged()

    /** The visible notes: the current folder in the chosen order, or ranked search results across all folders. */
    val pagedNotes: Flow<PagingData<NoteSummary>> =
        combine(combine(debouncedQuery, folderId, sort, tagFilter) { q, f, s, t -> ListQuery(q, f, s, t) }, searchHere, notes.folderList) { lq, here, folders -> Triple(lq, here, folders) }
            .flatMapLatest { (lq, here, folders) ->
                val (q, f, s, t) = lq
                when {
                    q.isNotBlank() -> notes.pagedSearch(q, scopeFor(here, f, t, folders)) ?: flowOf(PagingData.empty())
                    t != null -> notes.pagedNotesWithTag(t, s)
                    else -> notes.pagedNotes(f, s)
                }
            }
            .cachedIn(viewModelScope)

    val state: StateFlow<NotesListState> = combine(
        combine(notes.folderList, sort, notes.activeCount) { folders, s, count -> Triple(folders, s, count) },
        combine(query, folderId, tagFilter) { q, f, t -> Triple(q, f, t) },
        combine(notes.tagCounts, combine(settings.recentSearches, settings.savedSearches) { r, sv -> r to sv }, searchHere) { tags, recent, here -> Triple(tags, recent, here) },
    ) { (folders, s, count), (q, f, t), (tags, searches, here) ->
        val (recent, saved) = searches
        NotesListState(
            loading = false, folders = folders, folderId = f, query = q, sort = s, totalNotes = count,
            tags = tags, tagFilter = t, recentSearches = recent, savedSearches = saved, searchHere = here && (f != null || t != null),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesListState())

    fun setQuery(value: String) { query.value = value }
    fun openFolder(id: String?) { folderId.value = id; tagFilter.value = null }
    fun filterByTag(tag: String?) { tagFilter.value = tag }
    fun setSearchHere(here: Boolean) { searchHere.value = here }
    fun rememberSearch() = viewModelScope.launch { settings.addRecentSearch(query.value) }
    fun clearRecentSearches() = viewModelScope.launch { settings.clearRecentSearches() }
    fun saveSearch() = viewModelScope.launch { settings.addSavedSearch(query.value) }
    fun removeSavedSearch(q: String) = viewModelScope.launch { settings.removeSavedSearch(q) }
    /** Takes the operator at [index] out of the search, leaving the rest as typed. */
    fun removeOperator(index: Int) { query.value = com.daffyderp.rhylotic.core.data.SearchOperators.parse(query.value).without(query.value, index) }

    private fun scopeFor(here: Boolean, folder: String?, tag: String?, folders: List<Folder>): SearchScope = when {
        !here -> SearchScope.Everywhere
        tag != null -> SearchScope.WithTag(tag)
        folder != null -> SearchScope.InFolder(descendants(folder, folders), folders.firstOrNull { it.id == folder }?.name.orEmpty())
        else -> SearchScope.Everywhere
    }
    fun setSort(sort: NoteSort) = viewModelScope.launch { settings.setSort(sort) }
    fun togglePin(note: NoteSummary) = viewModelScope.launch { notes.setPinned(note.id, !note.pinned) }
    fun duplicate(note: NoteSummary) = viewModelScope.launch { notes.duplicate(note.id) }
    fun trash(note: NoteSummary) = viewModelScope.launch { notes.trash(note.id) }
    fun restore(note: NoteSummary) = viewModelScope.launch { notes.restore(note.id) }
    fun move(note: NoteSummary, folder: String?) = viewModelScope.launch { notes.moveToFolder(note.id, folder) }

    // Several at once (selection mode).
    fun pinMany(ids: List<String>, pin: Boolean) = viewModelScope.launch { ids.forEach { notes.setPinned(it, pin) } }
    fun moveMany(ids: List<String>, folder: String?) = viewModelScope.launch { ids.forEach { notes.moveToFolder(it, folder) } }
    fun trashMany(ids: List<String>) = viewModelScope.launch { ids.forEach { notes.trash(it) } }
    fun restoreMany(ids: List<String>) = viewModelScope.launch { ids.forEach { notes.restore(it) } }
    /** Adds an explicit tag to each note that doesn't have it yet (through the normal save, so search and tag counts follow). */
    fun tagMany(ids: List<String>, tag: String) = viewModelScope.launch { notes.addTag(ids, tag) }
    suspend fun renameTag(old: String, new: String) = notes.renameTag(old, new).also { if (state.value.tagFilter.equals(old, true)) filterByTag(new.trim().removePrefix("#")) }
    fun createFolder(name: String) = viewModelScope.launch { notes.createFolder(name, folderId.value) }
    fun renameFolder(id: String, name: String) = viewModelScope.launch { notes.renameFolder(id, name) }
    fun deleteFolder(id: String) = viewModelScope.launch {
        val parent = state.value.folders.firstOrNull { it.id == id }?.parentId
        notes.deleteFolder(id)
        if (folderId.value == id) folderId.value = parent
    }

    suspend fun newNote(): String = notes.createNote(folderId = folderId.value)
}

private data class ListQuery(val query: String, val folderId: String?, val sort: NoteSort, val tag: String?)

/** A folder and all folders inside it, however deep. */
internal fun descendants(root: String, folders: List<Folder>): Set<String> {
    val children = folders.groupBy { it.parentId }
    val out = linkedSetOf(root)
    val queue = ArrayDeque(listOf(root))
    while (queue.isNotEmpty()) children[queue.removeFirst()]?.forEach { if (out.add(it.id)) queue.addLast(it.id) }
    return out
}
