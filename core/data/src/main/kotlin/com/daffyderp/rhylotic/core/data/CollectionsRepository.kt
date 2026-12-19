package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.model.CollectionField
import com.daffyderp.rhylotic.core.model.CollectionStarters
import com.daffyderp.rhylotic.core.model.FieldType
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.NoteCollection
import com.daffyderp.rhylotic.core.model.PropValue
import com.daffyderp.rhylotic.core.model.Props
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** One item of a collection: the note and its parsed properties. */
data class CollectionItem(val note: Note, val props: Map<String, PropValue>)

data class CollectionState(val folder: Folder, val collection: NoteCollection, val items: List<CollectionItem>)

class CollectionsRepository(private val db: RhyloticDatabase, private val notes: NotesRepository) {
    fun collectionOf(folderId: String): Flow<NoteCollection?> = db.folders().observe(folderId).map { CollectionJson.parse(it?.collection) }

    /** The collection, its folder and items (notes in subfolders too, unless the collection says not). */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun state(folderId: String): Flow<CollectionState?> =
        db.folders().observeActive().map { folders ->
            val f = folders.firstOrNull { it.id == folderId } ?: return@map null
            val c = CollectionJson.parse(f.collection) ?: return@map null
            val ids = if (c.deep) descendants(folderId, folders.map { it.id to it.parentId }) else setOf(folderId)
            Triple(f, c, ids)
        }.distinctUntilChanged().flatMapLatest { t ->
            if (t == null) return@flatMapLatest flowOf(null)
            val (f, c, ids) = t
            // Only this collection's notes are read, so edits elsewhere don't reload thousands of bodies.
            db.notes().observeInFolders(ids.toList()).map { rows ->
                CollectionState(Folder(f.id, f.name, f.parentId, f.color, f.createdAt), c, rows.map { r -> r.toModel().let { CollectionItem(it, Props.read(it.body)) } })
            }
        }

    /**
     * The collection a note in [folderId] belongs to: its own folder's, or the nearest
     * ancestor's whose collection includes subfolders (Libraries 2's rule).
     */
    fun collectionForFolder(folderId: String?): Flow<NoteCollection?> = db.folders().observeActive().map { folders ->
        val byId = folders.associateBy { it.id }
        var cur = folderId?.let(byId::get)
        var direct = true
        var found: NoteCollection? = null
        while (cur != null && found == null) {
            val c = CollectionJson.parse(cur.collection)
            if (c != null && (direct || c.deep)) found = c
            direct = false
            cur = cur.parentId?.let(byId::get)
        }
        found
    }

    private fun descendants(root: String, pairs: List<Pair<String, String?>>): Set<String> {
        val out = mutableSetOf(root)
        var grew = true
        while (grew) { grew = false; for ((id, p) in pairs) if (p in out && out.add(id)) grew = true }
        return out
    }

    suspend fun makeCollection(folderId: String, starterId: String) {
        db.folders().setCollection(folderId, CollectionJson.write(CollectionStarters.build(starterId)))
    }

    suspend fun save(folderId: String, c: NoteCollection) {
        val old = db.folders().get(folderId)?.collection
        db.folders().setCollection(folderId, CollectionJson.write(c, old))
    }

    /** Turns the folder back into a plain folder. Notes keep their properties. */
    suspend fun removeCollection(folderId: String) = db.folders().setCollection(folderId, null)

    /** Sets one field on one note (null clears it), through the normal save path so search and links stay right. */
    suspend fun setValue(noteId: String, field: CollectionField, value: PropValue?) {
        val n = notes.getNote(noteId) ?: return
        val clean = when (value) {
            is PropValue.One -> value.takeIf { it.value.isNotBlank() }
            is PropValue.Many -> value.takeIf { it.values.isNotEmpty() }
            null -> null
        }
        val stored = if (field.type == FieldType.CHOICES && clean is PropValue.One) PropValue.Many(listOf(clean.value)) else clean
        notes.saveEdit(n.copy(body = Props.write(n.body, field.key, stored)))
    }

    /** A new item, titled like Libraries 2 ("New book"), with [values] already set. */
    suspend fun newItem(folderId: String, c: NoteCollection, values: Map<CollectionField, PropValue> = emptyMap()): String {
        var body = ""
        for ((f, v) in values) body = Props.write(body, f.key, v)
        return notes.createNote(folderId = folderId, title = "New ${c.item}", body = body)
    }
}
