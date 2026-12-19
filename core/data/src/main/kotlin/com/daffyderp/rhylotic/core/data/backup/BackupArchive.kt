package com.daffyderp.rhylotic.core.data.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A backup file: a zip holding the full JSON backup (what restore reads) and a
 * readable Markdown copy of every live note under `notes/<folder path>/`, which
 * any notes app can open. With a password the whole zip is sealed.
 */
object BackupArchive {
    const val JSON_ENTRY = "rhylotic-backup.json"

    const val ATTACHMENT_DIR = "attachments/"

    /** @param files bytes of each attachment listed in the snapshot; a missing one is left out of the zip. */
    fun write(snapshot: BackupSnapshot, password: CharArray? = null, files: (String) -> ByteArray? = { null }): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(JSON_ENTRY))
            zip.write(BackupJson.encode(snapshot).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (a in snapshot.attachments) {
                val bytes = files(a.id) ?: continue
                zip.putNextEntry(ZipEntry(ATTACHMENT_DIR + a.id).apply { method = ZipEntry.DEFLATED })
                zip.write(bytes)
                zip.closeEntry()
            }
            for ((path, text) in markdownFiles(snapshot)) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        val zipped = out.toByteArray()
        return if (password != null && password.isNotEmpty()) Sealing.seal(zipped, password) else zipped
    }

    /** @throws BackupException with a user-facing message, including when a password is needed. */
    fun read(bytes: ByteArray, password: CharArray? = null): BackupSnapshot = readWithFiles(bytes, password).first

    /** The snapshot plus the bytes of its attachments, by id. */
    fun readWithFiles(bytes: ByteArray, password: CharArray? = null): Pair<BackupSnapshot, Map<String, ByteArray>> {
        val zipped = if (Sealing.isSealed(bytes)) {
            if (password == null || password.isEmpty()) throw PasswordRequired()
            Sealing.unseal(bytes, password)
        } else bytes
        var snapshot: BackupSnapshot? = null
        val files = HashMap<String, ByteArray>()
        var sawAny = false
        try {
            ZipInputStream(ByteArrayInputStream(zipped)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    sawAny = true
                    when {
                        entry.name == JSON_ENTRY -> snapshot = BackupJson.decode(zip.readBytes().toString(Charsets.UTF_8))
                        entry.name.startsWith(ATTACHMENT_DIR) -> files[entry.name.removePrefix(ATTACHMENT_DIR)] = zip.readBytes()
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: java.util.zip.ZipException) {
            throw BackupException("The backup file is damaged.")
        }
        val s = snapshot ?: throw BackupException(if (sawAny) "That zip isn't a Rhylotic backup." else "That file isn't a zip backup.")
        return s to files
    }

    fun isPasswordProtected(bytes: ByteArray) = Sealing.isSealed(bytes)

    /** File name for a backup made on [day] (local date), e.g. "Rhylotic backup 2026-12-18.zip". */
    fun fileName(day: Date = Date(), sealed: Boolean = false): String =
        "Rhylotic backup ${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(day)}.${if (sealed) "sealed" else "zip"}"

    internal fun markdownFiles(s: BackupSnapshot): List<Pair<String, String>> {
        val folders = s.folders.associateBy { it.id }
        fun folderPath(id: String?): String {
            val parts = mutableListOf<String>()
            var f = id?.let(folders::get)
            var guard = 0
            while (f != null && guard++ < 64) { parts.add(0, safeName(f.name)); f = f.parentId?.let(folders::get) }
            return parts.joinToString("/")
        }
        val used = HashSet<String>()
        // Locked notes stay out of the readable copy: their text is only in the sealed payload.
        return s.notes.filter { it.trashedAt == null && it.lockPayload == null }.map { n ->
            val dir = folderPath(n.folderId).let { if (it.isEmpty()) "notes/" else "notes/$it/" }
            val base = safeName(n.title.ifBlank { "Untitled" })
            var path = "$dir$base.md"
            var i = 2
            while (!used.add(path.lowercase())) path = "$dir$base ${i++}.md"
            path to frontMatter(n) + n.body
        }
    }

    private fun frontMatter(n: BackupNote): String = buildString {
        append("---\n")
        append("title: ").append(yaml(n.title)).append('\n')
        if (n.tags.isNotEmpty()) append("tags: [").append(n.tags.joinToString(", ") { yaml(it) }).append("]\n")
        append("created: ").append(iso(n.createdAt)).append('\n')
        append("updated: ").append(iso(n.updatedAt)).append('\n')
        if (n.pinned) append("pinned: true\n")
        append("---\n")
    }

    private fun yaml(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
    private fun iso(ms: Long) = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(ms))

    /** Characters that are unsafe in file names on common systems are replaced; names are capped at 120 chars. */
    internal fun safeName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|#^\[\]\u0000-\u001f]+"""), " ").replace(Regex("\\s+"), " ")
            .trim().trimEnd('.').take(120).trim().ifBlank { "Untitled" }
}

/** Thrown by [BackupArchive.read] when the file is password-protected and no password was given. */
class PasswordRequired : BackupException("This backup is password-protected. Enter its password to restore it.")
