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

@RunWith(RobolectricTestRunner::class)
class Migration5to6Test {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RhyloticDatabase::class.java)

    @Test fun v5ToV6AddsCollectionsAndKeepsFolders() {
        helper.createDatabase("m56", 5).use { db ->
            db.execSQL("INSERT INTO folders (id, name, parentId, color, createdAt, trashedAt) VALUES ('f1', 'Books', NULL, 0, 1, NULL)")
        }
        helper.runMigrationsAndValidate("m56", 6, true, *Migrations.ALL).use { db ->
            db.query("SELECT name, collection FROM folders").use { c -> c.moveToFirst(); assertEquals("Books", c.getString(0)); assertEquals(true, c.isNull(1)) }
            db.execSQL("UPDATE folders SET collection = '{}' WHERE id = 'f1'")
        }
    }
}

@RunWith(RobolectricTestRunner::class)
class Migration6to7Test {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RhyloticDatabase::class.java)

    @Test fun v6ToV7AddsTheActivityLog() {
        helper.createDatabase("m67", 6).use { db -> db.execSQL("INSERT INTO folders (id, name, parentId, color, createdAt, trashedAt, collection) VALUES ('f1', 'Kept', NULL, 0, 1, NULL, NULL)") }
        helper.runMigrationsAndValidate("m67", 7, true, *Migrations.ALL).use { db ->
            db.execSQL("INSERT INTO activity_log (at, kind, noteId, title, detail) VALUES (1, 'created', 'n1', 'A', NULL)")
            db.query("SELECT COUNT(*) FROM folders").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
class Migration7to8Test {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RhyloticDatabase::class.java)

    @Test fun v7ToV8AddsLockPayload() {
        helper.createDatabase("m78", 7).use { db ->
            db.execSQL("INSERT INTO notes (id, title, body, folderId, pinned, favorite, createdAt, updatedAt, trashedAt, sourceId, preview) VALUES ('n1', 'Kept', 'body', NULL, 0, 0, 1, 1, NULL, NULL, 'body')")
        }
        helper.runMigrationsAndValidate("m78", 8, true, *Migrations.ALL).use { db ->
            db.query("SELECT body, lockPayload FROM notes").use { c -> c.moveToFirst(); assertEquals("body", c.getString(0)); assertEquals(true, c.isNull(1)) }
        }
    }

    @Test fun v8ToV9AddsCommentsAndTheyGoWithTheirNote() {
        helper.createDatabase("m89", 8).use { db ->
            db.execSQL("INSERT INTO notes (id, title, body, folderId, pinned, favorite, createdAt, updatedAt, trashedAt, sourceId, preview, lockPayload) VALUES ('n1', 'Kept', 'the quiet field', NULL, 0, 0, 1, 1, NULL, NULL, 'the quiet field', NULL)")
        }
        helper.runMigrationsAndValidate("m89", 9, true, *Migrations.ALL).use { db ->
            db.query("SELECT body FROM notes").use { c -> c.moveToFirst(); assertEquals("the quiet field", c.getString(0)) }
            db.execSQL("PRAGMA foreign_keys = ON")
            db.execSQL("INSERT INTO note_comments (noteId, quote, start, body, createdAt, resolvedAt) VALUES ('n1', 'quiet field', 4, 'Name the field?', 2, NULL)")
            db.query("SELECT COUNT(*) FROM note_comments").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }
            db.execSQL("DELETE FROM notes WHERE id = 'n1'")
            db.query("SELECT COUNT(*) FROM note_comments").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        }
    }

    @Test fun v9ToV10AddsManuscriptPlansAndKeepsFolders() {
        helper.createDatabase("m910", 9).use { db ->
            db.execSQL("INSERT INTO folders (id, name, parentId, color, createdAt, trashedAt, collection) VALUES ('f1', 'The Crossing', NULL, 0, 1, NULL, NULL)")
        }
        helper.runMigrationsAndValidate("m910", 10, true, *Migrations.ALL).use { db ->
            db.query("SELECT name, manuscript FROM folders").use { c -> c.moveToFirst(); assertEquals("The Crossing", c.getString(0)); assertEquals(true, c.isNull(1)) }
            db.execSQL("UPDATE folders SET manuscript = '{\"order\":[]}' WHERE id = 'f1'")
            db.query("SELECT manuscript FROM folders").use { c -> c.moveToFirst(); assertEquals("{\"order\":[]}", c.getString(0)) }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
class Migration10to11Test {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), RhyloticDatabase::class.java)

    @Test fun v10ToV11ReadsLooksFromFrontMatterAndKeepsEverything() {
        helper.createDatabase("m1011", 10).use { db ->
            db.execSQL("INSERT INTO notes (id, title, body, folderId, pinned, favorite, createdAt, updatedAt, trashedAt, sourceId, preview, lockPayload) VALUES ('n1', 'Harbour', '---\nicon: sprout\ncolor: sage\nstatus: draft\n---\nThe tide.', NULL, 0, 1, 1, 1, NULL, NULL, 'The tide.', NULL)")
            db.execSQL("INSERT INTO notes (id, title, body, folderId, pinned, favorite, createdAt, updatedAt, trashedAt, sourceId, preview, lockPayload) VALUES ('n2', 'Plain', 'no front matter', NULL, 0, 0, 1, 1, NULL, NULL, 'no front matter', NULL)")
            db.execSQL("INSERT INTO folders (id, name, parentId, color, createdAt, trashedAt, collection, manuscript) VALUES ('f1', 'Letters', NULL, 0, 1, NULL, NULL, NULL)")
            db.execSQL("INSERT INTO note_versions (noteId, title, body, savedAt) VALUES ('n1', 'Harbour', 'old', 1)")
        }
        helper.runMigrationsAndValidate("m1011", 11, true, *Migrations.ALL).use { db ->
            db.query("SELECT icon, color, status, archivedAt, favorite FROM notes WHERE id = 'n1'").use { c ->
                c.moveToFirst()
                assertEquals("sprout", c.getString(0)); assertEquals("sage", c.getString(1)); assertEquals("Draft", c.getString(2))
                assertEquals(true, c.isNull(3)); assertEquals(1, c.getInt(4))
            }
            db.query("SELECT icon, color, status FROM notes WHERE id = 'n2'").use { c -> c.moveToFirst(); assertEquals(true, c.isNull(0) && c.isNull(1) && c.isNull(2)) }
            db.query("SELECT name, icon FROM folders").use { c -> c.moveToFirst(); assertEquals("Letters", c.getString(0)); assertEquals(true, c.isNull(1)) }
            db.query("SELECT body, name FROM note_versions").use { c -> c.moveToFirst(); assertEquals("old", c.getString(0)); assertEquals(true, c.isNull(1)) }
        }
    }
}
