package com.daffyderp.rhylotic.feature.backup

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.daffyderp.rhylotic.core.data.BackupRepository
import com.daffyderp.rhylotic.core.data.backup.BackupArchive
import com.daffyderp.rhylotic.core.data.backup.BackupException
import com.daffyderp.rhylotic.core.data.backup.BackupSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date
import java.util.concurrent.TimeUnit

/** Implemented by the Application so the worker and screens can reach the one BackupManager. */
interface BackupManagerOwner {
    val backupManager: BackupManager
}

/**
 * Makes, keeps and restores backups. Every restore is preceded by a safety
 * backup of the current notes in app-private storage, which [undoRestore] uses.
 */
class BackupManager(
    private val context: Context,
    private val backups: BackupRepository,
    val prefs: BackupPrefs,
    private val secrets: SecretBox,
    private val appVersion: String,
    /** Opens the chosen folder; replaceable in tests with DocumentFile.fromFile. */
    private val folderOf: (String) -> DocumentFile? = { DocumentFile.fromTreeUri(context, Uri.parse(it)) },
) {
    private suspend fun password(): CharArray? =
        prefs.sealedPassword()?.let { secrets.open(it) }?.toCharArray()

    suspend fun setPassword(password: String?) {
        prefs.setSealedPassword(password?.takeIf { it.isNotEmpty() }?.let { secrets.seal(it) })
    }

    private suspend fun archive(now: Long): Pair<ByteArray, Boolean> = withContext(Dispatchers.IO) {
        val pw = password()
        val snapshot = backups.snapshot(appVersion, now)
        val files = snapshot.attachments.associate { it.id to backups.attachmentBytes(it.id) }
        BackupArchive.write(snapshot, pw) { files[it] } to (pw != null)
    }

    /**
     * Writes today's backup into the chosen folder (replacing an earlier one from
     * the same day) and keeps only the newest [KEEP]. Returns the file name.
     */
    suspend fun backupToFolder(now: Long = System.currentTimeMillis()): String {
        val uri = prefs.current().folderUri ?: throw BackupException("Choose a backup folder first.")
        val folder = folderOf(uri)?.takeIf { it.canWrite() }
            ?: throw BackupException("Rhylotic can't write to the backup folder any more. Choose it again in Settings.")
        val (bytes, sealed) = archive(now)
        val name = BackupArchive.fileName(Date(now), sealed)
        withContext(Dispatchers.IO) {
            folder.listFiles().filter { it.name == name }.forEach { it.delete() }
            val file = folder.createFile(if (sealed) "application/octet-stream" else "application/zip", name)
                ?: throw BackupException("Couldn't create a file in the backup folder.")
            context.contentResolver.openOutputStream(file.uri)?.use { it.write(bytes) }
                ?: throw BackupException("Couldn't write to the backup folder.")
            prune(folder, KEEP)
        }
        prefs.recordSuccess(now)
        backups.recordActivity(com.daffyderp.rhylotic.core.data.ActivityKind.BACKED_UP, name, now)
        return name
    }

    /** Writes one backup to a file the user picked (Back up now without a folder). */
    suspend fun backupToUri(uri: Uri, now: Long = System.currentTimeMillis()) {
        val (bytes, _) = archive(now)
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                ?: throw BackupException("Couldn't write the backup file.")
        }
        backups.recordActivity(com.daffyderp.rhylotic.core.data.ActivityKind.BACKED_UP, "to a file you chose", now)
        prefs.recordSuccess(now)
    }

    suspend fun suggestedFileName(now: Long = System.currentTimeMillis()): String =
        BackupArchive.fileName(Date(now), sealed = prefs.sealedPassword() != null)

    /** Reads a backup for the restore summary. Throws PasswordRequired/BackupException with user-facing text. */
    suspend fun inspect(uri: Uri, password: CharArray?): BackupSnapshot = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw BackupException("Couldn't open that file.")
        val (snapshot, files) = BackupArchive.readWithFiles(bytes, password)
        inspectedFiles = files
        snapshot
    }

    /** Attachment bytes from the last [inspect], used by [restore]. */
    private var inspectedFiles: Map<String, ByteArray> = emptyMap()

    /** Safety backup, then restore. The previous notes can be brought back with [undoRestore]. */
    suspend fun restore(snapshot: BackupSnapshot) {
        safetyBackup()
        backups.restore(snapshot, inspectedFiles)
        inspectedFiles = emptyMap()
    }

    suspend fun currentNoteCount(): Int = backups.activeNoteCount()

    fun canUndoRestore(): Boolean = latestSafety() != null

    /** Puts back the notes as they were just before the last restore. */
    suspend fun undoRestore() {
        val file = latestSafety() ?: throw BackupException("There is nothing to undo.")
        val (snapshot, files) = withContext(Dispatchers.IO) { BackupArchive.readWithFiles(file.readBytes()) }
        backups.restore(snapshot, files)
        withContext(Dispatchers.IO) { file.delete() }
    }

    internal suspend fun safetyBackup(now: Long = System.currentTimeMillis()): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "safety").apply { mkdirs() }
        val file = File(dir, "before-restore-$now.zip")
        val snapshot = backups.snapshot(appVersion, now)
        val files = snapshot.attachments.associate { it.id to backups.attachmentBytes(it.id) }
        file.writeBytes(BackupArchive.write(snapshot) { files[it] })
        dir.listFiles()?.sortedByDescending { it.name }?.drop(SAFETY_KEEP)?.forEach { it.delete() }
        file
    }

    private fun latestSafety(): File? =
        File(context.filesDir, "safety").listFiles()?.filter { it.name.startsWith("before-restore-") }?.maxByOrNull { it.name }

    /** Daily automatic backups via WorkManager; runs when the battery isn't low. */
    fun schedule(enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) { wm.cancelUniqueWork(WORK_NAME); return }
        val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    companion object {
        /** A week of daily backups. */
        const val KEEP = 7
        /** Safety copies are only for undoing recent restores. */
        const val SAFETY_KEEP = 3
        const val WORK_NAME = "rhylotic-daily-backup"
        private val OWN_FILE = Regex("""^Rhylotic backup \d{4}-\d{2}-\d{2}\.(zip|sealed)$""")

        /** Deletes Rhylotic's own dated backups beyond the newest [keep]; other files in the folder are never touched. */
        internal fun prune(folder: DocumentFile, keep: Int) {
            folder.listFiles()
                .filter { it.isFile && it.name?.let(OWN_FILE::matches) == true }
                .sortedByDescending { it.name }
                .drop(keep)
                .forEach { it.delete() }
        }
    }
}
