package com.daffyderp.rhylotic.feature.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.NoteVersion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Shown when leaving the editor after a rename that would break [count] notes' links. */
data class RenamePrompt(val oldTitle: String, val newTitle: String, val count: Int)

data class EditorState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val note: Note? = null,
    val title: String = "",
    val body: String = "",
    /** Tags added by hand; inline #tags come from [body]. */
    val tags: List<String> = emptyList(),
    val formatted: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val saved: Boolean = true,
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
/**
 * @param isNew true only when the note was created for this editing session
 * (the "New note" button). Such a note is discarded on exit if it never had
 * any content. Every other note is never deleted by the editor.
 */
class EditorViewModel(
    private val noteId: String,
    private val isNew: Boolean,
    private val notes: NotesRepository,
    /** App-wide scope (DataContainer.appScope) for saves that must outlive this ViewModel. */
    private val appScope: CoroutineScope,
) : ViewModel() {
    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    private val undo = ArrayDeque<Pair<String, String>>()
    private val redo = ArrayDeque<Pair<String, String>>()
    private var lastCheckpoint: Pair<String, String>? = null
    private var saveJob: Job? = null

    /** Serialises writes: the debounced save, the lifecycle save and the final save never interleave. */
    private val persistLock = Mutex()

    /** The title as saved when the editor opened; links in other notes point at this. */
    private var titleAtOpen = ""

    /** Whether this note has had a title or text at any point while open (or before it was opened). */
    private var hadContent = false

    val backlinks: Flow<List<Note>> = _state.map { it.note?.title.orEmpty() }.distinctUntilChanged()
        .flatMapLatest { t -> if (t.isBlank()) flowOf(emptyList()) else notes.backlinks(t).map { l -> l.filter { it.id != noteId } } }

    val versions: Flow<List<NoteVersion>> = notes.versions(noteId)

    init {
        viewModelScope.launch {
            val note = notes.getNote(noteId)
            lastCheckpoint = note?.let { it.title to it.body }
            titleAtOpen = note?.title.orEmpty()
            hadContent = note != null && (note.title.isNotBlank() || note.body.isNotBlank())
            _state.value = EditorState(
                loading = false,
                missing = note == null,
                note = note,
                title = note?.title.orEmpty(),
                body = note?.body.orEmpty(),
                tags = note?.tags.orEmpty(),
                // Existing notes with text open in reading view; new, empty notes open ready to type.
                formatted = note != null && note.body.isNotBlank(),
            )
        }
    }

    fun setTitle(value: String) = edit(value, _state.value.body)
    fun setBody(value: String) = edit(_state.value.title, value)
    /** Adds a hand-made tag (a leading # and surrounding spaces are dropped; spaces inside become dashes). */
    fun addTag(raw: String) {
        val tag = normalizeTag(raw) ?: return
        val s = _state.value
        if (s.tags.any { it.equals(tag, ignoreCase = true) }) return
        _state.value = s.copy(tags = s.tags + tag, saved = false)
        scheduleSave()
    }

    fun removeTag(tag: String) {
        val s = _state.value
        _state.value = s.copy(tags = s.tags.filterNot { it.equals(tag, ignoreCase = true) }, saved = false)
        scheduleSave()
    }

    fun setFormatted(value: Boolean) { _state.value = _state.value.copy(formatted = value) }

    private fun edit(title: String, body: String) {
        if (title.isNotBlank() || body.isNotBlank()) hadContent = true
        _state.value = _state.value.copy(title = title, body = body, saved = false)
        scheduleSave()
    }

    /** Saves 600 ms after typing stops; the same pause marks an undo checkpoint. */
    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            checkpoint()
            persist()
        }
    }

    private fun checkpoint() {
        val s = _state.value
        val prev = lastCheckpoint
        if (prev != null && prev != (s.title to s.body)) {
            undo.addLast(prev)
            if (undo.size > MAX_UNDO) undo.removeFirst()
            redo.clear()
        }
        lastCheckpoint = s.title to s.body
        _state.value = s.copy(canUndo = undo.isNotEmpty(), canRedo = redo.isNotEmpty())
    }

    fun undo() {
        saveJob?.cancel(); checkpoint()
        val target = undo.removeLastOrNull() ?: return
        redo.addLast(_state.value.title to _state.value.body)
        apply(target)
    }

    fun redo() {
        saveJob?.cancel(); checkpoint()
        val target = redo.removeLastOrNull() ?: return
        undo.addLast(_state.value.title to _state.value.body)
        apply(target)
    }

    private fun apply(target: Pair<String, String>) {
        lastCheckpoint = target
        _state.value = _state.value.copy(
            title = target.first, body = target.second,
            canUndo = undo.isNotEmpty(), canRedo = redo.isNotEmpty(), saved = false,
        )
        viewModelScope.launch { persist() }
    }

    fun restoreVersion(version: NoteVersion) {
        saveJob?.cancel(); checkpoint()
        undo.addLast(_state.value.title to _state.value.body)
        apply(version.title to version.body)
    }

    private suspend fun persist() = persistLock.withLock { persistLocked() }

    private suspend fun persistLocked() {
        val s = _state.value
        val base = s.note ?: return
        // Never write a fully blank note over saved content: if the user clears
        // everything, the last real text stays in the database and the note goes
        // to the trash on exit (see flush), where it can be restored.
        if (s.title.isBlank() && s.body.isBlank()) {
            _state.value = s.copy(saved = true); return
        }
        if (base.title == s.title && base.body == s.body && base.tags == s.tags) {
            _state.value = s.copy(saved = true); return
        }
        val updated = base.copy(title = s.title, body = s.body, tags = s.tags)
        notes.saveEdit(updated)
        // Note the rename right away, so it isn't lost if the app is stopped or killed before Back.
        if (base.title != s.title && titleAtOpen.isNotBlank()) notes.recordPendingRename(noteId, titleAtOpen, s.title)
        _state.value = _state.value.copy(note = updated.copy(updatedAt = System.currentTimeMillis()), saved = true)
    }

    /**
     * Called when leaving the editor. Saves now. A blank note is discarded only
     * if it was created in this session and never had content; any other note
     * the user emptied goes to the trash with its last saved text.
     */
    fun flush() {
        saveJob?.cancel()
        appScope.launch { finalSave() }
    }

    /** Saves right away (on Lifecycle ON_STOP), so switching apps or a process kill never loses text. */
    fun saveNow() {
        saveJob?.cancel()
        checkpoint()
        appScope.launch { persist() }
    }

    internal suspend fun finalSave() {
        val s = _state.value
        if (s.note == null) return
        when {
            s.title.isNotBlank() || s.body.isNotBlank() -> persist()
            isNew && !hadContent -> notes.deleteForever(noteId)
            else -> notes.trash(noteId)
        }
    }

    /**
     * Called when the user leaves. Returns a prompt if the title changed and
     * other notes link to the old title; null means it's fine to leave.
     * (A change of case only needs no prompt: links match case-insensitively.)
     */
    suspend fun renamePrompt(): RenamePrompt? {
        val s = _state.value
        if (s.note == null || titleAtOpen.isBlank() || s.title.isBlank()) return null
        if (s.title.trim().equals(titleAtOpen.trim(), ignoreCase = true)) return null
        val count = notes.notesLinkingTo(titleAtOpen, excludeId = noteId).size
        if (count == 0) notes.clearPendingRename(noteId)
        return if (count == 0) null else RenamePrompt(titleAtOpen, s.title.trim(), count)
    }

    /** Saves the new title and rewrites the links in one transaction. Returns how many notes changed. */
    suspend fun applyRename(prompt: RenamePrompt): Int {
        saveJob?.cancel()
        val s = _state.value
        val base = s.note ?: return 0
        return persistLock.withLock {
            val changed = notes.renameNote(base.copy(title = s.title, body = s.body), prompt.oldTitle)
            val saved = notes.getNote(noteId)
            titleAtOpen = s.title
            _state.value = _state.value.copy(note = saved, body = saved?.body ?: s.body, saved = true)
            changed
        }
    }

    /** "Keep old links": the user chose not to update them, so nothing is pending any more. */
    fun keepOldLinks() {
        titleAtOpen = _state.value.title
        appScope.launch { notes.clearPendingRename(noteId) }
    }

    /** Finds the note a `[[wiki link]]` points to, creating it if it doesn't exist yet. */
    suspend fun resolveLink(title: String): String =
        notes.idForTitle(title) ?: notes.createNote(folderId = _state.value.note?.folderId, title = title)

    suspend fun togglePin() {
        val n = _state.value.note ?: return
        notes.setPinned(n.id, !n.pinned)
        _state.value = _state.value.copy(note = n.copy(pinned = !n.pinned))
    }

    suspend fun trash() { notes.trash(noteId) }

    companion object {
        const val SAVE_DELAY_MS = 600L
        const val MAX_UNDO = 200
    }
}

/** Same rules as inline #tags: letters, digits, _ / -; not only digits. Null if nothing usable is left. */
internal fun normalizeTag(raw: String): String? {
    val t = raw.trim().trimStart('#').trim().replace(Regex("\\s+"), "-").replace(Regex("[^\\p{L}\\p{N}_/-]"), "").trimEnd('/', '-')
    return t.takeIf { it.isNotEmpty() && !it.all(Char::isDigit) && (it[0].isLetterOrDigit() || it[0] == '_') }
}
