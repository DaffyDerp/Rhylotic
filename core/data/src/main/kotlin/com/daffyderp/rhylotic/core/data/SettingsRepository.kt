package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.datastore.SettingsStore
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.NoteSort
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import kotlinx.coroutines.flow.Flow

class SettingsRepository(private val store: SettingsStore) {
    val settings: Flow<UserSettings> = store.settings
    suspend fun setTheme(value: ThemeChoice) { store.setTheme(value) }
    suspend fun setFont(value: FontChoice) { store.setFont(value) }
    suspend fun setSort(value: NoteSort) { store.setSort(value) }
    suspend fun setOnboarded(value: Boolean) { store.setOnboarded(value) }
    suspend fun setAppLock(value: Boolean) { store.setAppLock(value) }
    suspend fun setGarden(shown: Boolean? = null, cat: Boolean? = null, southern: Boolean? = null) = store.setGarden(shown, cat, southern)
    val recentSearches: Flow<List<String>> = store.recentSearches
    suspend fun addRecentSearch(query: String) = store.addRecentSearch(query)
    suspend fun clearRecentSearches() = store.clearRecentSearches()
}
