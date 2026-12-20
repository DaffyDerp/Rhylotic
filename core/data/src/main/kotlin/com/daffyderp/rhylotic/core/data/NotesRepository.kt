package com.daffyderp.rhylotic.core.data

import kotlinx.coroutines.flow.first
import com.daffyderp.rhylotic.core.database.FolderEntity
import com.daffyderp.rhylotic.core.database.NoteEntity
import com.daffyderp.rhylotic.core.database.PendingRenameEntity
import com.daffyderp.rhylotic.core.database.NoteListRow
import com.daffyderp.rhylotic.core.database.NoteLinkEntity
import com.daffyderp.rhylotic.core.database.NoteTagEntity
import com.daffyderp.rhylotic.core.database.NoteVersionEntity
import com.daffyderp.rhylotic.core.database.NoteWithTags
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.database.TagCount
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.NoteVersion
import com.daffyderp.rhylotic.core.model.NoteSort
import com.daffyderp.rhylotic.core.model.NoteSummary
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NotesRepository(private val db: RhyloticDatabase) {
    /** Local record of what happened to notes. */
    val activity = ActivityLog(db)

    private val notes = db.notes()
    private val folders = db.folders()

    val activeNotes: Flow<List<Note>> = notes.observeActive().map { list -> list.map { it.toModel() } }
    val trashedNotes: Flow<List<Note>> = notes.observeTrash().map { list -> list.map { it.toModel() } }
    val folderList: Flow<List<Folder>> = folders.observeActive().map { list -> list.map { it.toModel() } }
    val tagCounts: Flow<List<TagCount>> = notes.observeTagCounts()

    fun note(id: String): Flow<Note?> = notes.observe(id).map { it?.toModel() }
    suspend fun getNote(id: String): Note? = notes.get(id)?.toModel()

    /** Reminders set on notes (front matter `remind:`), by note id, with the note's title. */
    val noteReminders: Flow<Map<String, Pair<String, com.daffyderp.rhylotic.core.model.NoteReminder>>> = notes.observeWithReminders().map { rows ->
        rows.mapNotNull { r -> com.daffyderp.rhylotic.core.model.NoteReminders.read(r.body)?.let { r.id to (r.title.ifBlank { "Untitled" } to it) } }.toMap()
    }

    /** Sets (or with null, removes) a note's reminder: an ordinary edit of its front matter. False if the note is gone or locked. */
    suspend fun setReminder(id: String, reminder: com.daffyderp.rhylotic.core.model.NoteReminder?, now: Long = System.currentTimeMillis()): Boolean {
        val n = getNote(id) ?: return false
        if (n.locked) return false
        val body = com.daffyderp.rhylotic.core.model.NoteReminders.write(n.body, reminder)
        if (body != n.body) saveEdit(n.copy(body = body), now = now)
        return true
    }

    /** The bodies of notes (out of the trash) titled [title], whatever the case: to tell a note that is already here. */
    suspend fun bodiesTitled(title: String): List<String> = notes.withTitle(title).map { it.body }

    val activeCount: Flow<Int> = notes.observeActiveCount()

    /** The home-screen widget's rows, and a cheap signal that they may have changed. */
    suspend fun widgetRows(limit: Int) = notes.widgetRows(limit)
    val widgetStamp: Flow<String> = notes.observeWidgetStamp()

    /** The notes list for one folder (null = top level), paged, with no bodies loaded. */
    fun pagedNotes(folderId: String?, sort: NoteSort, order: List<String> = emptyList()): Flow<PagingData<NoteSummary>> =
        Pager(PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false)) {
            when (sort) {
                NoteSort.UPDATED -> notes.pageByUpdated(folderId)
                NoteSort.CREATED -> notes.pageByCreated(folderId)
                NoteSort.TITLE -> notes.pageByTitle(folderId)
                NoteSort.WORDS -> notes.pageByWords(folderId)
                NoteSort.MANUAL -> notes.pageByOrder(folderId, order.joinToString(",", prefix = ",", postfix = ","))
            }
        }.flow.map { data -> data.map { it.toSummary() } }

    /** Notes carrying [tag] (explicit or inline, any case) across all folders, paged. */
    fun pagedNotesWithTag(tag: String, sort: NoteSort): Flow<PagingData<NoteSummary>> =
        Pager(PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false)) {
            when (sort) {
                NoteSort.UPDATED -> notes.pageByTagUpdated(tag)
                NoteSort.CREATED -> notes.pageByTagCreated(tag)
                NoteSort.TITLE -> notes.pageByTagTitle(tag)
                NoteSort.WORDS -> notes.pageByTagWords(tag)
                // Notes from every folder have no one manuscript order.
                NoteSort.MANUAL -> notes.pageByTagUpdated(tag)
            }
        }.flow.map { data -> data.map { it.toSummary() } }

    /**
     * Search across all folders, most relevant first (title matches boosted), then most recent.
     * Operators (`tag:`, `folder:`, `has:`, `is:`, `before:`… see [SearchOperators]) narrow it; with
     * only operators, the newest notes that pass come first. Null for a blank query.
     */
    fun pagedSearch(text: String, scope: SearchScope = SearchScope.Everywhere): Flow<PagingData<NoteSummary>>? =
        SearchOperators.parse(text).takeUnless { it.isEmpty }?.let { q ->
            Pager(PagingConfig(pageSize = PAGE_SIZE, enablePlaceholders = false)) { RankedSearchPagingSource(db, q, scope) }
                .flow.map { data -> data.map { it.toSummary() } }
        }

    /** Search results (operators included) as a plain ranked list of ids (for tests and non-UI callers). */
    suspend fun rankedSearchIds(text: String, scope: SearchScope = SearchScope.Everywhere): List<String> =
        SearchFilter.rankedIds(db, SearchOperators.parse(text), scope)

    /** Full-text matches only, operators not read (for internal lookups such as mentions). */
    private suspend fun rankedMatchIds(text: String): List<String> {
        val match = SearchQuery.toMatch(text) ?: return emptyList()
        return SearchRanking.rank(notes.searchMatches(match), { it.info }, { it.updatedAt }, { it.id })
    }

    /** A note that names [Mention.title]'s note in plain words, with the sentences where it does. */
    data class Mention(val noteId: String, val noteTitle: String, val ranges: List<IntRange>, val contexts: List<String>)

    /**
     * Unlinked mentions of [title]: other live notes whose text names it outside any link, found
     * through the search index (a phrase search for the title) and confirmed word by word.
     */
    suspend fun unlinkedMentions(title: String, excludeId: String, limit: Int = 30): List<Mention> {
        val t = title.trim()
        if (t.length < 2) return emptyList()
        val out = ArrayList<Mention>()
        for (id in rankedMatchIds("\"$t\"")) {
            if (id == excludeId) continue
            val n = getNote(id)?.takeIf { it.trashedAt == null && !it.locked } ?: continue
            val found = com.daffyderp.rhylotic.core.model.Mentions.find(n.body, t)
            if (found.isNotEmpty()) out += Mention(n.id, n.title.ifBlank { "Untitled" }, found, found.map { com.daffyderp.rhylotic.core.model.Mentions.context(n.body, it) })
            if (out.size >= limit) break
        }
        return out
    }

    /** Turns the first unlinked mention of [title] at [range] in note [noteId] into a link; false if it moved meanwhile. */
    suspend fun linkMention(noteId: String, range: IntRange, title: String): Boolean {
        val n = getNote(noteId) ?: return false
        if (range.last >= n.body.length || !n.body.substring(range.first, range.last + 1).equals(title.trim(), ignoreCase = true)) return false
        saveEdit(n.copy(body = com.daffyderp.rhylotic.core.model.Mentions.link(n.body, range, title.trim())))
        return true
    }

    fun backlinks(title: String): Flow<List<Note>> =
        notes.observeBacklinks(title.trim().lowercase()).map { list -> list.map { it.toModel() } }

    fun versions(noteId: String): Flow<List<NoteVersion>> =
        notes.observeVersions(noteId).map { list ->
            list.map { NoteVersion(it.id, it.noteId, it.title, it.body, it.savedAt, it.name) }
        }

    /**
     * Keeps the note as it is now as a named snapshot ("before the big rewrite"): named versions are
     * never pruned. Returns the version's id, or null when the note is gone, locked or empty.
     */
    suspend fun snapshot(noteId: String, name: String, now: Long = System.currentTimeMillis(), title: String? = null, body: String? = null): Long? {
        val n = getNote(noteId)?.takeIf { !it.locked } ?: return null
        val t = title ?: n.title; val b = body ?: n.body
        if (t.isBlank() && b.isBlank()) return null
        val clean = name.trim().replace(Regex("\\s+"), " ").take(MAX_SNAPSHOT_NAME).ifBlank { return null }
        return notes.insertVersion(NoteVersionEntity(noteId = n.id, title = t, body = b, savedAt = now, name = clean))
    }

    /** Names (or with a blank name, un-names) a kept version; an un-named one is pruned like the rest again. */
    suspend fun nameVersion(versionId: Long, name: String?) =
        notes.setVersionName(versionId, name?.trim()?.replace(Regex("\\s+"), " ")?.take(MAX_SNAPSHOT_NAME)?.takeIf { it.isNotEmpty() })

    // ----- Favourites and the archive -----

    suspend fun setFavorite(id: String, favorite: Boolean) = notes.setFavorite(id, favorite)

    /** Archives notes: they leave every list and search (unless `is:archived`), and wait in Archive. */
    suspend fun archive(ids: List<String>, now: Long = System.currentTimeMillis()) = db.withTransaction { ids.forEach { notes.setArchived(it, now) } }
    suspend fun unarchive(ids: List<String>) = db.withTransaction { ids.forEach { notes.setArchived(it, null) } }

    val favoriteCount: Flow<Int> = notes.observeFavoriteCount()
    val archivedCount: Flow<Int> = notes.observeArchivedCount()
    /** Live notes that are in a folder (not templates). */
    val filedCount: Flow<Int> = notes.observeFiledCount()
    /** Status labels in use, most used first. */
    val statusCounts: Flow<List<TagCount>> = notes.observeStatusCounts()

    /** The home's pinned and recent notes: a few rows each, no bodies. */
    fun pinnedRows(limit: Int): Flow<List<NoteSummary>> = notes.observePinnedRows(limit).map { l -> l.map { it.toSummary() } }
    fun recentRows(limit: Int): Flow<List<NoteSummary>> = notes.observeRecentRows(limit).map { l -> l.map { it.toSummary() } }

    /** A folder's icon (null: the plain folder) and colour (0: none). */
    suspend fun setFolderLook(id: String, icon: String?, color: Int) = folders.setLook(id, icon, color)

    suspend fun idForTitle(title: String): String? = notes.idForTitle(title.trim())

    /** The Web: linked notes and their links, at most [maxNodes] of the most-linked notes. */
    suspend fun webGraph(maxNodes: Int = WEB_MAX_NODES, maxLonely: Int = WEB_MAX_LONELY): WebGraph = WebGraphBuilder.build(db, maxNodes, maxLonely)

    /**
     * For the cards view: each note's picture, as an attachment id (its cover, or else the first
     * `att:` it refers to; the caller checks that it is a picture). Locked notes have none.
     */
    val attachmentRefs: Flow<Map<String, String>> = notes.observeAttachmentRefs().map { rows ->
        rows.mapNotNull { r -> ATT_REF.find(r.ref)?.value?.let { r.id to it.removePrefix("att:") } }.toMap()
    }

    /** Days that have a daily note, each with the note's id. */
    val dailyNotes: Flow<Map<java.time.LocalDate, String>> = notes.observeDated().map { rows ->
        rows.mapNotNull { r -> com.daffyderp.rhylotic.core.model.DailyNotes.dateOf(r.title)?.let { it to r.id } }.toMap()
    }

    /**
     * The note for [date], made if there isn't one: titled by the date, in the Daily folder (made
     * too, at the top level, the first time). An existing note with that title anywhere is used
     * as it is, so a journal imported from elsewhere is picked up rather than doubled.
     */
    /** Ids of notes that aren't locked (trashed included): the only notes whose undo history may stay on disk. */
    suspend fun unlockedIds(): List<String> = notes.unlockedIds()

    suspend fun dailyNote(date: java.time.LocalDate, now: Long = System.currentTimeMillis()): String {
        val title = com.daffyderp.rhylotic.core.model.DailyNotes.title(date)
        notes.idByTitle(title)?.let { return it }
        val folder = folders.allActive().firstOrNull { it.parentId == null && it.name.equals(com.daffyderp.rhylotic.core.model.DailyNotes.FOLDER, ignoreCase = true) }?.id
            ?: createFolder(com.daffyderp.rhylotic.core.model.DailyNotes.FOLDER, null)
        return createNote(folderId = folder, title = title, now = now)
    }

    /** Every live note as (id, title), most recently edited first: what the quick switcher searches. */
    suspend fun titlesByRecent(): List<Pair<String, String>> = notes.titlesByRecent().map { it.id to it.title }

    /** Note titles for `[[` autocomplete: ones starting with [text] first, then ones containing it, newest first. */
    suspend fun titlesMatching(text: String, excludeId: String = "", limit: Int = 6): List<String> {
        val escaped = text.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        return notes.titlesMatching(escaped, excludeId, limit).distinctBy { it.lowercase() }
    }

    /** Other notes (trashed included) whose links would change if [title] were renamed. */
    suspend fun notesLinkingTo(title: String, excludeId: String? = null): List<String> =
        notes.idsLinkingTo(title.trim().lowercase()).filter { it != excludeId }

    /**
     * Saves [note] under its new title and rewrites every `[[oldTitle…]]` link in
     * other notes to match, all in one transaction: either every link is updated
     * or none is. Returns how many other notes changed.
     */
    suspend fun renameNote(note: Note, oldTitle: String, now: Long = System.currentTimeMillis()): Int =
        db.withTransaction {
            saveEdit(note.copy(body = Markdown.renameLinks(note.body, oldTitle, note.title)), now)
            val changed = rewriteLinks(oldTitle, note.title, excludeId = note.id)
            db.pendingRenames().clear(note.id)
            changed
        }

    private suspend fun rewriteLinks(oldTitle: String, newTitle: String, excludeId: String): Int {
        var changed = 0
        for (id in notesLinkingTo(oldTitle, excludeId = excludeId)) {
            val other = getNote(id) ?: continue
            val body = Markdown.renameLinks(other.body, oldTitle, newTitle)
            if (body != other.body) { save(other.copy(body = body)); changed++ }
        }
        return changed
    }

    // ----- Pending renames (survive ON_STOP and process death) -----

    /**
     * Records that [noteId] was renamed from [oldTitle]. If a rename is already
     * pending, its original old title is kept, since that's what links point at.
     * Renaming back to the old title clears it.
     */
    suspend fun recordPendingRename(noteId: String, oldTitle: String, newTitle: String, now: Long = System.currentTimeMillis()) {
        val dao = db.pendingRenames()
        val original = dao.get(noteId)?.oldTitle ?: oldTitle
        if (original.isBlank() || newTitle.isBlank() || original.trim().equals(newTitle.trim(), ignoreCase = true)) dao.clear(noteId)
        else dao.upsert(PendingRenameEntity(noteId, original, newTitle.trim(), now))
    }

    suspend fun clearPendingRename(noteId: String) = db.pendingRenames().clear(noteId)

    /**
     * Renames that still have links to update. Ones whose note is gone or that
     * no longer have any linking notes are cleared quietly.
     */
    suspend fun pendingRenames(): List<PendingRename> = buildList {
        for (p in db.pendingRenames().all()) {
            val note = getNote(p.noteId)
            val count = if (note == null) 0 else notesLinkingTo(p.oldTitle, excludeId = p.noteId).size
            if (note == null || count == 0) db.pendingRenames().clear(p.noteId)
            else add(PendingRename(p.noteId, p.oldTitle, note.title, count))
        }
    }

    /** Points the links at the note's current title, in one transaction, and clears the pending rename. */
    suspend fun applyPendingRename(p: PendingRename): Int = db.withTransaction {
        val changed = rewriteLinks(p.oldTitle, p.newTitle, excludeId = p.noteId)
        db.pendingRenames().clear(p.noteId)
        changed
    }

    /**
     * Benchmark builds only: fills an empty database with [count] notes in 12 folders, the first
     * [linked] of them linked to each other (two links each), so the list and the Web
     * can be measured at size. Does nothing if any note exists.
     */
    suspend fun seedForBenchmark(count: Int, linked: Int) {
        // Seeded once: other benchmarks (the long manuscript) may have made notes of their own first.
        if (notes.idByTitle("Note 0") != null) return
        val folders = (0 until 12).map { createFolder("Folder ${it + 1}", null) }
        val rnd = java.util.Random(7)
        val words = listOf("garden", "letters", "seed", "frost", "library", "margin", "compost", "lantern", "harbour", "quill", "almanac", "meadow")
        val now = System.currentTimeMillis()
        db.withTransaction {
            for (i in 0 until count) {
                val links = if (i < linked) (0 until 2).joinToString(" ") { "[[Note ${rnd.nextInt(linked)}]]" } else ""
                val body = buildString {
                    append("A note about the ${words[i % words.size]} and the ${words[(i * 7) % words.size]}. ")
                    append("Written for measuring how Rhylotic holds up with thousands of notes. ")
                    append(links)
                    if (i % 5 == 0) append("\n\n- [ ] Follow up on ${words[(i * 3) % words.size]}")
                }
                save(Note(newId(), "Note $i", body, folders[i % folders.size], emptyList(), pinned = i < 3, favorite = false, createdAt = now - i * 60_000L, updatedAt = now - i * 60_000L))
            }
        }
    }

    /**
     * Benchmark builds only: a manuscript of about [words] words (chapters, paragraphs, a little
     * emphasis, a few links and footnotes, like real long-form writing), for measuring typing in
     * the editor. Returns its id; made once.
     */
    suspend fun seedLongNoteForBenchmark(words: Int): String {
        val title = "Long manuscript"
        db.notes().allTitles().firstOrNull { it.title == title }?.let { return it.id }
        val rnd = java.util.Random(11)
        val lexicon = listOf("the", "lantern", "harbour", "and", "of", "a", "quiet", "road", "she", "remembered", "letters", "under", "frost",
            "margin", "was", "in", "to", "morning", "library", "he", "said", "nothing", "about", "rain", "garden", "wall", "between", "them", "it", "light")
        val body = StringBuilder(words * 7)
        var written = 0; var chapter = 1
        while (written < words) {
            body.append("# Chapter ").append(chapter++).append("\n\n")
            repeat(18) {
                val n = 60 + rnd.nextInt(80)
                for (w in 0 until n) {
                    val word = lexicon[rnd.nextInt(lexicon.size)]
                    when (rnd.nextInt(60)) { 0 -> body.append("*").append(word).append("*"); 1 -> body.append("**").append(word).append("**"); 2 -> body.append("[[Note ").append(rnd.nextInt(50)).append("]]"); else -> body.append(word) }
                    body.append(if (w == n - 1) "." else if (rnd.nextInt(14) == 0) ", " else " ")
                }
                if (rnd.nextInt(8) == 0) body.append("[^").append(written).append("]")
                body.append("\n\n"); written += n
            }
        }
        return createNote(title = title, body = body.toString())
    }

    suspend fun createNote(
        folderId: String? = null,
        title: String = "",
        body: String = "",
        now: Long = System.currentTimeMillis(),
    ): String {
        val id = newId()
        save(Note(id, title, body, folderId, emptyList(), pinned = false, favorite = false, createdAt = now, updatedAt = now))
        activity.record(ActivityKind.CREATED, title, id, now = now)
        return id
    }

    /**
     * Writes a note plus its derived tables (tags, links) in one transaction.
     * Explicit tags are stored as given; inline `#tags` are recomputed from the
     * body every time, so removing one from the text removes the tag.
     */
    suspend fun save(note: Note, sourceId: String? = null) {
        db.withTransaction {
            val existingSource = if (sourceId == null) notes.get(note.id)?.note?.sourceId else sourceId
            notes.upsert(note.toEntity(existingSource, Markdown.preview(note.body, NoteSummary.PREVIEW_CHARS, title = note.title)))
            notes.clearTags(note.id)
            val explicit = note.tags.map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
            val explicitKeys = explicit.map { it.lowercase() }.toSet()
            val inline = Markdown.inlineTags(note.body).filter { it.lowercase() !in explicitKeys }
            val rows = explicit.map { NoteTagEntity(note.id, it, isInline = false) } +
                inline.map { NoteTagEntity(note.id, it, isInline = true) }
            if (rows.isNotEmpty()) notes.insertTags(rows)
            notes.clearLinks(note.id)
            val links = Markdown.wikiLinks(note.body)
            if (links.isNotEmpty()) notes.insertLinks(links.map { NoteLinkEntity(note.id, it.lowercase()) })
        }
    }

    /**
     * Saves an edit and, at most every [VERSION_INTERVAL_MS], a version-history
     * snapshot of the previous text. Snapshot and save are one transaction: a
     * failed save leaves neither a half-written note nor an orphan snapshot.
     *
     * [keepVersion] (title, text) is the text as it stood just before a change made all at once
     * (Replace all, moving a section, putting a version back): it is kept as a version whatever the
     * interval, unless the newest version already is that text. An empty note is never kept: a
     * version with nothing in it has nothing to put back.
     */
    suspend fun saveEdit(note: Note, now: Long = System.currentTimeMillis(), keepVersion: Pair<String, String>? = null) {
        db.withTransaction {
            val before = notes.get(note.id)?.note
            val last = notes.latestVersion(note.id)
            val keep = keepVersion?.takeIf { (t, b) -> (t.isNotBlank() || b.isNotBlank()) && (t != note.title || b != note.body) }
            if (keep != null) {
                if (last == null || last.title != keep.first || last.body != keep.second) {
                    notes.insertVersion(NoteVersionEntity(noteId = note.id, title = keep.first, body = keep.second, savedAt = now))
                    notes.pruneVersions(note.id, MAX_VERSIONS)
                }
            } else if (before != null && (before.title != note.title || before.body != note.body) && (before.title.isNotBlank() || before.body.isNotBlank())) {
                if (last == null || now - last.savedAt >= VERSION_INTERVAL_MS) {
                    notes.insertVersion(NoteVersionEntity(noteId = note.id, title = before.title, body = before.body, savedAt = now))
                    notes.pruneVersions(note.id, MAX_VERSIONS)
                }
            }
            faultAfterSnapshot?.invoke()
            // Pinned, starred and archived are changed only by their own actions (never by an edit):
            // an editor holding an older copy of the note must not undo them when it saves.
            val flags = before?.let { note.copy(pinned = it.pinned, favorite = it.favorite, archivedAt = it.archivedAt) } ?: note
            save(flags.copy(updatedAt = now))
            if (before != null && (before.title != note.title || before.body != note.body)) activity.record(ActivityKind.EDITED, note.title, note.id, now = now)
        }
    }

    /** Test seam: runs inside saveEdit's transaction between the snapshot and the save. */
    @androidx.annotation.VisibleForTesting
    internal var faultAfterSnapshot: (() -> Unit)? = null

    suspend fun duplicate(id: String): String? {
        val src = getNote(id) ?: return null
        val now = System.currentTimeMillis()
        val copyId = newId()
        save(src.copy(id = copyId, title = "${src.displayTitle} (copy)", pinned = false, archivedAt = null, createdAt = now, updatedAt = now))
        return copyId
    }

    suspend fun setPinned(id: String, pinned: Boolean) = notes.setPinned(id, pinned)
    suspend fun moveToFolder(id: String, folderId: String?) = notes.setFolder(id, folderId)
    suspend fun trash(id: String) {
        notes.setTrashed(id, System.currentTimeMillis())
        activity.record(ActivityKind.TRASHED, notes.get(id)?.note?.title.orEmpty(), id)
    }
    suspend fun restore(id: String) {
        notes.setTrashed(id, null)
        activity.record(ActivityKind.RESTORED, notes.get(id)?.note?.title.orEmpty(), id)
    }
    /**
     * Adds an explicit tag to each note that doesn't have it yet (locked notes are skipped: their
     * tags would show). Goes through the normal save, so search and tag counts follow. Returns how many changed.
     */
    suspend fun addTag(ids: List<String>, tag: String): Int = addTagTo(ids, tag).size

    /** As [addTag], returning the notes that got the tag (so Undo takes it off just those). */
    suspend fun addTagTo(ids: List<String>, tag: String): List<String> {
        val t = tag.trim().removePrefix("#").replace(Regex("\\s+"), "-").ifEmpty { return emptyList() }
        val changed = ArrayList<String>()
        for (id in ids) {
            val note = getNote(id) ?: continue
            if (note.locked || note.allTags.any { it.equals(t, true) }) continue
            saveEdit(note.copy(tags = note.tags + t)); changed += id
        }
        return changed
    }

    /** Undo for [addTag]: takes explicit tag [tag] off each of [ids] again. */
    suspend fun removeTag(ids: List<String>, tag: String) {
        val t = tag.trim().removePrefix("#")
        for (id in ids) {
            val note = getNote(id) ?: continue
            if (note.locked || note.tags.none { it.equals(t, true) }) continue
            saveEdit(note.copy(tags = note.tags.filterNot { it.equals(t, true) }))
        }
    }

    /** Which of [ids] are pinned now (Undo for pinning several puts each back as it was). */
    suspend fun pinnedStates(ids: List<String>): Map<String, Boolean> = ids.mapNotNull { id -> notes.get(id)?.note?.let { id to it.pinned } }.toMap()

    /** The live notes at a place of the list: a tag's (across folders) or a folder's (null: the top level). */
    suspend fun liveIds(folderId: String?, tag: String?): List<String> = if (tag != null) notes.liveIdsTagged(tag) else notes.liveIdsIn(folderId)

    /** What a tag rename did: notes changed, and locked notes left as they were (they can't be read while locked). */
    data class TagRename(val changed: Int, val skippedLocked: Int)

    /**
     * Renames a tag everywhere: explicit tags and inline `#tags` in the text (not in code), nested
     * tags included. Renaming onto a tag that already exists merges the two.
     */
    suspend fun renameTag(old: String, new: String): TagRename {
        val o = old.trim().removePrefix("#"); val n = new.trim().removePrefix("#").replace(Regex("\\s+"), "-")
        if (o.isEmpty() || n.isEmpty() || o == n) return TagRename(0, 0)
        var changed = 0; var skipped = 0
        db.withTransaction {
            for (id in notes.idsWithTagOrNested(o)) {
                val note = getNote(id) ?: continue
                if (note.locked) { skipped++; continue }
                fun rename(t: String) = when {
                    t.equals(o, true) -> n
                    t.lowercase().startsWith(o.lowercase() + "/") -> n + t.substring(o.length)
                    else -> t
                }
                val tags = note.tags.map(::rename).distinctBy { it.lowercase() }
                val body = Markdown.renameInlineTag(note.body, o, n)
                if (tags != note.tags || body != note.body) { saveEdit(note.copy(tags = tags, body = body)); changed++ }
            }
        }
        return TagRename(changed, skipped)
    }

    /** How many notes carry a tag (or one nested under it). */
    suspend fun tagUseCount(tag: String): Int = notes.idsWithTagOrNested(tag.removePrefix("#")).size

    /** Puts every trashed note back; returns how many. */
    suspend fun restoreAll(): Int = db.withTransaction {
        val ids = notes.observeTrash().first().map { it.note.id }
        ids.forEach { restore(it) }
        ids.size
    }
    suspend fun deleteForever(id: String) {
        val title = notes.get(id)?.note?.title.orEmpty()
        notes.delete(id)
        activity.record(ActivityKind.DELETED, title, id)
    }
    suspend fun emptyTrash() {
        val n = notes.observeTrash().first().size
        notes.emptyTrash()
        if (n > 0) activity.record(ActivityKind.EMPTIED, if (n == 1) "1 note" else "$n notes")
    }

    suspend fun createFolder(name: String, parentId: String?, color: Int = 0): String {
        val id = newId()
        folders.upsert(FolderEntity(id, name.trim().ifBlank { "New folder" }, parentId, color, System.currentTimeMillis(), null))
        return id
    }

    suspend fun renameFolder(id: String, name: String) = folders.rename(id, name.trim())

    /** Deletes a folder; its notes and sub-folders move up to its parent. */
    suspend fun deleteFolder(id: String) {
        db.withTransaction {
            val folder = folders.get(id) ?: return@withTransaction
            db.openHelper.writableDatabase.execSQL(
                "UPDATE notes SET folderId = ? WHERE folderId = ?", arrayOf(folder.parentId, id),
            )
            db.openHelper.writableDatabase.execSQL(
                "UPDATE folders SET parentId = ? WHERE parentId = ?", arrayOf(folder.parentId, id),
            )
            folders.delete(id)
        }
    }

    /**
     * What deleting a folder did, so Undo can put it back: the folder as it was (name, colour, its
     * collection or manuscript plan) and the notes and subfolders that moved up to its parent.
     */
    data class FolderDeletion(val folder: FolderEntity, val noteIds: List<String>, val subfolderIds: List<String>)

    /** Deletes a folder as [deleteFolder] does, and returns what Undo needs (null if there was no such folder). */
    suspend fun deleteFolderUndoable(id: String): FolderDeletion? = db.withTransaction {
        val folder = folders.get(id) ?: return@withTransaction null
        val noteIds = notes.idsInFolder(id)
        val subIds = folders.allActive().filter { it.parentId == id }.map { it.id }
        deleteFolder(id)
        FolderDeletion(folder, noteIds, subIds)
    }

    /** Undo for [deleteFolderUndoable]: the folder comes back with its own id, and what it held moves back in. */
    suspend fun undoFolderDeletion(d: FolderDeletion) = db.withTransaction {
        folders.upsert(d.folder)
        d.noteIds.forEach { notes.setFolder(it, d.folder.id) }
        d.subfolderIds.forEach { folders.move(it, d.folder.id) }
    }

    /**
     * Moves folder [id] into [parentId] (null: the top level). Refused (false) when the move would
     * put a folder inside itself or one of its own subfolders, or a manuscript inside a manuscript.
     */
    suspend fun moveFolder(id: String, parentId: String?): Boolean = db.withTransaction {
        val all = folders.allActive()
        val folder = all.firstOrNull { it.id == id } ?: return@withTransaction false
        if (parentId != null && parentId in folderAndBelow(id, all)) return@withTransaction false
        if (parentId != null && ManuscriptJson.parse(folder.manuscript) != null) {
            // A book can't hold a book: not into a manuscript, nor into one of its chapters.
            val target = all.firstOrNull { it.id == parentId } ?: return@withTransaction false
            val above = all.firstOrNull { it.id == target.parentId }
            if (ManuscriptJson.parse(target.manuscript) != null || ManuscriptJson.parse(above?.manuscript) != null) return@withTransaction false
        }
        folders.move(id, parentId)
        true
    }

    /** Where each note is filed now (by id), so a move can be undone. Missing notes are left out. */
    suspend fun foldersOf(ids: List<String>): Map<String, String?> = ids.mapNotNull { id -> notes.get(id)?.note?.let { id to it.folderId } }.toMap()

    /** Each note back in the folder it had (Undo for a move). */
    suspend fun moveBack(previous: Map<String, String?>) = db.withTransaction { previous.forEach { (id, f) -> notes.setFolder(id, f) } }

    private fun folderAndBelow(root: String, all: List<FolderEntity>): Set<String> {
        val children = all.groupBy { it.parentId }
        val out = linkedSetOf(root)
        val queue = ArrayDeque(listOf(root))
        while (queue.isNotEmpty()) children[queue.removeFirst()]?.forEach { if (out.add(it.id)) queue.addLast(it.id) }
        return out
    }

    /**
     * Deletes trashed notes for good, as one entry in the activity list (Empty trash, after its Undo
     * has passed). Notes that were restored meanwhile are left alone.
     */
    suspend fun deleteTrashedForever(ids: Collection<String>) {
        var n = 0
        db.withTransaction {
            for (id in ids) {
                val row = notes.get(id)?.note ?: continue
                if (row.trashedAt == null) continue
                notes.delete(id); n++
            }
        }
        if (n > 0) activity.record(ActivityKind.EMPTIED, if (n == 1) "1 note" else "$n notes")
    }

    companion object {
        /** A snapshot's name, at most this long. */
        const val MAX_SNAPSHOT_NAME = 60

        /** Ten minutes: frequent enough to recover a lost paragraph, sparse enough that history stays readable. */
        const val VERSION_INTERVAL_MS = 10 * 60 * 1000L

        /** Per-note cap so history never bloats the database. */
        const val MAX_VERSIONS = 50

        /** Beyond this the map is a blur of dots on a phone; the most-linked notes are shown instead. */
        const val WEB_MAX_NODES = 2000

        /** Unlinked notes the Web keeps (newest first) for its ring of lonely notes; they don't count toward [WEB_MAX_NODES]. */
        const val WEB_MAX_LONELY = 300

        /** Rows per page: about three screens of the list, so scrolling rarely waits. */
        const val PAGE_SIZE = 40
    }
}

