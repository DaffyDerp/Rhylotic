package com.daffyderp.rhylotic.core.data

import com.daffyderp.rhylotic.core.database.ActivityEntity
import com.daffyderp.rhylotic.core.database.RhyloticDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ActivityKind(val wire: String, val verb: String) {
    CREATED("created", "Created"), EDITED("edited", "Edited"), TRASHED("trashed", "Moved to trash"), RESTORED("restored", "Restored from trash"),
    DELETED("deleted", "Deleted for good"), EMPTIED("emptied", "Emptied the trash"), IMPORTED("imported", "Imported from Libraries 2"),
    BACKED_UP("backed-up", "Backed up"), RESTORED_BACKUP("restored-backup", "Restored a backup");
    companion object { fun of(w: String) = entries.firstOrNull { it.wire == w } ?: EDITED }
}

data class ActivityEntry(val id: Long, val at: Long, val kind: ActivityKind, val noteId: String?, val title: String, val detail: String?)

/**
 * What happened to your notes, and when, kept only on this phone (not in backups).
 * Edits to one note within [EDIT_WINDOW_MS] are one line, so typing doesn't flood it.
 */
class ActivityLog(private val db: RhyloticDatabase) {
    companion object {
        const val EDIT_WINDOW_MS = 10 * 60_000L
        /** Plenty of history, bounded size. */
        const val KEEP = 2_000
    }

    val recent: Flow<List<ActivityEntry>> = db.activity().observeRecent(KEEP).map { rows ->
        rows.map { ActivityEntry(it.id, it.at, ActivityKind.of(it.kind), it.noteId, it.title, it.detail) }
    }

    suspend fun record(kind: ActivityKind, title: String, noteId: String? = null, detail: String? = null, now: Long = System.currentTimeMillis()) {
        if (kind == ActivityKind.EDITED && noteId != null) {
            val last = db.activity().last(noteId, kind.wire)
            if (last != null && now - last.at < EDIT_WINDOW_MS) { db.activity().touch(last.id, now, title); return }
        }
        db.activity().insert(ActivityEntity(at = now, kind = kind.wire, noteId = noteId, title = title, detail = detail))
        if (db.activity().count() > KEEP + 100) db.activity().trim(KEEP)
    }

    suspend fun clear() = db.activity().clear()
}
