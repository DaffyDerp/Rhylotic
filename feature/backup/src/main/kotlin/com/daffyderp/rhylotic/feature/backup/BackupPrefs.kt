package com.daffyderp.rhylotic.feature.backup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.backupStore: DataStore<Preferences> by preferencesDataStore(name = "backup")

data class BackupSettings(
    /** Persisted Storage Access Framework tree the user chose, or null. */
    val folderUri: String? = null,
    val folderName: String? = null,
    val autoDaily: Boolean = false,
    /** True when a password is set; the password itself is only ever stored Keystore-encrypted. */
    val hasPassword: Boolean = false,
    val lastBackupAt: Long? = null,
    /** User-facing message from the last automatic backup that failed, cleared on success. */
    val lastError: String? = null,
)

class BackupPrefs(private val context: Context) {
    private object K {
        val folder = stringPreferencesKey("folderUri")
        val folderName = stringPreferencesKey("folderName")
        val auto = booleanPreferencesKey("autoDaily")
        val sealedPassword = stringPreferencesKey("sealedPassword")
        val last = longPreferencesKey("lastBackupAt")
        val error = stringPreferencesKey("lastError")
        val nudgeQuietUntil = longPreferencesKey("nudgeQuietUntil")
    }

    /** Until when the notes list's backup reminder stays quiet after being dismissed. */
    val nudgeQuietUntil: Flow<Long> = context.backupStore.data.map { it[K.nudgeQuietUntil] ?: 0L }
    suspend fun quietNudge(until: Long) { context.backupStore.edit { it[K.nudgeQuietUntil] = until } }

    val settings: Flow<BackupSettings> = context.backupStore.data.map { p ->
        BackupSettings(p[K.folder], p[K.folderName], p[K.auto] ?: false, p[K.sealedPassword] != null, p[K.last], p[K.error])
    }

    suspend fun current(): BackupSettings = settings.first()
    suspend fun sealedPassword(): String? = context.backupStore.data.first()[K.sealedPassword]

    suspend fun setFolder(uri: String?, name: String?) {
        context.backupStore.edit { if (uri == null) { it.remove(K.folder); it.remove(K.folderName) } else { it[K.folder] = uri; it[K.folderName] = name ?: "" } }
    }
    suspend fun setAutoDaily(on: Boolean) { context.backupStore.edit { it[K.auto] = on } }
    suspend fun setSealedPassword(sealed: String?) {
        context.backupStore.edit { if (sealed == null) it.remove(K.sealedPassword) else it[K.sealedPassword] = sealed }
    }
    suspend fun recordSuccess(at: Long) { context.backupStore.edit { it[K.last] = at; it.remove(K.error) } }
    suspend fun recordError(message: String) { context.backupStore.edit { it[K.error] = message } }
}
