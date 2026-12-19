package com.daffyderp.rhylotic.core.data.importer

import com.daffyderp.rhylotic.core.data.backup.BackupException
import com.daffyderp.rhylotic.core.data.backup.PasswordRequired
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.ZipInputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Everything read from a Libraries 2 file, before it touches Rhylotic's database. */
data class Libraries2Package(
    val kind: Kind,
    val notes: List<L2Note>,
    val folders: List<L2Folder>,
    val notebooks: List<L2Notebook>,
    val attachments: List<L2Attachment>,
    /** Earlier versions of notes (readable ones only; encrypted ones are counted in [encryptedVersions]). */
    val versions: List<L2Version> = emptyList(),
    val encryptedVersions: Int = 0,
    /** The user's own templates (meta.templates). */
    val templates: List<L2Template> = emptyList(),
    /** Libraries 2's PIN vault (meta.vault, JSON), needed to open locked notes. */
    val vault: String? = null,
) {
    enum class Kind { BACKUP, MARKDOWN_EXPORT }
}

/** One saved version: `{id, noteId, at, name, title, size, md}`; [body] is the md without front matter. */
data class L2Version(val noteKey: String, val title: String, val body: String, val at: Long)
data class L2Template(val name: String, val body: String, val newTitle: String = "", val description: String = "", val props: Map<String, String> = emptyMap())

data class L2Note(
    /** Stable key for re-imports: the old note id, or the file path for Markdown exports. */
    val key: String,
    val title: String,
    val body: String,
    val folderKey: String?,
    val notebookId: String?,
    val tags: List<String>,
    val createdAt: Long?,
    val updatedAt: Long?,
    val favorite: Boolean,
    val trashedAt: Long?,
    /** Encrypted with the old app's PIN vault: can't be read, so it's reported, not imported. */
    val locked: Boolean,
    /** The sealed `lock.payload` (JSON) of a locked note. */
    val lockPayload: String? = null,
    val lockHideTitle: Boolean = false,
)

data class L2Folder(val key: String, val name: String, val parentKey: String?, val notebookId: String?, val createdAt: Long?, val trashedAt: Long?, val collection: String? = null)
data class L2Notebook(val id: String, val name: String, val deleted: Boolean)
data class L2Attachment(val id: String, val name: String, val mime: String, val createdAt: Long?, val bytes: ByteArray?, val encrypted: Boolean)

/**
 * Reads Libraries 2's backup zip, its password-sealed backup and its Markdown
 * export. Formats are documented in docs/libraries2-format.md.
 */
object Libraries2Reader {
    private const val BACKUP_JSON = "backup/libraries2-backup.json"
    private const val SEALED_PREFIX = "{\"format\":\"libraries2-sealed\""
    private val KNOWN = setOf("title", "folder", "tags", "created", "updated", "favorite")
    private const val LOCKED_PLACEHOLDER = "This note is locked. Its text is kept encrypted"

    fun isSealed(bytes: ByteArray) = String(bytes, 0, minOf(bytes.size, 40), Charsets.UTF_8).startsWith(SEALED_PREFIX)

    fun read(bytes: ByteArray, password: CharArray? = null): Libraries2Package {
        val zip = if (isSealed(bytes)) {
            if (password == null || password.isEmpty()) throw PasswordRequired()
            unseal(bytes, password)
        } else bytes
        val entries = unzip(zip)
        return when {
            BACKUP_JSON in entries -> readBackup(entries)
            "backup/libraries-backup.json" in entries ->
                throw BackupException("That's a backup from the original Libraries app. Restore it in Libraries 2 first, then export from there.")
            entries.keys.any { it.startsWith("notes/") && it.endsWith(".md") } -> readMarkdownExport(entries)
            entries.keys.any { it.startsWith("backup/") && it.endsWith(".json") } -> throw BackupException("That backup is from a different app.")
            else -> throw BackupException("That zip isn't a Libraries 2 backup or export.")
        }
    }

