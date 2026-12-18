package com.daffyderp.rhylotic

import android.app.Application
import com.daffyderp.rhylotic.core.data.DataContainer
import com.daffyderp.rhylotic.core.data.DataContainerOwner
import com.daffyderp.rhylotic.feature.backup.BackupManager
import com.daffyderp.rhylotic.feature.backup.BackupManagerOwner
import com.daffyderp.rhylotic.feature.backup.BackupPrefs
import com.daffyderp.rhylotic.feature.backup.KeystoreSecretBox

class RhyloticApplication : Application(), DataContainerOwner, BackupManagerOwner {
    /** Pending renames are checked once per process start, not on every activity recreation. */
    private var pendingRenamesChecked = false
    fun claimPendingRenameCheck(): Boolean = !pendingRenamesChecked.also { pendingRenamesChecked = true }

    override val data: DataContainer by lazy { DataContainer(this) }
    override val backupManager: BackupManager by lazy {
        BackupManager(this, data.backups, BackupPrefs(this), KeystoreSecretBox(), BuildConfig.VERSION_NAME)
    }
}
