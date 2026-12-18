package com.daffyderp.rhylotic.core.data

import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import org.junit.After
import org.junit.Before

/** Repository over a real in-memory Room database (Robolectric). */
abstract class RepoTestBase {
    protected lateinit var db: RhyloticDatabase
    protected lateinit var repo: NotesRepository

    @Before fun openDb() {
        db = RhyloticDatabase.inMemory(ApplicationProvider.getApplicationContext())
        repo = NotesRepository(db)
    }

    @After fun closeDb() = db.close()
}
