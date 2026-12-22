package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.model.NoteLooks
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Icons, colours and status from front matter; favourites; the archive; named snapshots; smart folders. */
@RunWith(RobolectricTestRunner::class)
class DepthRepositoryTest : RepoTestBase() {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun looksAndStatusComeFromTheFrontMatterAndReachTheList() = runBlocking {
        val id = repo.createNote(title = "Harbour", body = "---\nicon: sprout\ncolor: Sage\nstatus: draft\n---\nThe tide came in.")
        val row = repo.recentRows(5).first().single { it.id == id }
        assertEquals("sprout", row.icon)
        assertEquals("sage", row.color)
        // Built-in labels are tidied to their own spelling.
        assertEquals("Draft", row.status)
        // Unknown icons and colours are not taken (only the curated ones show).
        val odd = repo.createNote(title = "Odd", body = "---\nicon: dragon\ncolor: chartreuse\nstatus: Waiting on Sam\n---\nx")
        val r2 = repo.recentRows(5).first().single { it.id == odd }
        assertNull(r2.icon); assertNull(r2.color); assertEquals("Waiting on Sam", r2.status)
        // Taking the line out takes the look away on the next save.
        val n = repo.getNote(id)!!
        repo.saveEdit(n.copy(body = NoteLooks.setIcon(n.body, null)))
        assertNull(repo.recentRows(5).first().single { it.id == id }.icon)
    }

    @Test fun archivedNotesLeaveListsAndSearchButStayFindable() = runBlocking {
        val keep = repo.createNote(title = "Ferry times", body = "the ferry leaves at noon")
        val gone = repo.createNote(title = "Old ferry", body = "the ferry of last year")
        repo.archive(listOf(gone))
        assertEquals(listOf(keep), repo.rankedSearchIds("ferry"))
        assertFalse(repo.recentRows(10).first().any { it.id == gone })
        assertEquals(listOf(gone), repo.rankedSearchIds("is:archived"))
        assertEquals(listOf(gone), repo.rankedSearchIds("ferry is:archived"))
        assertEquals(1, repo.archivedCount.first())
        // Saving it (an edit while archived) keeps it archived.
        repo.saveEdit(repo.getNote(gone)!!.copy(body = "the ferry of last year, edited"))
        assertTrue(repo.getNote(gone)!!.archived)
        repo.unarchive(listOf(gone))
        assertEquals(setOf(keep, gone), repo.rankedSearchIds("ferry").toSet())
        assertEquals(0, repo.archivedCount.first())
    }

    @Test fun anEditFromAnOlderCopyKeepsTheStarAndTheArchive() = runBlocking {
        val id = repo.createNote(title = "Moorings", body = "first")
        val stale = repo.getNote(id)!!
        // Starred and archived from the list while the note is open in the editor (a wide screen)…
        repo.setFavorite(id, true); repo.archive(listOf(id), now = 5); repo.setPinned(id, true)
        // …then the editor saves its older copy.
        repo.saveEdit(stale.copy(body = "first, then more"))
        val n = repo.getNote(id)!!
        assertEquals("first, then more", n.body)
        assertTrue(n.favorite); assertEquals(5L, n.archivedAt); assertTrue(n.pinned)
    }

    @Test fun favouritesAndStatusAreSearchOperators() = runBlocking {
        val a = repo.createNote(title = "Chapter one", body = "---\nstatus: Revising\n---\nwords")
        val b = repo.createNote(title = "Chapter two", body = "---\nstatus: done\n---\nwords")
        repo.createNote(title = "Chapter three", body = "words")
        repo.setFavorite(b, true)
        assertEquals(listOf(b), repo.rankedSearchIds("is:favorite"))
        assertEquals(listOf(a), repo.rankedSearchIds("status:revising"))
        assertEquals(listOf(b), repo.rankedSearchIds("words status:Done"))
        assertEquals(1, repo.favoriteCount.first())
        assertEquals(setOf("Revising", "Done"), repo.statusCounts.first().map { it.tag }.toSet())
    }

    @Test fun namedSnapshotsAreNeverPruned() = runBlocking {
        val id = repo.createNote(title = "Draft", body = "first words", now = 0)
        val named = repo.snapshot(id, "  before the big   rewrite ", now = 1)!!
        // Far more automatic versions than are kept.
        for (i in 1..(NotesRepository.MAX_VERSIONS + 10)) {
            repo.saveEdit(repo.getNote(id)!!.copy(body = "version $i"), now = i * NotesRepository.VERSION_INTERVAL_MS + 10)
        }
        val versions = repo.versions(id).first()
        assertEquals(NotesRepository.MAX_VERSIONS + 1, versions.size)
        val kept = versions.single { it.id == named }
        assertEquals("before the big rewrite", kept.name)
        assertEquals("first words", kept.body)
        // Naming an automatic one keeps it too; un-naming lets it go with the rest.
        val oldest = versions.filter { it.name == null }.minBy { it.savedAt }
        repo.nameVersion(oldest.id, "the opening")
        repo.saveEdit(repo.getNote(id)!!.copy(body = "one more"), now = 1_000 * NotesRepository.VERSION_INTERVAL_MS)
        assertTrue(repo.versions(id).first().any { it.id == oldest.id && it.name == "the opening" })
        // A locked or missing note has nothing to snapshot.
        assertNull(repo.snapshot("nope", "x"))
        assertNull(repo.snapshot(id, "   "))
    }

