package com.daffyderp.rhylotic.feature.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.data.SettingsRepository
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.NoteSort
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NotesListState(
    val loading: Boolean = true,
    val notes: List<Note> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val folderId: String? = null,
    val query: String = "",
    val sort: NoteSort = NoteSort.UPDATED,
    val totalNotes: Int = 0,
) {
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

    /**
     * 150 ms while typing: fast enough to feel live, slow enough not to run a
     * query on every keystroke. An empty query (the normal list, including at
     * launch) goes through at once so the list never waits on a timer.
     */
    private val results = query.debounce { if (it.isBlank()) 0L else 150L }.flatMapLatest { q ->
        if (q.isBlank()) flowOf(null) else notes.search(q) ?: flowOf(emptyList())
    }

    val state: StateFlow<NotesListState> = combine(
        notes.activeNotes, notes.folderList, results, settings.settings.map { it.sort },
        combine(query, folderId) { q, f -> q to f },
    ) { all, folders, found, sort, (q, f) ->
        val list = when {
            found != null -> found
            else -> sortNotes(all.filter { it.folderId == f }, sort)
        }
        NotesListState(false, list, folders, f, q, sort, all.size)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesListState())

    fun setQuery(value: String) { query.value = value }
    fun openFolder(id: String?) { folderId.value = id }
    fun setSort(sort: NoteSort) = viewModelScope.launch { settings.setSort(sort) }
    fun togglePin(note: Note) = viewModelScope.launch { notes.setPinned(note.id, !note.pinned) }
    fun duplicate(note: Note) = viewModelScope.launch { notes.duplicate(note.id) }
    fun trash(note: Note) = viewModelScope.launch { notes.trash(note.id) }
    fun restore(note: Note) = viewModelScope.launch { notes.restore(note.id) }
    fun move(note: Note, folder: String?) = viewModelScope.launch { notes.moveToFolder(note.id, folder) }
    fun createFolder(name: String) = viewModelScope.launch { notes.createFolder(name, folderId.value) }
    fun renameFolder(id: String, name: String) = viewModelScope.launch { notes.renameFolder(id, name) }
    fun deleteFolder(id: String) = viewModelScope.launch {
        val parent = state.value.folders.firstOrNull { it.id == id }?.parentId
        notes.deleteFolder(id)
        if (folderId.value == id) folderId.value = parent
    }

    suspend fun newNote(): String = notes.createNote(folderId = folderId.value)

    companion object {
        fun sortNotes(list: List<Note>, sort: NoteSort): List<Note> {
            val bySort = when (sort) {
                NoteSort.UPDATED -> list.sortedByDescending { it.updatedAt }
                NoteSort.CREATED -> list.sortedByDescending { it.createdAt }
                NoteSort.TITLE -> list.sortedBy { it.displayTitle.lowercase() }
            }
            return bySort.sortedByDescending { it.pinned }
        }
    }
}
