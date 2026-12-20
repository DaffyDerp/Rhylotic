package com.daffyderp.rhylotic.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.NoteSummary

object Migrations {
    /**
     * v1 -> v2: tags gain an `isInline` flag. Version 1 had no way to add tags
     * by hand, so every stored tag came from the body; they are all dropped and
     * recomputed from each note's current text, which also clears stale and
     * half-typed tags that v1 kept forever.
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE note_tags ADD COLUMN isInline INTEGER NOT NULL DEFAULT 0")
            db.execSQL("DELETE FROM note_tags")
            db.query("SELECT id, body FROM notes").use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0)
                    for (tag in Markdown.inlineTags(c.getString(1) ?: "")) {
                        db.execSQL("INSERT OR IGNORE INTO note_tags (noteId, tag, isInline) VALUES (?, ?, 1)", arrayOf(id, tag))
                    }
                }
            }
        }
    }

    /** v2 -> v3: a stored plain-text preview so the paged list never reads note bodies. */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE notes ADD COLUMN preview TEXT NOT NULL DEFAULT ''")
            db.query("SELECT id, title, body FROM notes").use { c ->
                while (c.moveToNext()) {
                    val preview = Markdown.preview(c.getString(2) ?: "", NoteSummary.PREVIEW_CHARS, title = c.getString(1))
                    db.execSQL("UPDATE notes SET preview = ? WHERE id = ?", arrayOf(preview, c.getString(0)))
                }
            }
        }
    }

    /** v3 -> v4: attachments (files referenced from notes as att:<id>). */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `attachments` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `mime` TEXT NOT NULL, " +
                    "`size` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `sourceId` TEXT, PRIMARY KEY(`id`))",
            )
        }
    }

    /** v4 -> v5: renames whose links still need updating survive a stop or kill. */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `pending_renames` (`noteId` TEXT NOT NULL, `oldTitle` TEXT NOT NULL, `newTitle` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`noteId`), " +
                    "FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            )
        }
    }

    /** v6: a folder can carry a collection definition. */
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `folders` ADD COLUMN `collection` TEXT DEFAULT NULL")
        }
    }

    /** v7: the local activity log. */
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `activity_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `at` INTEGER NOT NULL, `kind` TEXT NOT NULL, `noteId` TEXT, `title` TEXT NOT NULL, `detail` TEXT)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_log_at` ON `activity_log` (`at`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_activity_log_noteId` ON `activity_log` (`noteId`)")
        }
    }

    /** v8: locked notes. */
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `notes` ADD COLUMN `lockPayload` TEXT DEFAULT NULL")
        }
    }

    /** v9: margin comments, kept apart from the text they are about. */
    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `note_comments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `noteId` TEXT NOT NULL, `quote` TEXT NOT NULL, `start` INTEGER NOT NULL, `body` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `resolvedAt` INTEGER, FOREIGN KEY(`noteId`) REFERENCES `notes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_comments_noteId` ON `note_comments` (`noteId`)")
        }
    }

    /** v10: a folder can be a manuscript (its plan: chapter and scene order, research folder). */
    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `folders` ADD COLUMN `manuscript` TEXT DEFAULT NULL")
        }
    }

    /**
     * v11: depth. Notes can be archived and carry an icon, a colour and a status label (read from
     * their front matter, so they are filled in here for notes that already have them); folders get
     * an icon (their colour already had a column); a version can be named, and named ones are kept.
     */
    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `notes` ADD COLUMN `archivedAt` INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE `notes` ADD COLUMN `icon` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `notes` ADD COLUMN `color` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `notes` ADD COLUMN `status` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `folders` ADD COLUMN `icon` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `note_versions` ADD COLUMN `name` TEXT DEFAULT NULL")
            db.query("SELECT id, body FROM notes WHERE lockPayload IS NULL AND body LIKE '---%'").use { c ->
                while (c.moveToNext()) {
                    val looks = com.daffyderp.rhylotic.core.model.NoteLooks.read(c.getString(1) ?: "")
                    if (looks.icon == null && looks.color == null && looks.status == null) continue
                    db.execSQL("UPDATE notes SET icon = ?, color = ?, status = ? WHERE id = ?", arrayOf(looks.icon, looks.color, looks.status, c.getString(0)))
                }
            }
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
}
