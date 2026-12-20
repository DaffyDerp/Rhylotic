package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import java.io.File
import javax.crypto.SecretKey

/** The vault file (wrapped key and salt only). */
class VaultStore(private val file: File) {
    fun read(): NoteVault.Vault? = if (file.isFile) NoteVault.Vault.fromJson(file.readText()) else null
    fun write(v: NoteVault.Vault?) {
        if (v == null) { file.delete(); return }
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(v.toJson())
        if (!tmp.renameTo(file)) { file.writeText(v.toJson()); tmp.delete() }
    }
}

/**
 * Locking and unlocking notes. The vault key stays in memory only while the vault is open
 * (until [close], which the app calls when it goes to the background).
 */
class LockRepository(private val db: RhyloticDatabase, private val notes: NotesRepository, private val store: VaultStore, private val iterations: Int = NoteVault.ITERATIONS,
    /** Where the on-disk scrub after locking runs; tests pass their own dispatcher so it finishes inside advanceUntilIdle. */
    private val io: kotlinx.coroutines.CoroutineDispatcher = kotlinx.coroutines.Dispatchers.IO) {
    companion object { const val HIDDEN_TITLE = "Locked note" }

    @Volatile private var key: SecretKey? = null

    /**
     * A recovery key made just now and not yet shown. The app shows it once, wherever the lock
     * password was chosen, then clears it; it is never stored anywhere else.
     */
    val freshRecoveryKey = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** True while "Lock Rhylotic" is on and the app hasn't been opened since it last locked. */
    val appLocked = kotlinx.coroutines.flow.MutableStateFlow(true)
    val hasRecoveryKey: Boolean get() = store.read()?.byRecovery != null
    val isSetUp: Boolean get() = store.read() != null
    val isOpen: Boolean get() = key != null
    val vault: NoteVault.Vault? get() = store.read()

    /** First time: choose the lock password. Also makes the recovery key, returned and offered in [freshRecoveryKey]. */
    fun setUp(password: CharArray): String {
        check(!isSetUp) { "The vault already exists" }
        val (v, k) = NoteVault.create(password, iterations)
        val (withRecovery, text) = NoteVault.withRecoveryKey(v, k)
        store.write(withRecovery); key = k
        freshRecoveryKey.value = text
        return text
    }

    /** A new recovery key (the old one stops working). Needs the vault open. */
    fun newRecoveryKey(): String? {
        val k = key ?: return null
        val (v, text) = NoteVault.withRecoveryKey(store.read() ?: return null, k)
        store.write(v); freshRecoveryKey.value = text
        return text
    }

    /** Forgotten password: the recovery key sets a new one. Locked notes and fingerprint unlock keep working. */
    fun resetWithRecoveryKey(text: String, newPassword: CharArray): Boolean {
        val v = store.read() ?: return false
        val k = NoteVault.unlockWithRecovery(v, text) ?: return false
        store.write(NoteVault.changePassword(v, k, newPassword)); key = k
        return true
    }

    /** Checks the password without opening locked notes (for "Lock Rhylotic"). */
    fun checkPassword(password: CharArray): Boolean = store.read()?.let { NoteVault.unlock(it, password) } != null

    /** Opens with the password; false when it's wrong. */
    fun open(password: CharArray): Boolean = store.read()?.let { NoteVault.unlock(it, password) }?.also { key = it } != null

    /** Opens with a key the biometric prompt released. */
    fun openWith(k: SecretKey) { key = k }

    fun close() { key = null }

    fun changePassword(newPassword: CharArray): Boolean {
        val k = key ?: return false
        store.write(NoteVault.changePassword(store.read() ?: return false, k, newPassword))
        return true
    }

    /** Stores the biometric-wrapped key (or clears it with null). */
    fun saveVault(v: NoteVault.Vault) = store.write(v)
    fun openKey(): SecretKey? = key

    /**
     * Locks a note: its text is sealed, the stored body emptied, and its version history
     * deleted (old versions would otherwise keep the plain text).
     */
    suspend fun lock(noteId: String, hideTitle: Boolean): Boolean {
        val k = key ?: return false
        val n = notes.getNote(noteId)?.takeIf { !it.locked } ?: return false
        val payload = NoteVault.seal(k, NoteVault.Locked(n.title, n.body, hideTitle))
        notes.save(n.copy(title = if (hideTitle) HIDDEN_TITLE else n.title, body = "", lockPayload = payload))
        db.notes().deleteVersions(noteId)
        db.pendingRenames().clear(noteId)
        // Comments quote the note's words, so they would leak what the lock hides.
        db.comments().deleteFor(noteId)
        scrubDisk()
        return true
    }

    /**
     * The words a lock just hid must not stay readable in the file: the full-text index keeps old
     * entries in segments until they are merged, and the write-ahead log keeps old pages until a
     * checkpoint. Merge the index, then copy the log in and empty it (freed pages are zeroed:
     * secure_delete is on, see RhyloticDatabase.Scrub).
     */
    private suspend fun scrubDisk() = kotlinx.coroutines.withContext(io) {
        val w = db.openHelper.writableDatabase
        runCatching { w.execSQL("INSERT INTO notes_fts(notes_fts) VALUES('optimize')") }
        runCatching { w.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() } }
    }

    suspend fun read(noteId: String): NoteVault.Locked? {
        val k = key ?: return null
        return notes.getNote(noteId)?.lockPayload?.let { NoteVault.open(k, it) }
    }

    /** Saves new text into a locked note, sealed again. */
    suspend fun save(noteId: String, title: String, body: String, now: Long = System.currentTimeMillis()): Boolean {
        val k = key ?: return false
        val n = notes.getNote(noteId)?.takeIf { it.locked } ?: return false
        val hide = NoteVault.open(k, n.lockPayload!!)?.hideTitle ?: return false
        notes.save(n.copy(title = if (hide) HIDDEN_TITLE else title, body = "", lockPayload = NoteVault.seal(k, NoteVault.Locked(title, body, hide)), updatedAt = now))
        return true
    }

    /** Takes the lock off: the text becomes an ordinary note again. */
    suspend fun unlock(noteId: String): Boolean {
        val n = notes.getNote(noteId)?.takeIf { it.locked } ?: return false
        val c = read(noteId) ?: return false
        notes.save(n.copy(title = c.title, body = c.body, lockPayload = null))
        return true
    }
}
