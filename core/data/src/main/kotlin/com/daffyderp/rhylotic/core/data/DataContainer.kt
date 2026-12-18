package com.daffyderp.rhylotic.core.data

import android.content.Context
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import com.daffyderp.rhylotic.core.datastore.SettingsStore

/** Hand-rolled dependency container; one per process, created by the Application. */
class DataContainer(context: Context) {
    private val database = RhyloticDatabase.create(context.applicationContext)
    val notes = NotesRepository(database)
    val settings = SettingsRepository(SettingsStore(context.applicationContext))
}

/** Implemented by the Application so feature modules can reach the container without a DI framework. */
interface DataContainerOwner {
    val data: DataContainer
}
