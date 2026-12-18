package com.daffyderp.rhylotic.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Transaction
    @Query("SELECT * FROM notes WHERE trashedAt IS NULL ORDER BY pinned DESC, updatedAt DESC")
    fun observeActive(): Flow<List<NoteWithTags>>

    @Transaction
    @Query("SELECT * FROM notes WHERE trashedAt IS NOT NULL ORDER BY trashedAt DESC")
    fun observeTrash(): Flow<List<NoteWithTags>>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    fun observe(id: String): Flow<NoteWithTags?>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: String): NoteWithTags?

    @Query("SELECT id FROM notes WHERE sourceId = :sourceId LIMIT 1")
    suspend fun idForSource(sourceId: String): String?

    @Query("SELECT id FROM notes WHERE trashedAt IS NULL AND lower(title) = lower(:title) LIMIT 1")
    suspend fun idForTitle(title: String): String?

    /**
     * Full-text search. [query] must already be an FTS MATCH expression
     * (see SearchQuery in :core:data). Results are ranked roughly by how many
     * columns matched, then by recency.
     */
    @Transaction
    @Query(
        """
        SELECT notes.* FROM notes
        JOIN notes_fts ON notes.rowid = notes_fts.rowid
        WHERE notes_fts MATCH :query AND notes.trashedAt IS NULL
        ORDER BY notes.pinned DESC, notes.updatedAt DESC
        LIMIT 200
        """,
    )
    fun search(query: String): Flow<List<NoteWithTags>>

    @Upsert suspend fun upsert(note: NoteEntity)

    @Query("UPDATE notes SET trashedAt = :at WHERE id = :id")
    suspend fun setTrashed(id: String, at: Long?)

    @Query("UPDATE notes SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE notes SET folderId = :folderId WHERE id = :id")
    suspend fun setFolder(id: String, folderId: String?)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM notes WHERE trashedAt IS NOT NULL")
    suspend fun emptyTrash()

    // Tags
    @Query("DELETE FROM note_tags WHERE noteId = :noteId")
    suspend fun clearTags(noteId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTags(tags: List<NoteTagEntity>)

    @Query(
        """
        SELECT note_tags.tag AS tag, COUNT(*) AS count FROM note_tags
        JOIN notes ON notes.id = note_tags.noteId
        WHERE notes.trashedAt IS NULL
        GROUP BY lower(note_tags.tag) ORDER BY count DESC, tag
        """,
    )
    fun observeTagCounts(): Flow<List<TagCount>>

    // Links
    @Query("DELETE FROM note_links WHERE fromId = :noteId")
    suspend fun clearLinks(noteId: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLinks(links: List<NoteLinkEntity>)

    /** Every note (trashed included) that links to the lower-cased title [titleKey]. */
    @Query("SELECT DISTINCT fromId FROM note_links WHERE toTitleKey = :titleKey")
    suspend fun idsLinkingTo(titleKey: String): List<String>

    @Transaction
    @Query(
        """
        SELECT notes.* FROM notes JOIN note_links ON notes.id = note_links.fromId
        WHERE note_links.toTitleKey = :titleKey AND notes.trashedAt IS NULL
        ORDER BY notes.updatedAt DESC
        """,
    )
    fun observeBacklinks(titleKey: String): Flow<List<NoteWithTags>>

    // Versions
    @Insert suspend fun insertVersion(version: NoteVersionEntity)

    @Query("SELECT * FROM note_versions WHERE noteId = :noteId ORDER BY savedAt DESC")
    fun observeVersions(noteId: String): Flow<List<NoteVersionEntity>>

    @Query("SELECT * FROM note_versions WHERE noteId = :noteId ORDER BY savedAt DESC LIMIT 1")
    suspend fun latestVersion(noteId: String): NoteVersionEntity?

    /** Keeps the newest [keep] versions of a note. */
    @Query(
        """
        DELETE FROM note_versions WHERE noteId = :noteId AND id NOT IN
        (SELECT id FROM note_versions WHERE noteId = :noteId ORDER BY savedAt DESC LIMIT :keep)
        """,
    )
    suspend fun pruneVersions(noteId: String, keep: Int)
}

data class TagCount(val tag: String, val count: Int)

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders WHERE trashedAt IS NULL ORDER BY lower(name)")
    fun observeActive(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun get(id: String): FolderEntity?

    @Upsert suspend fun upsert(folder: FolderEntity)

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("UPDATE folders SET parentId = :parentId WHERE id = :id")
    suspend fun move(id: String, parentId: String?)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: String)
}
