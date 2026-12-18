package com.daffyderp.rhylotic.feature.backup

import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.data.BackupRepository
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = TestBackupApp::class)
class RestoreControllerTest {
    private lateinit var db: RhyloticDatabase
    private lateinit var notes: NotesRepository
    private lateinit var manager: BackupManager
    private lateinit var folder: File
    private val app get() = ApplicationProvider.getApplicationContext<TestBackupApp>()

    @Before fun setUp() = runBlocking {
        db = RhyloticDatabase.inMemory(app)
        notes = NotesRepository(db)
        folder = File(app.cacheDir, "restore-folder").apply { deleteRecursively(); mkdirs() }
        manager = BackupManager(app, BackupRepository(db, notes), BackupPrefs(app), FakeSecretBox(), "test",
            folderOf = { DocumentFile.fromFile(folder) })
        // DataStore is a per-process singleton: reset what earlier tests may have set.
        manager.setPassword(null)
        manager.prefs.setAutoDaily(false)
        manager.prefs.setFolder("file://x", "x")
        notes.createNote(title = "In the backup", body = "one")
        Unit
    }

    @After fun tearDown() { db.close(); folder.deleteRecursively() }

    /** Waits until the controller leaves the transient Reading/Restoring steps. */
    private suspend fun RestoreController.settled(): RestoreStep = withTimeout(10_000) {
        step.first { it != RestoreStep.Reading && it != RestoreStep.Restoring }
    }

    @Test fun pickSummaryConfirmThenUndo() = runBlocking {
        val uri = Uri.fromFile(File(folder, manager.backupToFolder()))
        notes.createNote(title = "Written later", body = "two")
        val c = RestoreController(manager, CoroutineScope(Dispatchers.Default))

        c.picked(uri)
        val summary = c.settled() as RestoreStep.Summary
        assertEquals(1, summary.snapshot.activeNoteCount)
        assertEquals(2, summary.currentNotes)

        c.confirm()
        assertEquals(RestoreStep.Restored(notes = 1, canUndo = true), c.settled())
        assertEquals(listOf("In the backup"), notes.activeNotes.first().map { it.title })

        c.undo()
        assertEquals(RestoreStep.Undone, c.settled())
        assertEquals(setOf("In the backup", "Written later"), notes.activeNotes.first().map { it.title }.toSet())
    }

    @Test fun passwordIsAskedForAndAWrongOneSaysSo() = runBlocking {
        manager.setPassword("a long password")
        val uri = Uri.fromFile(File(folder, manager.backupToFolder()))
        val c = RestoreController(manager, CoroutineScope(Dispatchers.Default))

        c.picked(uri)
        assertEquals(RestoreStep.NeedsPassword(uri), c.settled())
        c.password(uri, "wrong".toCharArray())
        val retry = c.settled() as RestoreStep.NeedsPassword
        assertEquals("That password doesn't open this backup.", retry.error)
        c.password(uri, "a long password".toCharArray())
        assertTrue(c.settled() is RestoreStep.Summary)
    }

    @Test fun notABackupFailsWithAMessage() = runBlocking {
        val junk = File(folder, "photo.jpg").apply { writeText("not a zip") }
        val c = RestoreController(manager, CoroutineScope(Dispatchers.Default))
        c.picked(Uri.fromFile(junk))
        val failed = c.settled() as RestoreStep.Failed
        assertTrue(failed.message.isNotBlank())
    }
}
