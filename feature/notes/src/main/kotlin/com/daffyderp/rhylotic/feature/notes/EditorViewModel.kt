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
    val saved: Boolean = true,
    /** The note is locked and its text is open in memory: saves go through the vault. */
    val isLocked: Boolean = false,
    /** The note is locked and still closed: show the unlock screen, never the text. */
    val lockedClosed: Boolean = false,
    val lockError: String? = null,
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
    /** Locked notes; null in tests that don't use them. */
    private val locks: com.daffyderp.rhylotic.core.data.LockRepository? = null,
    /** The note was left while writing: open it for writing again rather than reading. */
    private val openWriting: Boolean = false,
) : ViewModel() {
    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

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
            if (note != null && note.locked) { openLocked(note); return@launch }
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
                // (unless it was left while writing: then it opens for writing again, where it was left).
                formatted = note != null && note.body.isNotBlank() && !openWriting,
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

    /**
     * A change made all at once (Replace all, a section moved): saved straight away, and the text
     * as it was just before kept as a version, so it can be put back from the history whenever the
     * last version was taken (they are otherwise kept at most every ten minutes).
     */
    fun setBodyKeepingVersion(value: String) {
        val before = _state.value
        if (value == before.body) return
        saveJob?.cancel()
        if (before.title.isNotBlank() || value.isNotBlank()) hadContent = true
        _state.value = before.copy(body = value, saved = false)
        viewModelScope.launch { persist(keepVersion = before.title to before.body) }
    }

    fun setFormatted(value: Boolean) { _state.value = _state.value.copy(formatted = value) }

    private fun edit(title: String, body: String) {
        if (title.isNotBlank() || body.isNotBlank()) hadContent = true
        _state.value = _state.value.copy(title = title, body = body, saved = false)
        scheduleSave()
    }

    /**
     * Saves 600 ms after typing stops. (Undo is the writing view's own: the live editor keeps a
     * word-by-word history of the text, saved across sessions; Read has no Undo.)
     */
    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            persist()
        }
    }

    /**
     * Puts back [version]'s text. The title stays as it is now: the compare view shows only the
     * text's differences. While writing, the live editor takes the new text as one replacement, so
     * one Undo takes it out again.
     */
    fun restoreVersion(version: NoteVersion) {
        saveJob?.cancel()
        val before = _state.value
        if (version.body == before.body) return
        _state.value = before.copy(body = version.body, saved = false)
        // The text being replaced becomes a version itself, so putting a version back never loses words.
        viewModelScope.launch { persist(keepVersion = before.title to before.body) }
    }

    /** Shows a locked note: its text if the vault is open, otherwise the unlock screen. */
    private suspend fun openLocked(note: com.daffyderp.rhylotic.core.model.Note) {
        val content = locks?.read(note.id)
        _state.value = if (content == null) EditorState(loading = false, note = note, title = note.title, lockedClosed = true, formatted = true)
        else {
            titleAtOpen = content.title
            hadContent = true
            EditorState(loading = false, note = note, title = content.title, body = content.body, tags = note.tags, formatted = true, isLocked = true)
        }
    }

    /** Opens the vault with the lock password and shows the note. */
    fun unlockWith(password: CharArray) {
        viewModelScope.launch {
            val ok = locks?.open(password) == true
            password.fill(' ')
            if (!ok) { _state.value = _state.value.copy(lockError = "That isn't the lock password."); return@launch }
            notes.getNote(noteId)?.let { openLocked(it) }
        }
    }

    fun showLockError(message: String) { _state.value = _state.value.copy(lockError = message) }

    /** After a fingerprint opened the vault. */
    fun reloadLocked() { viewModelScope.launch { notes.getNote(noteId)?.let { openLocked(it) } } }

    /** Locks this note (saving first). [password] sets up the vault the first time or opens it. */
    fun lock(hideTitle: Boolean, password: CharArray?, onResult: (String?) -> Unit) {
        val l = locks ?: return onResult("Locking isn't available.")
        viewModelScope.launch {
            persist()
            when {
                !l.isSetUp -> { if (password == null || password.size < 4) return@launch onResult("Choose a password of at least 4 characters."); l.setUp(password) }
                !l.isOpen -> if (password == null || !l.open(password)) return@launch onResult("That isn't the lock password.")
            }
            password?.fill(' ')
            if (!l.lock(noteId, hideTitle)) return@launch onResult("Couldn't lock this note.")
            notes.getNote(noteId)?.let { openLocked(it) }
            onResult(null)
        }
    }

    /** Takes the lock off this note; its text becomes searchable again. */
    fun removeLock() {
        val l = locks ?: return
        viewModelScope.launch {
            persist()
            if (l.unlock(noteId)) {
                val n = notes.getNote(noteId) ?: return@launch
                _state.value = _state.value.copy(note = n, isLocked = false, title = n.title, body = n.body)
            }
        }
    }

    private suspend fun persist(keepVersion: Pair<String, String>? = null) = persistLock.withLock { persistLocked(keepVersion) }

    private suspend fun persistLocked(keepVersion: Pair<String, String>? = null) {
        val s = _state.value
        val base = s.note ?: return
        if (s.lockedClosed) return
        if (s.isLocked) {
            // Locked: re-seal through the vault; no plain versions, no rename bookkeeping.
            if (s.title.isBlank() && s.body.isBlank()) { _state.value = s.copy(saved = true); return }
            locks?.save(noteId, s.title, s.body)
            _state.value = _state.value.copy(saved = true)
            return
        }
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
        notes.saveEdit(updated, keepVersion = keepVersion)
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
        appScope.launch { finalSave(); linksFollowTitle() }
    }

    /** Saves right away (on Lifecycle ON_STOP), so switching apps or a process kill never loses text. */
    fun saveNow() {
        saveJob?.cancel()
        appScope.launch { persist() }
    }

    internal suspend fun finalSave() {
        val s = _state.value
        if (s.note == null || s.lockedClosed) return
        if (s.isLocked) { persist(); return }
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
        if (_state.value.isLocked || _state.value.lockedClosed) return null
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

    /**
     * Links follow a rename: when the title has changed since the note opened and other notes link
     * to the old one, their links are pointed at the new title (with this note's own, in one
     * transaction). Called whenever the note is left, by Back or any other way (a link, the dock,
     * the switcher). Returns how many other notes changed.
     */
    suspend fun linksFollowTitle(): Int {
        val prompt = renamePrompt() ?: return 0
        return applyRename(prompt)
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

    /** Stars or un-stars the note (Favourites). */
    suspend fun setFavorite(on: Boolean) {
        val n = _state.value.note ?: return
        notes.setFavorite(n.id, on)
        _state.value = _state.value.copy(note = (_state.value.note ?: n).copy(favorite = on))
    }

    /** Archives (out of lists and search) or brings back the note; its text is saved first. */
    suspend fun setArchived(on: Boolean) {
        val n = _state.value.note ?: return
        saveNow()
        val at = if (on) System.currentTimeMillis() else null
        if (on) notes.archive(listOf(n.id), at!!) else notes.unarchive(listOf(n.id))
        _state.value = _state.value.copy(note = (_state.value.note ?: n).copy(archivedAt = at))
    }

    companion object {
        const val SAVE_DELAY_MS = 600L
    }
}

/** Same rules as inline #tags: letters, digits, _ / -; not only digits. Null if nothing usable is left. */
internal fun normalizeTag(raw: String): String? {
    val t = raw.trim().trimStart('#').trim().replace(Regex("\\s+"), "-").replace(Regex("[^\\p{L}\\p{N}_/-]"), "").trimEnd('/', '-')
    return t.takeIf { it.isNotEmpty() && !it.all(Char::isDigit) && (it[0].isLetterOrDigit() || it[0] == '_') }
}
