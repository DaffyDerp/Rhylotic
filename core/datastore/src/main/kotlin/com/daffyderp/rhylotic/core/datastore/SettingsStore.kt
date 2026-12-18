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
    }

    val settings: Flow<UserSettings> = context.dataStore.data.map { p ->
        UserSettings(
            theme = p[Keys.theme].toEnum(ThemeChoice.LIGHT),
            font = p[Keys.font].toEnum(FontChoice.SERIF),
            sort = p[Keys.sort].toEnum(NoteSort.UPDATED),
            onboarded = p[Keys.onboarded] ?: false,
        )
    }

    suspend fun setTheme(value: ThemeChoice) { context.dataStore.edit { it[Keys.theme] = value.name } }
    suspend fun setFont(value: FontChoice) { context.dataStore.edit { it[Keys.font] = value.name } }
    suspend fun setSort(value: NoteSort) { context.dataStore.edit { it[Keys.sort] = value.name } }
    suspend fun setOnboarded(value: Boolean) { context.dataStore.edit { it[Keys.onboarded] = value } }
}

private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    this?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
