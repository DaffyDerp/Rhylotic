package com.daffyderp.rhylotic.feature.backup

import android.app.Application
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.daffyderp.rhylotic.core.data.BackupRepository
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.data.backup.BackupArchive
import com.daffyderp.rhylotic.core.data.backup.PasswordRequired
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

/** Plain reversible stand-in for the Keystore (Robolectric has no AndroidKeyStore). */
class FakeSecretBox : SecretBox {
    override fun seal(plain: String) = "sealed:" + plain.reversed()
    override fun open(sealed: String) = sealed.removePrefix("sealed:").reversed()
}

/** Test application that provides the BackupManager to the worker. */
class TestBackupApp : Application(), BackupManagerOwner {
    lateinit var manager: BackupManager
    override val backupManager: BackupManager get() = manager
}

@RunWith(RobolectricTestRunner::class)
@Config(application = TestBackupApp::class)
class BackupManagerTest {
    private lateinit var db: RhyloticDatabase
    private lateinit var notes: NotesRepository
    private lateinit var manager: BackupManager
    private lateinit var folder: File
    private val app get() = ApplicationProvider.getApplicationContext<TestBackupApp>()
    private val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    @Before fun setUp() = runBlocking {
        db = RhyloticDatabase.inMemory(app)
        notes = NotesRepository(db)
        folder = File(app.cacheDir, "chosen-folder").apply { deleteRecursively(); mkdirs() }
        manager = BackupManager(app, BackupRepository(db, notes), BackupPrefs(app), FakeSecretBox(), "test",
            folderOf = { DocumentFile.fromFile(folder) })
        app.manager = manager
        // DataStore is a per-process singleton: reset what earlier tests may have set.
        manager.setPassword(null)
        manager.prefs.setAutoDaily(false)
        manager.prefs.setFolder("file://test-folder", "Backups")
        notes.createNote(title = "Moss", body = "on the north wall")
        Unit
    }

    @After fun tearDown() { db.close(); folder.deleteRecursively() }

    private fun at(date: String) = day.parse(date)!!.time + 12 * 3_600_000L

    @Test fun backupToFolderWritesTodaysReadableFile() = runBlocking {
        val name = manager.backupToFolder(now = at("2026-12-18"))
        assertEquals("Rhylotic backup 2026-12-18.zip", name)
        val snapshot = BackupArchive.read(File(folder, name).readBytes())
        assertEquals(listOf("Moss"), snapshot.notes.map { it.title })
        assertNotNull(manager.prefs.current().lastBackupAt)
    }

    @Test fun keepsTheNewestSevenAndNeverTouchesOtherFiles() = runBlocking {
        File(folder, "my holiday photo.jpg").writeText("not ours")
        for (d in 1..10) manager.backupToFolder(now = at("2026-12-%02d".format(d)))
        manager.backupToFolder(now = at("2026-12-10")) // same day again replaces, doesn't add
        val names = folder.list()!!.sorted()
        assertEquals((4..10).map { "Rhylotic backup 2026-12-%02d.zip".format(it) } + "my holiday photo.jpg", names)
    }

    @Test fun passwordMakesSealedBackups() = runBlocking {
        manager.setPassword("long enough pw")
        val name = manager.backupToFolder(now = at("2026-12-18"))
        assertEquals("Rhylotic backup 2026-12-18.sealed", name)
        val bytes = File(folder, name).readBytes()
        assertThrows(PasswordRequired::class.java) { BackupArchive.read(bytes) }
        assertEquals(1, BackupArchive.read(bytes, "long enough pw".toCharArray()).notes.size)
        assertTrue("password is never stored in plain text", manager.prefs.sealedPassword() != "long enough pw")
    }

    @Test fun restoreMakesASafetyCopyAndUndoBringsNotesBack() = runBlocking {
        val backup = BackupArchive.read(File(folder, manager.backupToFolder()).readBytes())
        notes.createNote(title = "Written after the backup", body = "keep me")
        manager.restore(backup)
        assertEquals(listOf("Moss"), notes.activeNotes.first().map { it.title })
        assertTrue(manager.canUndoRestore())
        manager.undoRestore()
        assertEquals(setOf("Moss", "Written after the backup"), notes.activeNotes.first().map { it.title }.toSet())
    }

    @Test fun dailyWorkerBacksUpWhenEnabledAndRecordsErrors() = runBlocking {
        manager.prefs.setAutoDaily(true)
        val worker = TestListenableWorkerBuilder<BackupWorker>(app).build()
        assertTrue(worker.doWork() is ListenableWorker.Result.Success)
        assertEquals(1, folder.list()!!.count { it.startsWith("Rhylotic backup") })

        folder.deleteRecursively() // folder gone (e.g. SD card removed)
        val failed = TestListenableWorkerBuilder<BackupWorker>(app).build().doWork()
        assertTrue(failed is ListenableWorker.Result.Retry)
        assertNotNull(manager.prefs.current().lastError)
    }
}
