package com.daffyderp.rhylotic.core.data.backup

import org.json.JSONArray
import org.json.JSONObject

/** The JSON inside a backup zip (`rhylotic-backup.json`). Versioned so later apps can read older backups. */
object BackupJson {
    const val FORMAT = "rhylotic-backup"
    /** 2: margin comments. An older app refuses a v2 backup rather than restoring it without them. */
    const val VERSION = 2

    fun encode(s: BackupSnapshot): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("created", s.createdAt)
        put("app", s.appVersion)
        put("notes", JSONArray(s.notes.map { n ->
            JSONObject().apply {
                put("id", n.id); put("title", n.title); put("body", n.body)
                put("folderId", n.folderId ?: JSONObject.NULL)
                put("tags", JSONArray(n.tags))
                put("pinned", n.pinned); put("favorite", n.favorite)
                put("createdAt", n.createdAt); put("updatedAt", n.updatedAt)
                put("trashedAt", n.trashedAt ?: JSONObject.NULL)
                put("sourceId", n.sourceId ?: JSONObject.NULL)
                n.lockPayload?.let { put("lockPayload", it) }
                n.archivedAt?.let { put("archivedAt", it) }
            }
        }))
        put("folders", JSONArray(s.folders.map { f ->
            JSONObject().apply {
                put("id", f.id); put("name", f.name)
                put("parentId", f.parentId ?: JSONObject.NULL)
                put("color", f.color); put("createdAt", f.createdAt)
                put("trashedAt", f.trashedAt ?: JSONObject.NULL)
                f.collection?.let { put("collection", JSONObject(it)) }
                f.manuscript?.let { put("manuscript", JSONObject(it)) }
                f.icon?.let { put("icon", it) }
            }
        }))
        put("attachments", JSONArray(s.attachments.map { a ->
            JSONObject().apply {
                put("id", a.id); put("name", a.name); put("mime", a.mime); put("size", a.size)
                put("createdAt", a.createdAt); put("sourceId", a.sourceId ?: JSONObject.NULL)
            }
        }))
        s.vault?.let { put("vault", JSONObject(it)) }
        put("versions", JSONArray(s.versions.map { v ->
            JSONObject().apply { put("noteId", v.noteId); put("title", v.title); put("body", v.body); put("savedAt", v.savedAt); v.name?.let { put("name", it) } }
        }))
        put("comments", JSONArray(s.comments.map { c ->
            JSONObject().apply {
                put("noteId", c.noteId); put("quote", c.quote); put("start", c.start); put("body", c.body)
                put("createdAt", c.createdAt); put("resolvedAt", c.resolvedAt ?: JSONObject.NULL)
            }
        }))
    }.toString()

    /** @throws BackupException when the text isn't a Rhylotic backup or is from a newer app. */
    fun decode(text: String): BackupSnapshot {
        val o = try { JSONObject(text) } catch (e: Exception) { throw BackupException("The backup file is damaged.") }
        if (o.optString("format") != FORMAT) throw BackupException("That isn't a Rhylotic backup.")
        if (o.optInt("version") > VERSION) throw BackupException("This backup was made by a newer version of Rhylotic. Update the app to restore it.")
        return BackupSnapshot(
            notes = o.optJSONArray("notes").objects().map { n ->
                BackupNote(
                    id = n.getString("id"), title = n.optString("title"), body = n.optString("body"),
                    folderId = n.optStringOrNull("folderId"),
                    tags = n.optJSONArray("tags")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList(),
                    pinned = n.optBoolean("pinned"), favorite = n.optBoolean("favorite"),
                    createdAt = n.optLong("createdAt"), updatedAt = n.optLong("updatedAt"),
                    trashedAt = n.optLongOrNull("trashedAt"), sourceId = n.optStringOrNull("sourceId"),
                    lockPayload = if (n.has("lockPayload")) n.optStringOrNull("lockPayload") else null,
                    archivedAt = if (n.has("archivedAt")) n.optLongOrNull("archivedAt") else null,
                )
            },
            folders = o.optJSONArray("folders").objects().map { f ->
                BackupFolder(
                    id = f.getString("id"), name = f.optString("name"), parentId = f.optStringOrNull("parentId"),
                    color = f.optInt("color"), createdAt = f.optLong("createdAt"), trashedAt = f.optLongOrNull("trashedAt"),
                    collection = f.optJSONObject("collection")?.toString(),
                    manuscript = f.optJSONObject("manuscript")?.toString(),
                    icon = if (f.has("icon")) f.optStringOrNull("icon") else null,
                )
            },
            versions = o.optJSONArray("versions").objects().map { v ->
                BackupVersion(v.getString("noteId"), v.optString("title"), v.optString("body"), v.optLong("savedAt"), if (v.has("name")) v.optStringOrNull("name") else null)
            },
            attachments = o.optJSONArray("attachments").objects().map { a ->
                BackupAttachment(a.getString("id"), a.optString("name"), a.optString("mime"), a.optLong("size"), a.optLong("createdAt"), a.optStringOrNull("sourceId"))
            },
            createdAt = o.optLong("created"),
            appVersion = o.optString("app"),
            vault = o.optJSONObject("vault")?.toString(),
            comments = o.optJSONArray("comments").objects().map { c ->
                BackupComment(c.getString("noteId"), c.optString("quote"), c.optInt("start"), c.optString("body"), c.optLong("createdAt"), c.optLongOrNull("resolvedAt"))
            },
        )
    }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }
    private fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k)) null else optString(k)
    private fun JSONObject.optLongOrNull(k: String): Long? = if (isNull(k)) null else optLong(k)
}

/** A problem with a backup file, with a message written for the user. */
open class BackupException(message: String) : Exception(message)
