package com.daffyderp.rhylotic.core.data.importer

import com.daffyderp.rhylotic.core.model.scan
import com.daffyderp.rhylotic.core.data.backup.BackupException
import com.daffyderp.rhylotic.core.model.PropValue
import com.daffyderp.rhylotic.core.model.Props
import com.daffyderp.rhylotic.core.model.scan
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** A note read from a folder of Markdown files (an Obsidian vault, or any app's Markdown export). */
data class MdNote(
    /** Its path inside the vault, with its extension: "Garden/Beds/North bed.md". */
    val path: String,
    val title: String,
    /** The text as written, front matter included (only `tags:` is taken out, into [tags]). */
    val body: String,
    val tags: List<String>,
    val createdAt: Long?,
    val updatedAt: Long?,
)

/** A file that isn't a note (a picture, a PDF, a recording), waiting in [file] until it is imported. */
data class MdAttachment(val path: String, val name: String, val mime: String, val size: Long, val modifiedAt: Long?, val file: File)

/** Something in the zip that wasn't brought in as it was, and why. Nothing is dropped silently. */
data class MdProblem(val path: String, val what: String)

/** Everything read from the zip, before it touches the database. */
data class MarkdownVault(
    /** The vault's name: its top folder in the zip, else the zip's own name. */
    val name: String,
    val isObsidian: Boolean,
    val notes: List<MdNote>,
    /** Every folder holding a note, as a path ("Garden", "Garden/Beds"). */
    val folders: List<String>,
    val attachments: List<MdAttachment>,
    val problems: List<MdProblem>,
)

/**
 * Reads a zipped folder of Markdown files (a plain folder or an Obsidian vault). Streams the zip:
 * notes are held as text, every other file is written to [tempDir] as it is read, so a vault full
 * of pictures never has to fit in memory. Obsidian's own folders (`.obsidian`, `.trash`) and other
 * hidden files are left out.
 */
object MarkdownVaultReader {
    private val NOTE_EXT = setOf("md", "markdown", "mdown", "mkd", "txt")
    /** A "note" bigger than this is kept as a file rather than opened as text. */
    private const val MAX_NOTE_BYTES = 8L * 1024 * 1024

    fun read(input: InputStream, fallbackName: String, tempDir: File): MarkdownVault {
        tempDir.deleteRecursively(); tempDir.mkdirs()
        class Raw(val path: String, val bytes: ByteArray?, val file: File?, val size: Long, val modified: Long?, val created: Long?)
        val raws = mutableListOf<Raw>()
        var obsidian = false
        var entries = 0
        try {
            ZipInputStream(input.buffered()).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    entries++
                    val path = clean(e.name)
                    val segments = path.split('/').filter { it.isNotEmpty() }
                    if (segments.any { it == ".obsidian" }) obsidian = true
                    val hidden = segments.any { it.startsWith(".") || it == "__MACOSX" } || segments.lastOrNull() in setOf("Thumbs.db", "desktop.ini")
                    if (!e.isDirectory && segments.isNotEmpty() && !hidden) {
                        val modified = e.lastModifiedTime?.toMillis() ?: e.time.takeIf { it > 0 }
                        val created = e.creationTime?.toMillis()
                        if (ext(path) in NOTE_EXT && (e.size < 0 || e.size <= MAX_NOTE_BYTES)) {
                            val bytes = z.readBytes()
                            raws += Raw(path, bytes, null, bytes.size.toLong(), modified, created)
                        } else {
                            val f = File(tempDir, "f${raws.size}")
                            val size = f.outputStream().use { out -> z.copyTo(out) }
                            raws += Raw(path, null, f, size, modified, created)
                        }
                    }
                    e = z.nextEntry
                }
            }
        } catch (e: java.util.zip.ZipException) {
            throw BackupException("That file isn't a zip file. Zip the vault or folder first, then choose the .zip.")
        }
        if (entries == 0) throw BackupException("That file isn't a zip file. Zip the vault or folder first, then choose the .zip.")
        if (raws.none { it.bytes != null || ext(it.path) in NOTE_EXT }) throw BackupException("There are no Markdown notes in that zip.")

        // A vault zipped as its folder ("Garden notes/…" for everything): the folder is the vault, not a folder in it.
        val firsts = raws.map { it.path.substringBefore('/', "") }.toSet()
        val top = firsts.singleOrNull()?.takeIf { it.isNotEmpty() }
        val name = top ?: fallbackName.substringAfterLast('/').removeSuffix(".zip").removeSuffix(".ZIP").ifBlank { "Imported notes" }
        fun rel(p: String) = if (top != null) p.removePrefix("$top/") else p

        val notes = mutableListOf<MdNote>()
        val attachments = mutableListOf<MdAttachment>()
        val problems = mutableListOf<MdProblem>()
        for (r in raws) {
            val path = rel(r.path)
            val bytes = r.bytes
            if (bytes == null) {
                if (ext(path) in NOTE_EXT) problems += MdProblem(path, "Too large to open as a note; kept as an attachment.")
                attachments += MdAttachment(path, path.substringAfterLast('/'), mimeOf(path), r.size, r.modified, r.file!!)
                continue
            }
            val decoded = decode(bytes)
            if (decoded == null) {
                // Binary data behind a note's name: kept whole as a file, never mangled into text.
                val f = File(tempDir, "b${attachments.size}-${raws.indexOf(r)}").apply { writeBytes(bytes) }
                attachments += MdAttachment(path, path.substringAfterLast('/'), "application/octet-stream", bytes.size.toLong(), r.modified, f)
                problems += MdProblem(path, "Not readable as text; kept as an attachment.")
                continue
            }
            val (text, latin) = decoded
            if (latin) problems += MdProblem(path, "Not UTF-8; read as Western (Windows-1252) text.")
            notes += note(path, text.replace("\r\n", "\n").replace('\r', '\n'), r.created, r.modified, problems)
        }
        // Folders that hold notes (a folder of only pictures, like Obsidian's attachments folder, isn't made).
        val folders = notes.map { it.path }
            .mapNotNull { p -> p.substringBeforeLast('/', "").ifEmpty { null } }
            .flatMap { dir -> dir.split('/').runningReduce { a, b -> "$a/$b" } }
            .distinct().sortedBy { it.count { c -> c == '/' } }
        return MarkdownVault(name, obsidian, notes, folders, attachments, problems)
    }

    private fun note(path: String, text: String, created: Long?, modified: Long?, problems: MutableList<MdProblem>): MdNote {
        val body0 = text.removePrefix("\uFEFF")
        val opensFrontMatter = body0.startsWith("---\n")
        val props = runCatching { Props.read(body0) }.getOrDefault(emptyMap())
        if (opensFrontMatter && props.isEmpty() && !Regex("^---\\n[\\s\\S]*?\\n---").containsMatchIn(body0)) {
            problems += MdProblem(path, "Its front matter never closes; kept as text.")
        }
        val tags = FrontMatter.tags((props["tags"] ?: props["tag"])?.let { v -> (v as? PropValue.Many)?.values ?: v.strings.joinToString(",") })
        // Tags become the note's tags; every other property stays in the front matter as written.
        var body = body0
        if (tags.isNotEmpty() || props.containsKey("tags") || props.containsKey("tag")) {
            body = Props.write(Props.write(body, "tags", null), "tag", null)
        }
        fun date(vararg keys: String) = keys.firstNotNullOfOrNull { k -> props[k]?.strings?.firstOrNull()?.let(FrontMatter::parseDate) }
        return MdNote(
            path = path,
            title = path.substringAfterLast('/').substringBeforeLast('.').trim().ifEmpty { "Untitled" },
            body = body,
            tags = tags,
            createdAt = date("created", "date created", "created_at", "date") ?: created ?: modified,
            updatedAt = date("updated", "modified", "date modified", "updated_at", "last modified") ?: modified,
        )
    }

    /** UTF-8 when it is (BOM or not); else Windows-1252, which reads any byte. Null for binary data (NULs). */
    internal fun decode(bytes: ByteArray): Pair<String, Boolean>? {
        if (bytes.take(8192).any { it == 0.toByte() }) return null
        return try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString() to false
        } catch (e: CharacterCodingException) {
            String(bytes, charset("windows-1252")) to true
        }
    }

    /** Zip names with backslashes (Windows), a leading slash or `./`, and `..` taken out. */
    internal fun clean(name: String): String =
        name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." && it != ".." }.joinToString("/")

    internal fun ext(path: String) = path.substringAfterLast('/').substringAfterLast('.', "").lowercase()

    fun mimeOf(name: String): String = when (ext(name)) {
        "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "gif" -> "image/gif"; "webp" -> "image/webp"; "svg" -> "image/svg+xml"
        "bmp" -> "image/bmp"; "heic" -> "image/heic"; "avif" -> "image/avif"
        "m4a" -> "audio/mp4"; "mp3" -> "audio/mpeg"; "ogg" -> "audio/ogg"; "webm" -> "audio/webm"; "wav" -> "audio/wav"; "flac" -> "audio/flac"; "3gp" -> "audio/3gpp"
        "mp4" -> "video/mp4"; "mov" -> "video/quicktime"
        "pdf" -> "application/pdf"; "txt", "md", "markdown" -> "text/plain"; "csv" -> "text/csv"; "json", "canvas" -> "application/json"
        "html", "htm" -> "text/html"; "epub" -> "application/epub+zip"; "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        else -> "application/octet-stream"
    }

    fun hash(s: String): String = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
}