internal fun NoteWithTags.toModel() = Note(
    id = note.id,
    title = note.title,
    body = note.body,
    folderId = note.folderId,
    tags = tags.filter { !it.isInline }.map { it.tag },
    inlineTags = tags.filter { it.isInline }.map { it.tag },
    pinned = note.pinned,
    favorite = note.favorite,
    createdAt = note.createdAt,
    updatedAt = note.updatedAt,
    trashedAt = note.trashedAt,
    lockPayload = note.lockPayload,
    archivedAt = note.archivedAt,
)

private fun Note.toEntity(sourceId: String?, preview: String): NoteEntity {
    // A locked note shows none of its front matter either: its looks wait until it is opened.
    val looks = if (lockPayload != null) com.daffyderp.rhylotic.core.model.NoteLooks.Looks() else com.daffyderp.rhylotic.core.model.NoteLooks.read(body)
    return NoteEntity(
        id, title, if (lockPayload != null) "" else body, folderId, pinned, favorite, createdAt, updatedAt, trashedAt, sourceId,
        if (lockPayload != null) LOCKED_PREVIEW else preview, lockPayload,
        archivedAt = archivedAt, icon = looks.icon, color = looks.color, status = looks.status,
    )
}

private val ATT_REF = Regex("""att:[\w.-]+""")

/** What the list shows for a locked note: never any of its text. */
const val LOCKED_PREVIEW = "🔒 Locked"

internal fun NoteListRow.toSummary() = NoteSummary(
    id = id, title = title, preview = preview, folderId = folderId, pinned = pinned,
    createdAt = createdAt, updatedAt = updatedAt,
    tags = tagLine?.split(' ')?.filter { it.isNotEmpty() } ?: emptyList(),
    favorite = favorite, icon = icon, color = color, status = status, archived = archivedAt != null,
)

private fun FolderEntity.toModel() = Folder(id, name, parentId, color, createdAt, icon)

/** A rename whose links still point at [oldTitle]; [count] other notes would change. */
data class PendingRename(val noteId: String, val oldTitle: String, val newTitle: String, val count: Int)
