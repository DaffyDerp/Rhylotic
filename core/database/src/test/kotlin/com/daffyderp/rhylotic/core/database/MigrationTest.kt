package com.daffyderp.rhylotic.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RhyloticDatabase::class.java)

    @Test fun v1ToV2RecomputesTagsFromBodies() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO notes (id, title, body, folderId, pinned, favorite, createdAt, updatedAt, trashedAt, sourceId) " +
                    "VALUES ('n1', 'T', 'now about #garden', NULL, 0, 0, 1, 1, NULL, NULL)",
            )
            // Stale tags v1 kept forever: one no longer in the text, one half-typed.
            db.execSQL("INSERT INTO note_tags (noteId, tag) VALUES ('n1', 'oldtopic'), ('n1', 'gar'), ('n1', 'garden')")
        }
        helper.runMigrationsAndValidate(DB, 2, true, *Migrations.ALL).use { db ->
            db.query("SELECT tag, isInline FROM note_tags WHERE noteId = 'n1'").use { c ->
                val rows = buildList { while (c.moveToNext()) add(c.getString(0) to c.getInt(1)) }
                assertEquals(listOf("garden" to 1), rows)
            }
        }
    }

    private companion object { const val DB = "migration-test" }
}

@RunWith(RobolectricTestRunner::class)
class Migration2to3Test {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RhyloticDatabase::class.java)

    @Test fun v2ToV3BackfillsPreviews() {
        helper.createDatabase("m23", 2).use { db ->
            db.execSQL(
                "INSERT INTO notes (id, title, body, folderId, pinned, favorite, createdAt, updatedAt, trashedAt, sourceId) " +
                    "VALUES ('n1', 'Bed', '# Bed\nMoved the **foxgloves**.', NULL, 0, 0, 1, 1, NULL, NULL)",
            )
        }
        helper.runMigrationsAndValidate("m23", 3, true, *Migrations.ALL).use { db ->
            db.query("SELECT preview FROM notes WHERE id = 'n1'").use { c ->
                c.moveToFirst()
                assertEquals("Moved the foxgloves.", c.getString(0))
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
class Migration3to4Test {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RhyloticDatabase::class.java)

    @Test fun v3ToV4AddsAttachmentsAndKeepsNotes() {
        helper.createDatabase("m34", 3).use { db ->
            db.execSQL(
                "INSERT INTO notes (id, title, body, folderId, pinned, favorite, createdAt, updatedAt, trashedAt, sourceId, preview) " +
                    "VALUES ('n1', 'Kept', 'body', NULL, 0, 0, 1, 1, NULL, NULL, 'body')",
            )
        }
        helper.runMigrationsAndValidate("m34", 4, true, *Migrations.ALL).use { db ->
            db.query("SELECT COUNT(*) FROM notes").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
            db.execSQL("INSERT INTO attachments (id, name, mime, size, createdAt, sourceId) VALUES ('a', 'x.png', 'image/png', 3, 1, NULL)")
        }
    }
}

@RunWith(RobolectricTestRunner::class)
class Migration4to5Test {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RhyloticDatabase::class.java)

    @Test fun v4ToV5AddsPendingRenames() {
        helper.createDatabase("m45", 4).close()
        helper.runMigrationsAndValidate("m45", 5, true, *Migrations.ALL).close()
    }
}