/**
 * Rewrites a vault note's links for Rhylotic: pictures and files point at their copies in the
 * app's store (`att:<id>`), and links to notes by path become links by title (the way Rhylotic
 * links), keeping headings, block ids and aliases. Links inside code are left as written, and a
 * link to something not in the vault is left exactly as it was.
 */
class VaultLinks(notePaths: Collection<String>, attachmentIds: Map<String, String>) {
    private val notesByPath = notePaths.associateBy { it.lowercase().substringBeforeLast('.') }
    private val notesByName = notePaths.groupBy { it.substringAfterLast('/').substringBeforeLast('.').lowercase() }
    private val attsByPath = attachmentIds.mapKeys { it.key.lowercase() }
    private val attsByName = attachmentIds.keys.groupBy { it.substringAfterLast('/').lowercase() }
    private val attPathOf = attachmentIds.keys.associateBy { it.lowercase() }

    private val wiki = Regex("""(!?)\[\[([^\]\n|#^]*)([#^][^\]\n|]*)?(\|[^\]\n]*)?]]""")
    private val mdLink = Regex("""(!?)\[([^\]\n]*)]\(\s*(<[^>\n]+>|[^)\s]+)(\s+"[^"\n]*")?\s*\)""")
    private val fence = Regex("""(^|\n)(```|~~~)[^\n]*\n[\s\S]*?(\n\2[^\n]*|$)""")
    private val inlineCode = Regex("`[^`\n]*`")

