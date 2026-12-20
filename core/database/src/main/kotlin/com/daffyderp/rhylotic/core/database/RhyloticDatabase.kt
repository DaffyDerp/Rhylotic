package com.daffyderp.rhylotic.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        NoteEntity::class,
        NoteFtsEntity::class,
        FolderEntity::class,
        NoteTagEntity::class,
        NoteLinkEntity::class,
        NoteVersionEntity::class,
        AttachmentEntity::class,
        PendingRenameEntity::class,
        ActivityEntity::class,
        CommentEntity::class,
    ],
    version = 10,
    exportSchema = true,
)
abstract class RhyloticDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun folders(): FolderDao
    abstract fun attachments(): AttachmentDao
    abstract fun pendingRenames(): PendingRenameDao
    abstract fun activity(): ActivityDao
    abstract fun comments(): CommentDao

    companion object {
        fun create(context: Context): RhyloticDatabase =
            Room.databaseBuilder(context, RhyloticDatabase::class.java, "rhylotic.db")
                .addMigrations(*Migrations.ALL)
                .build()

        /** For tests: an in-memory database, optionally running all queries on [executor] (e.g. a test dispatcher). */
        fun inMemory(context: Context, executor: java.util.concurrent.Executor? = null): RhyloticDatabase =
            Room.inMemoryDatabaseBuilder(context, RhyloticDatabase::class.java)
                .allowMainThreadQueries()
                .apply { if (executor != null) { setQueryExecutor(executor); setTransactionExecutor(executor) } }
                .build()
    }
}
