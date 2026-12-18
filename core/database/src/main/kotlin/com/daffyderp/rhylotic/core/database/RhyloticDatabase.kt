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
    ],
    version = 1,
    exportSchema = true,
)
abstract class RhyloticDatabase : RoomDatabase() {
    abstract fun notes(): NoteDao
    abstract fun folders(): FolderDao

    companion object {
        fun create(context: Context): RhyloticDatabase =
            Room.databaseBuilder(context, RhyloticDatabase::class.java, "rhylotic.db").build()
    }
}
