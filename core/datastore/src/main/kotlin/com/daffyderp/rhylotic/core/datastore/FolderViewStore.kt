package com.daffyderp.rhylotic.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.daffyderp.rhylotic.core.model.NoteSort
import com.daffyderp.rhylotic.core.model.NoteView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.folderViews: DataStore<Preferences> by preferencesDataStore(name = "folder_views")

/** How one place in the notes list is sorted and laid out; null where it follows the default. */
data class FolderView(val sort: NoteSort? = null, val view: NoteView? = null)

/**
 * The notes list's sort and view, remembered per place: each folder by its id, All notes as
 * [ALL], a tag filter as `#tag`. Kept apart from the app's settings (its own small file), so a
 * place nobody has arranged simply follows the default.
 */
class FolderViewStore(private val context: Context) {
    /** Every place that has its own sort or view, by key. */
    val all: Flow<Map<String, FolderView>> = context.folderViews.data.map { p ->
        val out = HashMap<String, FolderView>()
        for ((k, v) in p.asMap()) {
            val name = k.name
            val value = v as? String ?: continue
            when {
                name.startsWith(SORT) -> name.removePrefix(SORT).let { key -> out[key] = (out[key] ?: FolderView()).copy(sort = NoteSort.entries.firstOrNull { it.name == value }) }
                name.startsWith(VIEW) -> name.removePrefix(VIEW).let { key -> out[key] = (out[key] ?: FolderView()).copy(view = NoteView.entries.firstOrNull { it.name == value }) }
            }
        }
        out
    }

    suspend fun setSort(key: String, sort: NoteSort) { context.folderViews.edit { it[stringPreferencesKey(SORT + key)] = sort.name } }
    suspend fun setView(key: String, view: NoteView) { context.folderViews.edit { it[stringPreferencesKey(VIEW + key)] = view.name } }

    companion object {
        /** All notes (the top level). */
        const val ALL = "all"
        private const val SORT = "sort:"
        private const val VIEW = "view:"

        /** The key for a place in the list: a tag filter, a folder, or All notes. */
        fun keyFor(folderId: String?, tag: String?): String = when {
            tag != null -> "#" + tag.lowercase()
            folderId != null -> folderId
            else -> ALL
        }
    }
}
