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
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import com.daffyderp.rhylotic.core.datastore.FolderViewStore
import com.daffyderp.rhylotic.core.model.NoteView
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
    /** How this place lays out its notes (remembered per folder). */
    val view: com.daffyderp.rhylotic.core.model.NoteView = com.daffyderp.rhylotic.core.model.NoteView.LIST,
    /** This folder has a manuscript order (a manuscript, or one of its chapters), so it can be sorted by it. */
    val manualAvailable: Boolean = false,
) {
    /** The orders this place offers: the manuscript's own only where there is one. */
    val sorts: List<NoteSort> get() = NoteSort.entries.filter { it != NoteSort.MANUAL || manualAvailable }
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
    private val folderViews: FolderViewStore? = null,
    private val manuscripts: com.daffyderp.rhylotic.core.data.ManuscriptsRepository? = null,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val folderId = MutableStateFlow<String?>(null)
    private val tagFilter = MutableStateFlow<String?>(null)
    private val searchHere = MutableStateFlow(false)
    private val placeKey = combine(folderId, tagFilter) { f, t -> FolderViewStore.keyFor(f, t) }.distinctUntilChanged()

    /** The open folder's manuscript order, when it has one (looked at again as folders or plans change). */
    private val manualOrder: Flow<List<String>?> = combine(folderId, tagFilter, notes.folderList) { f, t, _ -> f.takeIf { t == null } }
        .mapLatest { f -> f?.let { manuscripts?.noteOrder(it) } }
        .distinctUntilChanged()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)

    /** This place's own sort and view, else All notes' sort (the app's setting) and the list. */
    private val arrangement: Flow<Pair<NoteSort, NoteView>> = combine(
        placeKey, folderViews?.all ?: flowOf(emptyMap()), settings.settings.map { it.sort }.distinctUntilChanged(), manualOrder,
    ) { key, views, global, order ->
        val own = views[key]
        val fallback = global.takeIf { it != NoteSort.MANUAL } ?: NoteSort.UPDATED
        val sort = (if (key == FolderViewStore.ALL) global else own?.sort ?: global).let { if (it == NoteSort.MANUAL && order == null) fallback else it }
        sort to (own?.view ?: NoteView.LIST)
    }.distinctUntilChanged().shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
    private val sort = arrangement.map { it.first }.distinctUntilChanged()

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
                    s == NoteSort.MANUAL -> manualOrder.flatMapLatest { order -> notes.pagedNotes(f, s, order.orEmpty()) }
                    else -> notes.pagedNotes(f, s)
                }
            }
            .cachedIn(viewModelScope)

    val state: StateFlow<NotesListState> = combine(
        combine(notes.folderList, sort, notes.activeCount) { folders, s, count -> Triple(folders, s, count) },
        combine(query, folderId, tagFilter) { q, f, t -> Triple(q, f, t) },
        combine(notes.tagCounts, combine(settings.recentSearches, settings.savedSearches) { r, sv -> r to sv }, searchHere) { tags, recent, here -> Triple(tags, recent, here) },
        combine(arrangement, manualOrder) { a, o -> a.second to (o != null) },
    ) { (folders, s, count), (q, f, t), (tags, searches, here), (view, manual) ->
        val (recent, saved) = searches
        NotesListState(
            loading = false, folders = folders, folderId = f, query = q, sort = s, totalNotes = count,
            tags = tags, tagFilter = t, recentSearches = recent, savedSearches = saved, searchHere = here && (f != null || t != null),
            view = view, manualAvailable = manual,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesListState())

    fun setQuery(value: String) { query.value = value }
    fun openFolder(id: String?) { folderId.value = id; tagFilter.value = null }
    fun filterByTag(tag: String?) { tagFilter.value = tag }
    fun setSearchHere(here: Boolean) { searchHere.value = here }
    fun rememberSearch() = viewModelScope.launch { settings.addRecentSearch(query.value) }
    fun clearRecentSearches() = viewModelScope.launch { settings.clearRecentSearches() }
    fun saveSearch(q: String = query.value) = viewModelScope.launch { settings.addSavedSearch(q) }
    fun removeSavedSearch(q: String) = viewModelScope.launch { settings.removeSavedSearch(q) }
    /** Takes the operator at [index] out of the search, leaving the rest as typed. */
    fun removeOperator(index: Int) { query.value = com.daffyderp.rhylotic.core.data.SearchOperators.parse(query.value).without(query.value, index) }

    private fun scopeFor(here: Boolean, folder: String?, tag: String?, folders: List<Folder>): SearchScope = when {
        !here -> SearchScope.Everywhere
        tag != null -> SearchScope.WithTag(tag)
        folder != null -> SearchScope.InFolder(descendants(folder, folders), folders.firstOrNull { it.id == folder }?.name.orEmpty())
        else -> SearchScope.Everywhere
    }
    /** All notes' order is the app's setting (and what unarranged folders follow); a folder or tag keeps its own. */
    fun setSort(sort: NoteSort) = viewModelScope.launch {
        val key = FolderViewStore.keyFor(folderId.value, tagFilter.value)
        if (key == FolderViewStore.ALL || folderViews == null) settings.setSort(sort) else folderViews.setSort(key, sort)
    }
    fun setView(view: NoteView) = viewModelScope.launch { folderViews?.setView(FolderViewStore.keyFor(folderId.value, tagFilter.value), view) }
    fun togglePin(note: NoteSummary) = viewModelScope.launch { notes.setPinned(note.id, !note.pinned) }
    fun duplicate(note: NoteSummary) = viewModelScope.launch { notes.duplicate(note.id) }
    fun trash(note: NoteSummary) = viewModelScope.launch { notes.trash(note.id) }
    fun restore(note: NoteSummary) = viewModelScope.launch { notes.restore(note.id) }
    fun move(note: NoteSummary, folder: String?) = viewModelScope.launch { notes.moveToFolder(note.id, folder) }

    // With Undo: each returns what putting it back needs.
    /** Moves [ids] into [folder]; returns where each was. */
    suspend fun moveUndoable(ids: List<String>, folder: String?): Map<String, String?> = notes.foldersOf(ids).also { prev -> prev.keys.forEach { notes.moveToFolder(it, folder) } }
    fun moveBack(previous: Map<String, String?>) = viewModelScope.launch { notes.moveBack(previous) }
    /** Pins or unpins [ids]; returns how each was. */
    suspend fun pinUndoable(ids: List<String>, pin: Boolean): Map<String, Boolean> = notes.pinnedStates(ids).also { prev -> prev.keys.forEach { notes.setPinned(it, pin) } }
    fun pinBack(previous: Map<String, Boolean>) = viewModelScope.launch { previous.forEach { (id, p) -> notes.setPinned(id, p) } }
    /** Tags [ids]; returns the notes that got it. */
    suspend fun tagUndoable(ids: List<String>, tag: String): List<String> = notes.addTagTo(ids, tag)
    fun untag(ids: List<String>, tag: String) = viewModelScope.launch { notes.removeTag(ids, tag) }
    suspend fun deleteFolderUndoable(id: String): NotesRepository.FolderDeletion? {
        val parent = state.value.folders.firstOrNull { it.id == id }?.parentId
        return notes.deleteFolderUndoable(id).also { if (folderId.value == id) folderId.value = parent }
    }
    fun undoFolderDeletion(d: NotesRepository.FolderDeletion) = viewModelScope.launch { notes.undoFolderDeletion(d) }
    /** Moves folder [id] into [parent]; returns its old parent (Undo), or null in a pair when the move was refused. */
    suspend fun moveFolder(id: String, parent: String?): Pair<Boolean, String?> {
        val old = state.value.folders.firstOrNull { it.id == id }?.parentId
        return notes.moveFolder(id, parent) to old
    }
    fun moveFolderBack(id: String, parent: String?) = viewModelScope.launch { notes.moveFolder(id, parent) }
    suspend fun duplicateMany(ids: List<String>): Int = ids.count { notes.duplicate(it) != null }
    /** Every note at this place of the list (Select all): the search's results while searching. */
    suspend fun allIds(): List<String> {
        val q = query.value
        return if (q.isNotBlank()) notes.rankedSearchIds(q, scopeFor(searchHere.value, folderId.value, tagFilter.value, state.value.folders))
        else notes.liveIds(folderId.value, tagFilter.value)
    }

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
