package com.daffyderp.rhylotic.core.data

import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.data.backup.BackupArchive
import com.daffyderp.rhylotic.core.database.AttachmentFiles
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AttachmentBackupTest : RepoTestBase() {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test fun attachmentsTravelThroughABackupAndRestore() = runBlocking {
        AttachmentFiles.dir(context).deleteRecursively()
        val files = AttachmentRepository(context, db)
        val backups = BackupRepository(db, repo, files)
        val png = ByteArray(2_000) { (it % 251).toByte() }
        files.put("att-1", "cover.png", "image/png", 7, png, sourceId = "libraries2:att-1")
        repo.createNote(title = "With picture", body = "![Cover](att:att-1)")

        val snapshot = backups.snapshot(now = 1)
        val zip = BackupArchive.write(snapshot, "a long password".toCharArray()) { id -> runBlocking { files.bytes(id) } }

        // Lose everything, then restore.
        files.put("other", "x.txt", "text/plain", 1, byteArrayOf(1))
        val (read, readFiles) = BackupArchive.readWithFiles(zip, "a long password".toCharArray())
        backups.restore(read, readFiles)

        assertArrayEquals(png, files.bytes("att-1"))
        assertEquals("cover.png", files.get("att-1")!!.name)
        assertNull("attachments not in the backup are removed by a restore", files.get("other"))
        assertEquals(snapshot, backups.snapshot(now = 1))
    }
}
