package com.daffyderp.rhylotic.feature.notes

import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

/** Real Room (in memory) driven by a test dispatcher, so autosave delays run on virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class EditorTestBase {
    protected val dispatcher: TestDispatcher = StandardTestDispatcher()
    protected lateinit var db: RhyloticDatabase
    protected lateinit var repo: NotesRepository
    /** Stands in for DataContainer.appScope; independent of any ViewModel. */
    protected val appScope = CoroutineScope(SupervisorJob() + dispatcher)

    @Before fun setUpDb() {
        Dispatchers.setMain(dispatcher)
        db = RhyloticDatabase.inMemory(ApplicationProvider.getApplicationContext(), dispatcher.asExecutor())
        repo = NotesRepository(db)
    }

    @After fun tearDownDb() {
        appScope.cancel()
        db.close()
        Dispatchers.resetMain()
    }
}
