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
import androidx.room.withTransaction
import com.daffyderp.rhylotic.core.model.CollectionEdits
import com.daffyderp.rhylotic.core.model.FieldValues
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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

    /** Applies [change] to the stored collection and saves it. */
    suspend fun edit(folderId: String, change: (NoteCollection) -> NoteCollection) {
        val f = db.folders().get(folderId) ?: return
        val c = CollectionJson.parse(f.collection) ?: return
        db.folders().setCollection(folderId, CollectionJson.write(change(c), f.collection))
    }

    /** The collection's notes (subfolders too when it's deep). */
    private suspend fun itemNotes(folderId: String, c: NoteCollection): List<Note> {
        val folders = db.folders().allActive()
        val ids = if (c.deep) descendants(folderId, folders.map { it.id to it.parentId }) else setOf(folderId)
        return ids.flatMap { db.notes().observeInFolder(it).first() }.map { it.toModel() }
    }

    /**
     * Removes a field: from the collection, every view, and every item's front matter (calculated
     * fields store nothing). Returns how many items lost a value.
     */
    suspend fun removeField(folderId: String, fieldId: String): Int {
        val f = db.folders().get(folderId) ?: return 0
        val c = CollectionJson.parse(f.collection) ?: return 0
        val field = c.field(fieldId) ?: return 0
        var touched = 0
        db.withTransaction {
            if (field.type != FieldType.CALC) for (n in itemNotes(folderId, c)) {
                if (Props.read(n.body)[field.key] == null) continue
                notes.saveEdit(n.copy(body = Props.write(n.body, field.key, null))); touched++
            }
            db.folders().setCollection(folderId, CollectionJson.write(CollectionEdits.removeField(c, fieldId), f.collection))
        }
        return touched
    }

    /** How many items hold a value for [field]. */
    suspend fun valueCount(folderId: String, field: CollectionField): Int {
        val c = db.folders().get(folderId)?.collection?.let(CollectionJson::parse) ?: return 0
        return itemNotes(folderId, c).count { Props.read(it.body)[field.key] != null }
    }

    /**
     * Renames a choice: the option list, every item holding it (case doesn't matter), and any
     * filter that picks it. Returns how many items changed.
     */
    suspend fun renameChoice(folderId: String, fieldId: String, old: String, new: String): Int {
        val f = db.folders().get(folderId) ?: return 0
        val c = CollectionJson.parse(f.collection) ?: return 0
        val field = c.field(fieldId) ?: return 0
        val name = new.trim().ifEmpty { return 0 }
        var touched = 0
        db.withTransaction {
            for (n in itemNotes(folderId, c)) {
                val props = Props.read(n.body)
                val vals = FieldValues.choices(props, field)
                if (vals.none { it.equals(old, true) }) continue
                val renamed = vals.map { if (it.equals(old, true)) name else it }
                val v = if (field.type == FieldType.CHOICES || props[field.key] is PropValue.Many) PropValue.Many(renamed) else PropValue.One(renamed.first())
                notes.saveEdit(n.copy(body = Props.write(n.body, field.key, v))); touched++
            }
            val updated = CollectionEdits.setOptions(c, fieldId, field.options.map { if (it.name.equals(old, true)) it.copy(name = name) else it })
            val withFilters = updated.copy(views = updated.views.map { v -> v.copy(filters = v.filters.map { fs -> if (fs.field == fieldId && fs.value.equals(old, true)) fs.copy(value = name) else fs }) })
            db.folders().setCollection(folderId, CollectionJson.write(withFilters, f.collection))
        }
        return touched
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
