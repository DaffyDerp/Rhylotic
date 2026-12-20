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
    suspend fun setAccent(theme: String, accent: String?) = store.setAccent(theme, accent)
    suspend fun setAppIcon(value: com.daffyderp.rhylotic.core.model.AppIconChoice) = store.setAppIcon(value)
    suspend fun setSwipe(right: com.daffyderp.rhylotic.core.model.SwipeAction? = null, left: com.daffyderp.rhylotic.core.model.SwipeAction? = null) = store.setSwipe(right, left)
    suspend fun setDockOrder(order: List<String>) = store.setDockOrder(order)
    suspend fun setToolbar(order: List<String>, hidden: Set<String>) = store.setToolbar(order, hidden)
    suspend fun markHintSeen(id: String) = store.markHintSeen(id)
    suspend fun resetHints() = store.resetHints()
    val recentSearches: Flow<List<String>> = store.recentSearches
    suspend fun addRecentSearch(query: String) = store.addRecentSearch(query)
    suspend fun clearRecentSearches() = store.clearRecentSearches()
    val savedSearches: Flow<List<String>> = store.savedSearches
    suspend fun addSavedSearch(query: String): Boolean = store.addSavedSearch(query)
    suspend fun removeSavedSearch(query: String) = store.removeSavedSearch(query)
}
