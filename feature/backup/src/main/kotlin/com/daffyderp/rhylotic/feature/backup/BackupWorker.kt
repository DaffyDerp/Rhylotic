package com.daffyderp.rhylotic.feature.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/** The daily automatic backup. Failures are recorded for Settings and retried with WorkManager's backoff. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val manager = (applicationContext as? BackupManagerOwner)?.backupManager ?: return Result.failure()
        if (!manager.prefs.current().autoDaily) return Result.success()
        return try {
            manager.backupToFolder()
            Result.success()
        } catch (e: Exception) {
            manager.prefs.recordError(e.message ?: "The automatic backup failed.")
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private companion object { const val MAX_ATTEMPTS = 3 }
}