    private fun unseal(sealed: ByteArray, password: CharArray): ByteArray {
        val nl = sealed.indexOf('\n'.code.toByte())
        val h = JSONObject(String(sealed, 0, nl, Charsets.UTF_8))
        val dec = Base64.getDecoder()
        val spec = PBEKeySpec(password, dec.decode(h.getString("salt")), h.optInt("iter", 150_000), 256)
        val key = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, dec.decode(h.getString("iv"))))
        return try { cipher.doFinal(sealed, nl + 1, sealed.size - nl - 1) } catch (e: AEADBadTagException) {
            throw BackupException("That password doesn't open this backup.")
        }
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
                var e = z.nextEntry
                while (e != null) { if (!e.isDirectory) out[e.name] = z.readBytes(); e = z.nextEntry }
            }
        } catch (e: Exception) {
            throw BackupException("That file isn't a zip file. Choose the .zip that Libraries 2 made.")
        }
        if (out.isEmpty()) throw BackupException("That file isn't a zip file. Choose the .zip that Libraries 2 made.")
        return out
    }

    private fun readBackup(entries: Map<String, ByteArray>): Libraries2Package {
        val o = try { JSONObject(entries.getValue(BACKUP_JSON).toString(Charsets.UTF_8)) } catch (e: Exception) {
            throw BackupException("The backup inside that zip is damaged.")
        }
        if (o.optString("format") != "libraries2-backup") throw BackupException("That zip isn't a Libraries 2 backup.")
        val meta = o.optJSONObject("meta") ?: JSONObject()
        val notebooks = meta.optJSONArray("notebooks").objects().map {
            L2Notebook(it.getString("id"), it.optString("name").ifBlank { "Notebook" }, !it.isNull("deletedAt") && it.has("deletedAt"))
        }
        val folders = o.optJSONArray("folders").objects().map { f ->
            L2Folder(
                key = f.getString("id"), name = f.optString("name").ifBlank { "Folder" },
                parentKey = f.optStringOrNull("parentId"), notebookId = f.optStringOrNull("notebookId"),
                createdAt = FrontMatter.parseDate(f.opt("created")), trashedAt = FrontMatter.parseDate(f.optStringOrNull("trashedAt")),
                collection = f.optJSONObject("collection")?.toString(),
            )
        }
        val notes = o.optJSONArray("notes").objects().map { n ->
            val locked = n.has("lock") && !n.isNull("lock")
            val fm = FrontMatter.parse(n.optString("md"), KNOWN)
            // For a locked note Libraries 2 writes a placeholder md whose title is the real one,
            // or "Locked note" when the user hid it (zZ in app.js); the lock itself holds no title.
            val title = fm.fields["title"]?.toString() ?: if (locked) "Locked note" else ""
            L2Note(
                key = n.getString("id"),
                title = title,
                body = rebuild(fm),
                folderKey = n.optStringOrNull("folderId"),
                notebookId = n.optStringOrNull("notebookId"),
                tags = FrontMatter.tags(fm.fields["tags"]),
                createdAt = FrontMatter.parseDate(fm.fields["created"]),
                updatedAt = FrontMatter.parseDate(fm.fields["updated"]),
                favorite = fm.fields["favorite"]?.toString() == "true",
                trashedAt = FrontMatter.parseDate(n.optStringOrNull("trashedAt")),
                locked = locked,
                lockPayload = if (locked) n.optJSONObject("lock")?.optJSONObject("payload")?.toString() else null,
                lockHideTitle = locked && n.optJSONObject("lock")?.optBoolean("hideTitle") == true,
            )
        }
        val attachments = o.optJSONArray("attachments").objects().map { a ->
            val encrypted = a.has("enc") && !a.isNull("enc")
            L2Attachment(
                id = a.getString("id"), name = a.optString("name").ifBlank { "attachment" },
                mime = a.optString("mime").ifBlank { "application/octet-stream" },
                createdAt = FrontMatter.parseDate(a.opt("created")),
                bytes = if (encrypted) null else entries[a.optString("file")],
                encrypted = encrypted,
            )
        }
        // Versions: plain ones carry md; with "encrypt everything" on they carry an encrypted lock instead.
        val versionObjects = o.optJSONArray("versions").objects()
        val versions = versionObjects.filter { it.has("md") && !it.isNull("md") }.mapNotNull { v ->
            val noteKey = v.optStringOrNull("noteId") ?: return@mapNotNull null
            val fm = FrontMatter.parse(v.optString("md"), KNOWN)
            L2Version(noteKey, v.optString("title").ifBlank { fm.fields["title"]?.toString().orEmpty() }, rebuild(fm), FrontMatter.parseDate(v.opt("at")) ?: 0L)
        }
        val templates = meta.optJSONArray("templates").objects().map { t ->
            val props = t.optJSONObject("props")?.let { p -> p.keys().asSequence().associateWith { k -> p.opt(k)?.toString().orEmpty() } }.orEmpty()
            L2Template(t.optString("name").ifBlank { "Template" }, t.optString("body"), t.optString("newTitle"), t.optString("description"), props)
        }
        return Libraries2Package(
            Libraries2Package.Kind.BACKUP, notes, folders, notebooks, attachments,
            versions = versions, encryptedVersions = versionObjects.size - versions.size, templates = templates,
            vault = meta.optJSONObject("vault")?.toString(),
        )
    }

    /** Body with any front-matter properties Rhylotic doesn't model kept as front matter (so nothing is lost). */
    private fun rebuild(fm: FrontMatter.Parsed): String {
        val body = fm.body.trimStart('\n')
        return if (fm.otherYaml.isBlank()) body else "---\n${fm.otherYaml.trimEnd()}\n---\n$body"
    }

    private fun readMarkdownExport(entries: Map<String, ByteArray>): Libraries2Package {
        // Attachments: attachments/<id>-<name>; give each a stable id from its path.
        val attByFile = LinkedHashMap<String, L2Attachment>()
        for ((path, bytes) in entries) {
            if (!path.startsWith("attachments/")) continue
            val name = path.substringAfterLast('/')
            attByFile[path] = L2Attachment("l2md-" + hash(path), name.substringAfter('-', name), guessMime(name), null, bytes, false)
        }
        val attachments = attByFile.values.toList()
        val folders = LinkedHashMap<String, L2Folder>()
        fun folderFor(dir: String): String? {
            if (dir.isEmpty()) return null
            folders[dir]?.let { return it.key }
            val parent = folderFor(dir.substringBeforeLast('/', ""))
            val f = L2Folder("l2md-f-" + hash(dir), dir.substringAfterLast('/'), parent, null, null, null)
            folders[dir] = f
            return f.key
        }
        val notes = entries.filterKeys { it.startsWith("notes/") && it.endsWith(".md") }.map { (path, bytes) ->
            val rel = path.removePrefix("notes/")
            val text = bytes.toString(Charsets.UTF_8)
            val fm = FrontMatter.parse(text, KNOWN)
            val fileTitle = rel.substringAfterLast('/').removeSuffix(".md").replace(Regex(" \\d+$"), "")
            var body = rebuild(fm)
            // Relative attachment links (../../attachments/x) back to att:<id>.
            body = Regex("""(\.\./)+attachments/([^)\s"\]]+)""").replace(body) { m ->
                val file = "attachments/" + URLDecoder.decode(m.groupValues[2], "UTF-8")
                attByFile[file]?.let { "att:${it.id}" } ?: m.value
            }
            body = Regex("""\[\[attachments/([^\]]+)]]""").replace(body) { m -> attByFile["attachments/" + m.groupValues[1]]?.let { "att:${it.id}" } ?: m.value }
            L2Note(
                key = "md:" + rel.lowercase(),
                title = fm.fields["title"]?.toString() ?: fileTitle,
                body = body,
                folderKey = folderFor(rel.substringBeforeLast('/', "")),
                notebookId = null,
                tags = FrontMatter.tags(fm.fields["tags"]),
                createdAt = FrontMatter.parseDate(fm.fields["created"]),
                updatedAt = FrontMatter.parseDate(fm.fields["updated"]),
                favorite = fm.fields["favorite"]?.toString() == "true",
                trashedAt = null,
                locked = LOCKED_PLACEHOLDER in text,
            )
        }
        return Libraries2Package(Libraries2Package.Kind.MARKDOWN_EXPORT, notes, folders.values.toList(), emptyList(), attachments)
    }

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).take(8).joinToString("") { "%02x".format(it) }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "gif" -> "image/gif"; "webp" -> "image/webp"
        "m4a" -> "audio/mp4"; "mp3" -> "audio/mpeg"; "ogg" -> "audio/ogg"; "webm" -> "audio/webm"; "wav" -> "audio/wav"
        "pdf" -> "application/pdf"; "txt" -> "text/plain"
        else -> "application/octet-stream"
    }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }
    private fun JSONObject.optStringOrNull(k: String): String? = if (!has(k) || isNull(k)) null else optString(k).ifBlank { null }
}