    @Test fun backupsCarryTheArchiveFolderLooksAndSnapshotNames() = runBlocking {
        val folder = repo.createFolder("Letters", null)
        repo.setFolderLook(folder, "quill", 3)
        val id = repo.createNote(folderId = folder, title = "To Sam", body = "---\ncolor: rose\n---\nDear Sam")
        repo.archive(listOf(id), now = 42)
        repo.snapshot(id, "first draft", now = 7)
        val backups = BackupRepository(db, repo)
        val snap = com.daffyderp.rhylotic.core.data.backup.BackupJson.decode(com.daffyderp.rhylotic.core.data.backup.BackupJson.encode(backups.snapshot()))
        backups.restore(snap)
        val f = repo.folderList.first().single { it.id == folder }
        assertEquals("quill", f.icon); assertEquals(3, f.color)
        assertEquals(42L, repo.getNote(id)!!.archivedAt)
        assertEquals("first draft", repo.versions(id).first().single().name)
        assertEquals("rose", db.notes().rowsByIds(listOf(id)).single().color)
    }

    @Test fun smartFolderRulesWriteASearchAndReadBack() {
        val rule = SmartRule(words = "ferry", tags = listOf("travel", "#sea notes"), statuses = listOf("Draft", "On hold"), withinDays = 7, favoritesOnly = true)
        val q = rule.query()
        assertEquals("ferry #travel #sea-notes status:Draft status:\"On hold\" after:7d is:favorite", q)
        val back = SmartRule.of(q)
        assertEquals("ferry", back.words)
        assertEquals(listOf("travel", "sea-notes"), back.tags)
        assertEquals(listOf("Draft", "On hold"), back.statuses)
        assertEquals(7, back.withinDays)
        assertTrue(back.favoritesOnly)
        val range = SmartRule.of("after:2026-01-01 before:2026-02-01")
        assertEquals("2026-01-01", range.after); assertEquals("2026-02-01", range.before); assertNull(range.withinDays)
    }

    /** Editing a smart folder made from a search once dropped every part the editor has no control for. */
    @Test fun editingASmartFolderKeepsWhatItsEditorCannotShow() {
        val q = "ferry -storm -#work has:task has:image is:pinned is:locked in:\"Sea notes\" title:tide no:tags no:links"
        val back = SearchOperators.parse(SmartRule.of(q).query()); val was = SearchOperators.parse(q)
        assertEquals(was.copy(operators = emptyList()), back.copy(operators = emptyList()))
        assertTrue(SmartRule.of(q).untagged && SmartRule.of(q).unlinked)
    }

    @Test fun notesWithoutTagsOrLinks() = runBlocking {
        val lone = repo.createNote(title = "Lone", body = "plain")
        val tagged = repo.createNote(title = "Tagged", body = "x #sea")
        val from = repo.createNote(title = "From", body = "see [[To]]")
        val to = repo.createNote(title = "To", body = "plain")
        assertEquals(setOf(lone, from, to), repo.rankedSearchIds("no:tags").toSet())
        assertEquals(setOf(lone, tagged), repo.rankedSearchIds("no:links").toSet())
        assertEquals(listOf(lone), repo.rankedSearchIds("no:tags no:links"))
        assertEquals("a link's end is free again once the note is in the trash", true, run { repo.trash(from); to in repo.rankedSearchIds("no:links") })
    }

    @Test fun aSmartFolderFindsWhatItsRuleSays() = runBlocking {
        val now = System.currentTimeMillis()
        val recent = repo.createNote(title = "Ferry plan", body = "---\nstatus: Draft\n---\n#travel by ferry", now = now)
        repo.createNote(title = "Old ferry plan", body = "---\nstatus: Draft\n---\n#travel by ferry", now = now - 30L * 86_400_000)
        repo.createNote(title = "Ferry idea", body = "---\nstatus: Idea\n---\n#travel by ferry", now = now)
        val q = SmartRule(words = "ferry", tags = listOf("travel"), statuses = listOf("Draft"), withinDays = 7).query()
        assertEquals(listOf(recent), repo.rankedSearchIds(q))
    }

    @Test fun smartFoldersAreKeptInTheirOwnFile() = runBlocking {
        val file = java.io.File(tmp.root, "smart.json")
        val store = SmartFolderStore(file)
        assertEquals("s1", store.save(SmartFolder("s1", "Drafts this week", "status:Draft after:7d", icon = "quill", color = "sky")))
        assertNull(store.save(SmartFolder("s2", " ", "x")))
        store.save(SmartFolder("s1", "Drafts", "status:Draft"))
        val again = SmartFolderStore(file)
        assertEquals(listOf(SmartFolder("s1", "Drafts", "status:Draft")), again.folders.value)
        again.delete("s1")
        assertTrue(SmartFolderStore(file).folders.value.isEmpty())
    }
}