    /** The title a link target names, if it is a note of the vault ("Garden/North bed" → "North bed"). */
    private fun note(target: String, fromDir: String): String? {
        val t = target.trim().removeSuffix(".md").removeSuffix(".markdown").lowercase()
        if (t.isEmpty()) return null
        val path = notesByPath[join(fromDir, t)] ?: notesByPath[t] ?: notesByName[t.substringAfterLast('/')]?.minByOrNull { it.length }
        return path?.substringAfterLast('/')?.substringBeforeLast('.')
    }

    /** The attachment a link target names: beside the note, from the vault's top, or by its name anywhere (as Obsidian finds it). */
    private fun attachment(target: String, fromDir: String): Pair<String, String>? {
        val t = MarkdownVaultReader.clean(target.trim()).lowercase()
        if (t.isEmpty()) return null
        val key = listOf(joinPath(fromDir, target.trim()).lowercase(), t).firstOrNull { it in attsByPath }
            ?: attsByName[t.substringAfterLast('/')]?.minByOrNull { it.length }?.lowercase()
            ?: return null
        val path = attPathOf.getValue(key)
        return attsByPath.getValue(key) to path
    }

    private fun join(dir: String, t: String) = joinPath(dir, t).lowercase()

    private fun joinPath(dir: String, t: String): String {
        val parts = if (dir.isEmpty()) mutableListOf() else dir.split('/').toMutableList()
        for (seg in t.replace('\\', '/').split('/')) when (seg) { "", "." -> Unit; ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1); else -> parts += seg }
        return parts.joinToString("/")
    }

    private fun isImage(path: String) = MarkdownVaultReader.mimeOf(path).startsWith("image/")

    private fun fileLink(label: String, id: String, path: String): String {
        val mime = MarkdownVaultReader.mimeOf(path)
        val mark = if (mime.startsWith("audio/")) "🎙" else "📎"
        return "[$mark ${label.ifBlank { path.substringAfterLast('/') }}](att:$id)"
    }

    /** Obsidian's picture sizes (`|300`, `|300x200`) are pixels; Rhylotic's `|60` is a share of the page, so pixels are dropped. */
    private fun captionOf(alias: String): String {
        val a = alias.removePrefix("|").trim()
        return if (Regex("""^\d+(x\d+)?$""").matches(a)) "" else a.replace(Regex("""\|\s*\d{3,}(x\d+)?\s*$"""), "").trim()
    }

    fun rewrite(md: String, notePath: String): String {
        val dir = notePath.substringBeforeLast('/', "")
        val code = (fence.scan(md).map { it.range } + inlineCode.scan(md).map { it.range }).toList()
        fun inCode(r: IntRange) = code.any { r.first in it }
        val step1 = wiki.replace(md) { m ->
            if (inCode(m.range)) return@replace m.value
            val embed = m.groupValues[1] == "!"
            val target = m.groupValues[2].trim()
            val sub = m.groupValues[3]
            val alias = m.groupValues[4]
            val ext = MarkdownVaultReader.ext(target)
            val att = if (ext.isNotEmpty() && ext != "md") attachment(target, dir) else null
            when {
                att != null && embed && isImage(att.second) -> "![${captionOf(alias)}](att:${att.first})"
                att != null -> fileLink(alias.removePrefix("|").trim(), att.first, att.second)
                else -> {
                    val title = note(target, dir) ?: target.substringAfterLast('/').removeSuffix(".md").ifEmpty { return@replace m.value }
                    "${m.groupValues[1]}[[$title$sub$alias]]"
                }
            }
        }
        val code2 = (fence.scan(step1).map { it.range } + inlineCode.scan(step1).map { it.range }).toList()
        return mdLink.replace(step1) { m ->
            if (code2.any { m.range.first in it }) return@replace m.value
            val raw = m.groupValues[3].removePrefix("<").removeSuffix(">")
            if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(raw) || raw.startsWith("#")) return@replace m.value
            val target = runCatching { java.net.URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8") }.getOrDefault(raw).substringBefore('#')
            val anchor = raw.substringAfter('#', "").let { if (it.isEmpty()) "" else "#" + runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            val embed = m.groupValues[1] == "!"
            val label = m.groupValues[2]
            val ext = MarkdownVaultReader.ext(target)
            if (ext == "md" || ext == "markdown" || ext.isEmpty()) {
                val title = note(target, dir) ?: return@replace m.value
                if (embed) "![[$title$anchor]]" else if (label.isBlank() || label.equals(title, ignoreCase = true)) "[[$title$anchor]]" else "[[$title$anchor|$label]]"
            } else {
                val (id, path) = attachment(target, dir) ?: return@replace m.value
                if (embed) "![${captionOf(label)}](att:$id)" else if (isImage(path)) "[${label.ifBlank { path.substringAfterLast('/') }}](att:$id)" else fileLink(label, id, path)
            }
        }
    }
}
