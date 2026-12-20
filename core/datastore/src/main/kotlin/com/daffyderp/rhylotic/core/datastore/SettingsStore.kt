package com.daffyderp.rhylotic.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.NoteSort
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val font = stringPreferencesKey("font")
        val sort = stringPreferencesKey("sort")
        val onboarded = booleanPreferencesKey("onboarded")
        val appLock = booleanPreferencesKey("appLock")
        val recentSearches = stringPreferencesKey("recentSearches")
        val savedSearches = stringPreferencesKey("savedSearches")
    }

    /** Newest first, at most [RECENT_MAX]. Stored as one newline-separated string to keep the order. */
    val recentSearches: Flow<List<String>> = context.dataStore.data.map { p ->
        p[Keys.recentSearches]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
    }

    suspend fun addRecentSearch(query: String) {
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return
        context.dataStore.edit { p ->
            val old = p[Keys.recentSearches]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
            p[Keys.recentSearches] = (listOf(q) + old.filterNot { it.equals(q, ignoreCase = true) }).take(RECENT_MAX).joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() { context.dataStore.edit { it.remove(Keys.recentSearches) } }

    /** Searches kept on purpose, in the order they were saved (oldest first), at most [SAVED_MAX]. */
    val savedSearches: Flow<List<String>> = context.dataStore.data.map { p ->
        p[Keys.savedSearches]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
    }

    /** Keeps [query]; saving one already kept (any case) changes nothing. False when the list is full. */
    suspend fun addSavedSearch(query: String): Boolean {
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return false
        var added = false
        context.dataStore.edit { p ->
            val old = p[Keys.savedSearches]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
            if (old.any { it.equals(q, ignoreCase = true) }) { added = true; return@edit }
            if (old.size >= SAVED_MAX) return@edit
            p[Keys.savedSearches] = (old + q).joinToString("\n")
            added = true
        }
        return added
    }

    suspend fun removeSavedSearch(query: String) {
        context.dataStore.edit { p ->
            val old = p[Keys.savedSearches]?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
            p[Keys.savedSearches] = old.filterNot { it.equals(query.trim(), ignoreCase = true) }.joinToString("\n")
        }
    }

    companion object {
        /** Five fits on one line of chips on a small phone without scrolling much. */
        const val RECENT_MAX = 5
        /** A short shelf, not a second notes list: twelve fit above the fold on a tablet. */
        const val SAVED_MAX = 12
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            theme = p[Keys.theme].toEnum(ThemeChoice.LIGHT),
            font = p[Keys.font].toEnum(FontChoice.SERIF),
            sort = p[Keys.sort].toEnum(NoteSort.UPDATED),
            onboarded = p[Keys.onboarded] ?: false,
            appLock = p[Keys.appLock] ?: false,
        )
    }

    suspend fun setTheme(value: ThemeChoice) { context.dataStore.edit { it[Keys.theme] = value.name } }
    suspend fun setFont(value: FontChoice) { context.dataStore.edit { it[Keys.font] = value.name } }
    suspend fun setSort(value: NoteSort) { context.dataStore.edit { it[Keys.sort] = value.name } }
    suspend fun setOnboarded(value: Boolean) { context.dataStore.edit { it[Keys.onboarded] = value } }
    suspend fun setAppLock(value: Boolean) { context.dataStore.edit { it[Keys.appLock] = value } }
}

private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    this?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
