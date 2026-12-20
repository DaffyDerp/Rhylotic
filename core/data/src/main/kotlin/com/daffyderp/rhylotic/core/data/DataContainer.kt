package com.daffyderp.rhylotic.core.data

import android.content.Context
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.datastore.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Hand-rolled dependency container; one per process, created by the Application. */
class DataContainer(context: Context) {
    private val database = RhyloticDatabase.create(context.applicationContext)
    val notes = NotesRepository(database)
    val templates = TemplatesRepository(database, notes)
    val collections = CollectionsRepository(database, notes)
    val manuscripts = ManuscriptsRepository(database, notes)
    val tasks = TasksRepository(database, notes)
    val attachments = AttachmentRepository(context.applicationContext, database)
    val vaultStore = VaultStore(java.io.File(context.applicationContext.filesDir, "vault.json"))
    val locks = LockRepository(database, notes, vaultStore)
    val storage = StorageRepository(context.applicationContext, database, attachments, locks)
    val backups = BackupRepository(database, notes, attachments, vaultStore)
    val capture = CaptureRepository(notes, attachments, tasks)
    val libraries2 = com.daffyderp.rhylotic.core.data.importer.Libraries2Importer(database, notes, attachments)
    /** Folders of Markdown files and Obsidian vaults, zipped. */
    val markdownImport = com.daffyderp.rhylotic.core.data.importer.MarkdownVaultImporter(database, notes, attachments)
    val settings = SettingsRepository(SettingsStore(context.applicationContext))
    val comments = CommentsRepository(database)
    /** The notes list's sort and view, per folder. */
    val folderViews = com.daffyderp.rhylotic.core.datastore.FolderViewStore(context.applicationContext)
    /** Searches kept as places (the home's Smart folders). */
    val smartFolders = SmartFolderStore(java.io.File(context.applicationContext.filesDir, "smart-folders.json"))

    /**
     * Lives as long as the process. Final saves run here so they finish even
     * after the screen (and its ViewModel scope) is gone. Main.immediate keeps
     * editor state single-threaded; database work suspends onto Room's threads.
     */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
}

/** Implemented by the Application so feature modules can reach the container without a DI framework. */
interface DataContainerOwner {
    val data: DataContainer
}
