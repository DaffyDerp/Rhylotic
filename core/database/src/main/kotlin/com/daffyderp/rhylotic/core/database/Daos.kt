package com.daffyderp.rhylotic.core.database

import androidx.paging.PagingSource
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
    @Query("SELECT * FROM notes WHERE trashedAt IS NULL AND folderId = :folderId ORDER BY updatedAt DESC")
    fun observeInFolder(folderId: String): Flow<List<NoteWithTags>>

    @Query("SELECT * FROM notes WHERE trashedAt IS NULL AND lower(trim(title)) = lower(trim(:title))")
    suspend fun withTitle(title: String): List<NoteEntity>

    @Transaction
    @Query("SELECT * FROM notes WHERE trashedAt IS NULL AND folderId IN (:folderIds) ORDER BY updatedAt DESC")
    fun observeInFolders(folderIds: List<String>): Flow<List<NoteWithTags>>

    /** Notes that may hold tasks (a task line always has an inline `[field:: value]`). */
    @Transaction
    /** Notes whose front matter may hold a reminder (`remind:`): only those, so the list never reads every body. */
    @Query("SELECT id, title, body FROM notes WHERE trashedAt IS NULL AND lockPayload IS NULL AND body LIKE '---%' AND instr(substr(body, 1, 16384), char(10) || 'remind:') > 0")
    fun observeWithReminders(): Flow<List<ReminderRow>>

    @Query("SELECT * FROM notes WHERE trashedAt IS NULL AND body LIKE '%::%'")
    fun observeWithFields(): Flow<List<NoteWithTags>>

    @Query("DELETE FROM note_versions WHERE noteId = :noteId")
    suspend fun deleteVersions(noteId: String)

    @Query("SELECT title FROM notes WHERE trashedAt IS NULL AND folderId = :folderId")
    suspend fun titlesInFolder(folderId: String): List<String>

    @Transaction
    @Query("SELECT * FROM notes WHERE trashedAt IS NOT NULL ORDER BY trashedAt DESC")
    fun observeTrash(): Flow<List<NoteWithTags>>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    fun observe(id: String): Flow<NoteWithTags?>

    @Transaction
    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun get(id: String): NoteWithTags?

    /** Titles containing [q] (a LIKE pattern part, already escaped), prefix matches first, then most recent. */
    @Query(
        """
        SELECT title FROM notes WHERE trashedAt IS NULL AND trim(title) != '' AND id != :excludeId
        AND title LIKE '%' || :q || '%' ESCAPE '\'
        ORDER BY CASE WHEN title LIKE :q || '%' ESCAPE '\' THEN 0 ELSE 1 END, updatedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun titlesMatching(q: String, excludeId: String, limit: Int): List<String>

    // ----- Web (graph of links) -----
    @Query("SELECT l.fromId AS fromId, l.toTitleKey AS toTitleKey FROM note_links l JOIN notes n ON n.id = l.fromId WHERE n.trashedAt IS NULL")
    suspend fun allLinks(): List<LinkRow>

    @Query("SELECT id, title FROM notes WHERE trashedAt IS NULL")
    suspend fun allTitles(): List<IdTitle>

    /** Every note that isn't locked, trashed ones too (they can come back): those may keep an undo history. */
    @Query("SELECT id FROM notes WHERE lockPayload IS NULL")
    suspend fun unlockedIds(): List<String>

    /** For the quick switcher: every live note's title, most recently edited first. */
    @Query("SELECT id, title FROM notes WHERE trashedAt IS NULL ORDER BY updatedAt DESC")
    suspend fun titlesByRecent(): List<IdTitle>

    /** Live notes titled with a date (`2026-12-19`): daily notes, for the calendar strip. */
    @Query("SELECT id, title FROM notes WHERE trashedAt IS NULL AND title GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]'")
    fun observeDated(): Flow<List<IdTitle>>

    /** The live note with exactly this title, if any (the oldest when there are several). */
    @Query("SELECT id FROM notes WHERE trashedAt IS NULL AND title = :title ORDER BY createdAt LIMIT 1")
    suspend fun idByTitle(title: String): String?

    /** For the Web: each live note's title and folder (the folder colours and clusters it), newest first. */
    @Query("SELECT id, title, folderId, updatedAt FROM notes WHERE trashedAt IS NULL ORDER BY updatedAt DESC, id")
    suspend fun allTitlesWithFolder(): List<IdTitleFolder>

    /** For the Web's filters: every live note's tags (explicit and inline). */
    @Query("SELECT t.noteId AS noteId, t.tag AS tag FROM note_tags t JOIN notes n ON n.id = t.noteId WHERE n.trashedAt IS NULL ORDER BY t.isInline, t.tag")
    suspend fun liveTags(): List<NoteTagRow>

    /** For the home-screen widget: pinned first, then the most recently edited. */
    @Query("SELECT id, title, preview, pinned, updatedAt FROM notes WHERE trashedAt IS NULL AND archivedAt IS NULL ORDER BY pinned DESC, updatedAt DESC LIMIT :limit")
    suspend fun widgetRows(limit: Int): List<WidgetRow>

    /** Changes whenever the widget's list would: a cheap signal, not the notes themselves. */
    @Query("SELECT COUNT(*) || ':' || IFNULL(MAX(updatedAt), 0) || ':' || IFNULL(SUM(pinned), 0) FROM notes WHERE trashedAt IS NULL")
    fun observeWidgetStamp(): Flow<String>


    @Query("SELECT id FROM notes WHERE sourceId = :sourceId LIMIT 1")
    suspend fun idForSource(sourceId: String): String?

    @Query("SELECT id FROM notes WHERE trashedAt IS NULL AND lower(title) = lower(:title) LIMIT 1")
    suspend fun idForTitle(title: String): String?

    // ----- List projection (paged) -----
    // `folderId IS :folderId` matches NULL to NULL, so one query serves the top level and folders.

    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND archivedAt IS NULL AND folderId IS :folderId ORDER BY pinned DESC, updatedAt DESC, id")
    fun pageByUpdated(folderId: String?): PagingSource<Int, NoteListRow>

    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND archivedAt IS NULL AND folderId IS :folderId ORDER BY pinned DESC, createdAt DESC, id")
    fun pageByCreated(folderId: String?): PagingSource<Int, NoteListRow>

    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND archivedAt IS NULL AND folderId IS :folderId ORDER BY pinned DESC, CASE WHEN trim(title) = '' THEN 'untitled' ELSE lower(title) END, id")
    fun pageByTitle(folderId: String?): PagingSource<Int, NoteListRow>

    /** Longest first: words are counted roughly, as the gaps between them (enough to order by). */
    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND folderId IS :folderId ORDER BY pinned DESC, $WORDS DESC, id")
    fun pageByWords(folderId: String?): PagingSource<Int, NoteListRow>

    /**
     * In the order [order] lists them (`,id,id,…,`: a manuscript's scene order), then the rest,
     * oldest first, as the manuscript's binder shows them.
     */
    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND folderId IS :folderId ORDER BY CASE WHEN instr(:order, ',' || id || ',') = 0 THEN 1 ELSE 0 END, instr(:order, ',' || id || ','), createdAt, id")
    fun pageByOrder(folderId: String?, order: String): PagingSource<Int, NoteListRow>

    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND id IN ($TAGGED) ORDER BY pinned DESC, $WORDS DESC, id")
    fun pageByTagWords(tag: String): PagingSource<Int, NoteListRow>

    // Notes with a tag (explicit or inline), across all folders.
    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND archivedAt IS NULL AND id IN ($TAGGED) ORDER BY pinned DESC, updatedAt DESC, id")
    fun pageByTagUpdated(tag: String): PagingSource<Int, NoteListRow>

    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND archivedAt IS NULL AND id IN ($TAGGED) ORDER BY pinned DESC, createdAt DESC, id")
    fun pageByTagCreated(tag: String): PagingSource<Int, NoteListRow>

    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND archivedAt IS NULL AND id IN ($TAGGED) ORDER BY pinned DESC, CASE WHEN trim(title) = '' THEN 'untitled' ELSE lower(title) END, id")
    fun pageByTagTitle(tag: String): PagingSource<Int, NoteListRow>

    @Query("$ROW_SELECT WHERE id IN (:ids)")
    suspend fun rowsByIds(ids: List<String>): List<NoteListRow>

    @Query("SELECT COUNT(*) FROM notes WHERE trashedAt IS NULL")
    fun observeActiveCount(): Flow<Int>

    /**
     * Every live note matching an FTS MATCH expression (built by SearchQuery in
     * :core:data), with its matchinfo blob. Ranking (BM25 with a title boost,
     * then recency) happens in SearchRanking, because Android's SQLite has no
     * ranking function. Only ids, dates and the small blob are read here.
     *
     * CROSS JOIN is deliberate: it makes SQLite drive the query from the FTS
     * index. With a plain JOIN and a bound MATCH parameter the planner scans
     * every note and re-runs the full-text match per row (measured: 4.9 s
     * versus 9 ms for 5,000 notes; see ScaleTest).
     */
    @Query(
        """
        SELECT notes.id AS id, notes.updatedAt AS updatedAt, matchinfo(notes_fts, 'pcnalx') AS info, notes.folderId AS folderId
        FROM notes_fts CROSS JOIN notes ON notes.rowid = notes_fts.rowid
        WHERE notes_fts MATCH :query AND notes.trashedAt IS NULL
        """,
    )
    suspend fun searchMatches(query: String): List<SearchMatch>

    /** Body snippets for one page of results (column 1 = body), about 16 words around the best match. */
    @Query(
        """
        SELECT notes.id AS id, snippet(notes_fts, char(1), char(2), '…', 1, 16) AS snippet
        FROM notes_fts CROSS JOIN notes ON notes.rowid = notes_fts.rowid
        WHERE notes_fts MATCH :query AND notes.id IN (:ids)
        """,
    )
    suspend fun snippets(query: String, ids: List<String>): List<SearchSnippet>

    @Query("SELECT noteId FROM note_tags WHERE lower(tag) = lower(:tag)")
    suspend fun idsWithTag(tag: String): List<String>

    /** The small facts search operators filter on, for every live note. */
    @Query("SELECT id, folderId, pinned, updatedAt, (lockPayload IS NOT NULL) AS locked, favorite, (archivedAt IS NOT NULL) AS archived, status FROM notes WHERE trashedAt IS NULL")
    suspend fun liveFacets(): List<NoteFacet>

    /** Live, unlocked notes whose text contains [needle] exactly (instr: case-sensitive, no wildcards). */
    @Query("SELECT id FROM notes WHERE trashedAt IS NULL AND lockPayload IS NULL AND instr(body, :needle) > 0")
    suspend fun idsWithBodyText(needle: String): List<String>

    /** Notes with at least one open (unresolved) margin comment. */
    @Query("SELECT DISTINCT noteId FROM note_comments WHERE resolvedAt IS NULL")
    suspend fun idsWithOpenComments(): List<String>

    /** Notes with the tag or one nested under it (`tag/…`). */
    @Query("SELECT DISTINCT noteId FROM note_tags")
    suspend fun idsWithAnyTag(): List<String>

    @Query("SELECT DISTINCT noteId FROM note_tags WHERE lower(tag) = lower(:tag) OR lower(tag) LIKE lower(:tag) || '/%'")
    suspend fun idsWithTagOrNested(tag: String): List<String>

    // ----- Whole-database access for backup and restore -----

    @Transaction
    @Query("SELECT * FROM notes ORDER BY createdAt, id")
    suspend fun allWithTags(): List<NoteWithTags>

    @Query("SELECT * FROM note_versions ORDER BY noteId, savedAt")
    suspend fun allVersions(): List<NoteVersionEntity>

    @Insert suspend fun insertVersions(versions: List<NoteVersionEntity>)

    /** Removes every note; tags, links and versions go with them (foreign-key cascade). */
    @Query("DELETE FROM notes")
    suspend fun deleteAll()

    @Upsert suspend fun upsert(note: NoteEntity)

    @Query("UPDATE notes SET trashedAt = :at WHERE id = :id")
    suspend fun setTrashed(id: String, at: Long?)

    @Query("UPDATE notes SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE notes SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE notes SET archivedAt = :at WHERE id = :id")
    suspend fun setArchived(id: String, at: Long?)

    /** Archived notes out of the trash: the ones search leaves out unless asked (`is:archived`). */
    @Query("SELECT id FROM notes WHERE trashedAt IS NULL AND archivedAt IS NOT NULL")
    suspend fun archivedIds(): List<String>

    // ----- The home: a few rows each, observed -----

    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND archivedAt IS NULL AND pinned = 1 ORDER BY updatedAt DESC, id LIMIT :limit")
    fun observePinnedRows(limit: Int): Flow<List<NoteListRow>>

    @Query("$ROW_SELECT WHERE trashedAt IS NULL AND archivedAt IS NULL ORDER BY updatedAt DESC, id LIMIT :limit")
    fun observeRecentRows(limit: Int): Flow<List<NoteListRow>>

    @Query("SELECT COUNT(*) FROM notes WHERE trashedAt IS NULL AND archivedAt IS NULL AND favorite = 1")
    fun observeFavoriteCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM notes WHERE trashedAt IS NULL AND archivedAt IS NOT NULL")
    fun observeArchivedCount(): Flow<Int>

    /** Live notes inside a folder (templates aside): the library's top says where they are when it holds none itself. */
    @Query("SELECT COUNT(*) FROM notes WHERE trashedAt IS NULL AND archivedAt IS NULL AND folderId IS NOT NULL AND folderId != 'rhy:templates'")
    fun observeFiledCount(): Flow<Int>

    /** Status labels in use (live notes), most used first: the filter's choices. */
    @Query("SELECT status AS tag, COUNT(*) AS count FROM notes WHERE trashedAt IS NULL AND archivedAt IS NULL AND status IS NOT NULL GROUP BY lower(status) ORDER BY count DESC, status")
    fun observeStatusCounts(): Flow<List<TagCount>>

    @Query("UPDATE notes SET folderId = :folderId WHERE id = :id")
    suspend fun setFolder(id: String, folderId: String?)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: String)

    /** The live notes at one place of the list (null: the top level), for Select all. */
    @Query("SELECT id FROM notes WHERE trashedAt IS NULL AND folderId IS :folderId")
    suspend fun liveIdsIn(folderId: String?): List<String>

    @Query("SELECT id FROM notes WHERE trashedAt IS NULL AND id IN ($TAGGED)")
    suspend fun liveIdsTagged(tag: String): List<String>

    /** Every note filed in the folder, trashed ones too (deleting the folder moves them all). */
    @Query("SELECT id FROM notes WHERE folderId = :folderId")
    suspend fun idsInFolder(folderId: String): List<String>

    /**
     * Where the notes list can find a picture for each card: from the first `att:` in a note's text
     * (a cover in its front matter comes first, then the first picture), for live, unlocked notes.
     */
    @Query("SELECT id, substr(body, instr(body, 'att:'), 72) AS ref FROM notes WHERE trashedAt IS NULL AND lockPayload IS NULL AND instr(body, 'att:') > 0")
    fun observeAttachmentRefs(): Flow<List<NoteRefRow>>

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
        WHERE notes.trashedAt IS NULL AND notes.archivedAt IS NULL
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
    @Insert suspend fun insertVersion(version: NoteVersionEntity): Long

    @Query("UPDATE note_versions SET name = :name WHERE id = :id")
    suspend fun setVersionName(id: Long, name: String?)

    @Query("SELECT * FROM note_versions WHERE noteId = :noteId ORDER BY savedAt DESC, id DESC")
    fun observeVersions(noteId: String): Flow<List<NoteVersionEntity>>

    @Query("SELECT * FROM note_versions WHERE noteId = :noteId ORDER BY savedAt DESC, id DESC LIMIT 1")
    suspend fun latestVersion(noteId: String): NoteVersionEntity?

    /** Keeps the newest [keep] automatic versions of a note; named snapshots are never pruned. */
    @Query(
        """
        DELETE FROM note_versions WHERE noteId = :noteId AND name IS NULL AND id NOT IN
        (SELECT id FROM note_versions WHERE noteId = :noteId AND name IS NULL ORDER BY savedAt DESC LIMIT :keep)
        """,
    )
    suspend fun pruneVersions(noteId: String, keep: Int)
}

data class TagCount(val tag: String, val count: Int)
data class LinkRow(val fromId: String, val toTitleKey: String)
data class IdTitle(val id: String, val title: String)
data class IdTitleFolder(val id: String, val title: String, val folderId: String?, val updatedAt: Long = 0)
data class NoteTagRow(val noteId: String, val tag: String)
data class WidgetRow(val id: String, val title: String, val preview: String, val pinned: Boolean, val updatedAt: Long)

private const val TAGGED = "SELECT noteId FROM note_tags WHERE lower(tag) = lower(:tag)"

/** A rough word count in SQL: the spaces once line breaks and tabs are spaces too, plus one for any text. */
private const val WORDS = "(CASE WHEN trim(body) = '' THEN 0 ELSE length(trim(replace(replace(body, char(10), ' '), char(9), ' '))) - length(replace(replace(replace(trim(body), char(10), ''), char(9), ''), ' ', '')) + 1 END)"

private const val ROW_SELECT =
    "SELECT id, title, preview, folderId, pinned, createdAt, updatedAt, favorite, icon, color, status, archivedAt, " +
        "(SELECT group_concat(tag, ' ') FROM (SELECT tag FROM note_tags WHERE noteId = notes.id ORDER BY isInline, tag)) AS tagLine " +
        "FROM notes"

@Dao
interface PendingRenameDao {
    @Query("SELECT * FROM pending_renames ORDER BY createdAt") suspend fun all(): List<PendingRenameEntity>
    @Query("SELECT * FROM pending_renames WHERE noteId = :noteId") suspend fun get(noteId: String): PendingRenameEntity?
    @Upsert suspend fun upsert(p: PendingRenameEntity)
    @Query("DELETE FROM pending_renames WHERE noteId = :noteId") suspend fun clear(noteId: String)
}

@Dao
interface AttachmentDao {
    @Upsert suspend fun upsert(attachment: AttachmentEntity)
    @Query("SELECT * FROM attachments WHERE id = :id") suspend fun get(id: String): AttachmentEntity?
    @Query("SELECT * FROM attachments ORDER BY createdAt, id") suspend fun all(): List<AttachmentEntity>
    @Query("DELETE FROM attachments") suspend fun deleteAll()
    @Query("DELETE FROM attachments WHERE id = :id") suspend fun delete(id: String)
    @Query("UPDATE attachments SET name = :name WHERE id = :id") suspend fun rename(id: String, name: String)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders WHERE trashedAt IS NULL ORDER BY lower(name)")
    fun observeActive(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun get(id: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE trashedAt IS NULL")
    suspend fun allActive(): List<FolderEntity>

    @Upsert suspend fun upsert(folder: FolderEntity)

    @Query("UPDATE folders SET collection = :json WHERE id = :id")
    suspend fun setCollection(id: String, json: String?)

    @Query("UPDATE folders SET manuscript = :json WHERE id = :id")
    suspend fun setManuscript(id: String, json: String?)

    @Query("SELECT * FROM folders WHERE trashedAt IS NULL AND manuscript IS NOT NULL AND manuscript NOT LIKE '%\"off\":true%' ORDER BY lower(name)")
    fun observeManuscripts(): kotlinx.coroutines.flow.Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id")
    fun observe(id: String): Flow<FolderEntity?>

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    /** The folder's icon (null: the plain folder) and colour (0: none). */
    @Query("UPDATE folders SET icon = :icon, color = :color WHERE id = :id")
    suspend fun setLook(id: String, icon: String?, color: Int)

    @Query("UPDATE folders SET parentId = :parentId WHERE id = :id")
    suspend fun move(id: String, parentId: String?)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM folders ORDER BY createdAt, id")
    suspend fun all(): List<FolderEntity>

    @Query("DELETE FROM folders")
    suspend fun deleteAll()

    @Insert suspend fun insertAll(folders: List<FolderEntity>)
}

@Dao
interface ActivityDao {
    @Insert
    suspend fun insert(e: ActivityEntity): Long

    @Query("SELECT * FROM activity_log ORDER BY at DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activity_log WHERE noteId = :noteId AND kind = :kind ORDER BY at DESC LIMIT 1")
    suspend fun last(noteId: String, kind: String): ActivityEntity?

    @Query("UPDATE activity_log SET at = :at, title = :title WHERE id = :id")
    suspend fun touch(id: Long, at: Long, title: String)

    /** Keeps the newest [keep] lines. */
    @Query("DELETE FROM activity_log WHERE id NOT IN (SELECT id FROM activity_log ORDER BY at DESC, id DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("DELETE FROM activity_log")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM activity_log")
    suspend fun count(): Int
}

@Dao
interface CommentDao {
    @Query("SELECT * FROM note_comments WHERE noteId = :noteId ORDER BY start, id")
    fun observe(noteId: String): Flow<List<CommentEntity>>

    @Query("SELECT * FROM note_comments ORDER BY noteId, start, id")
    suspend fun all(): List<CommentEntity>

    @Insert
    suspend fun insert(c: CommentEntity): Long

    @Insert
    suspend fun insertAll(cs: List<CommentEntity>)

    @Query("UPDATE note_comments SET body = :body WHERE id = :id")
    suspend fun setBody(id: Long, body: String)

    @Query("UPDATE note_comments SET resolvedAt = :at WHERE id = :id")
    suspend fun setResolved(id: Long, at: Long?)

    /** Where its words were last found, so the next search starts close by. */
    @Query("UPDATE note_comments SET start = :start WHERE id = :id")
    suspend fun setStart(id: Long, start: Int)

    @Query("DELETE FROM note_comments WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM note_comments WHERE noteId = :noteId")
    suspend fun deleteFor(noteId: String)
}
