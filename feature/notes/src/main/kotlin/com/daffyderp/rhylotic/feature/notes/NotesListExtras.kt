package com.daffyderp.rhylotic.feature.notes

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import com.daffyderp.rhylotic.core.data.DataContainer
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.scan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** "1 note", "3 notes". */
internal fun notesCount(n: Int) = if (n == 1) "1 note" else "%,d notes".format(n)

/** Where something went, in words: a folder's path, or "the top level". */
internal fun folderLabel(id: String?, folders: List<Folder>): String =
    id?.let { f -> folders.firstOrNull { it.id == f }?.let { "“${folderPath(it, folders)}”" } } ?: "the top level"

/**
 * Where a folder can be moved: the top level (unless it is there already) and every folder that
 * isn't itself, one inside it, or its parent now; by path, alphabetically.
 */
internal fun folderMoveTargets(folder: Folder, folders: List<Folder>): List<Pair<String?, String>> {
    val own = descendants(folder.id, folders)
    val inside = folders.filter { it.id !in own && it.id != folder.parentId }
        .map { it.id to folderPath(it, folders) }.sortedBy { it.second.lowercase() }
    return (if (folder.parentId != null) listOf<Pair<String?, String>>(null to "Top level") else emptyList()) + inside
}

/**
 * Markdown files in a zip: each note a `.md` file in its folders' path, its pictures and files in
 * `attachments/` with the note's links pointing there. Locked notes stay out: their words are
 * sealed and never leave the app in plain text.
 */
object MarkdownZip {
    data class Result(val file: File, val written: Int, val skippedLocked: Int)

    suspend fun write(data: DataContainer, ids: List<String>, out: File): Result = withContext(Dispatchers.IO) {
        val folders = data.notes.folderList.first()
        var written = 0; var locked = 0
        val usedPaths = HashSet<String>()
        val attachmentNames = HashMap<String, String>()
        val usedAttachmentNames = HashSet<String>()
        out.parentFile?.mkdirs()
        ZipOutputStream(out.outputStream().buffered()).use { zip ->
            for (id in ids) {
                val note = data.notes.getNote(id) ?: continue
                if (note.locked) { locked++; continue }
                val dir = note.folderId?.let { f -> folders.firstOrNull { it.id == f } }?.let { folderPath(it, folders).split(" / ").joinToString("/") { safeName(it) } + "/" }.orEmpty()
                val path = unique(dir + safeName(note.displayTitle), ".md", usedPaths)
                var body = note.body
                for (att in ATT.scan(note.body).map { it.groupValues[1] }.distinct().toList()) {
                    val name = attachmentNames[att] ?: run {
                        val a = data.attachments.get(att) ?: return@run null
                        val f = data.attachments.file(att) ?: return@run null
                        val n = unique("attachments/" + safeName(a.name.substringBeforeLast('.', a.name)), a.name.substringAfterLast('.', "").let { if (it.isEmpty() || it == a.name) "" else ".$it" }, usedAttachmentNames)
                        zip.putNextEntry(ZipEntry(n)); f.inputStream().use { it.copyTo(zip) }; zip.closeEntry()
                        n.also { attachmentNames[att] = it }
                    } ?: continue
                    // From the note's own folder up to the zip's top, then into attachments/.
                    val up = "../".repeat(dir.count { it == '/' })
                    body = body.replace("att:$att", (up + name).replace(" ", "%20"))
                }
                zip.putNextEntry(ZipEntry(path))
                zip.write(body.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                written++
            }
        }
        Result(out, written, locked)
    }

    private val ATT = Regex("""att:([\w.-]+)""")

    /** A file or folder name that works on every system: no slashes or reserved marks, not empty, not too long. */
    internal fun safeName(name: String): String =
        name.replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "-").trim().trimEnd('.').take(120).ifBlank { "Untitled" }

    private fun unique(stem: String, ext: String, used: MutableSet<String>): String {
        var candidate = stem + ext
        var n = 2
        while (!used.add(candidate.lowercase())) candidate = "$stem ($n)$ext".also { n++ }
        return candidate
    }
}

/** Selection → More → Export as Markdown…: the zip through the share sheet, and a word on the slip. */
internal suspend fun exportNotes(context: Context, data: DataContainer, ids: List<String>, snackbar: SnackbarHostState) {
    val out = File(context.cacheDir, "exports").resolve(if (ids.size == 1) "Rhylotic note.zip" else "Rhylotic notes.zip")
    val r = MarkdownZip.write(data, ids, out)
    if (r.written == 0) { snackbar.tell(if (r.skippedLocked > 0) "Locked notes aren't exported: unlock them first" else "Nothing to export"); return }
    ShareOut.file(context, r.file, "application/zip", subject = if (r.written == 1) "1 note from Rhylotic" else "${r.written} notes from Rhylotic", chooserTitle = "Export notes")
    snackbar.tell("Exported ${notesCount(r.written)} as Markdown" + if (r.skippedLocked > 0) "; ${notesCount(r.skippedLocked)} locked left out" else "")
}

/**
 * Locking the chosen notes: with the lock open it asks only whether to hide titles; otherwise it
 * asks for the password (or to choose one, the first time). Undo takes the locks off again.
 */
@Composable
internal fun LockManyDialog(ids: List<String>, snackbar: SnackbarHostState, scope: kotlinx.coroutines.CoroutineScope, onDone: () -> Unit) {
    val data = dataContainer()
    // [scope] is the list's: the dialog goes as soon as the notes are locked, its Undo must not go with it.
    LockDialog(
        setUp = data.locks.isSetUp, open = data.locks.isOpen, count = ids.size,
        onLock = { hide, password, result ->
            scope.launch {
                val l = data.locks
                when {
                    !l.isSetUp -> { if (password == null || password.size < 4) return@launch result("Choose a password of at least 4 characters."); l.setUp(password) }
                    !l.isOpen -> if (password == null || !l.open(password)) return@launch result("That isn't the lock password.")
                }
                password?.fill(' ')
                val done = ids.filter { l.lock(it, hide) }
                result(null)
                if (done.isEmpty()) snackbar.tell("Those notes are locked already")
                else snackbar.offerUndo("Locked ${notesCount(done.size)}") { data.appScope.launch { done.forEach { l.unlock(it) } } }
            }
        },
        onDismiss = onDone,
    )
}

/** Handing files and text to other apps through the Android share sheet, files through the FileProvider. */
object ShareOut {
    fun file(context: Context, file: File, mime: String, subject: String, chooserTitle: String) {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(android.content.Intent.EXTRA_STREAM, uri)
            .putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(file.name, uri)
        start(context, android.content.Intent.createChooser(send, chooserTitle).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    fun text(context: Context, text: String, subject: String, chooserTitle: String) {
        val send = android.content.Intent(android.content.Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, text)
            .putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
        start(context, android.content.Intent.createChooser(send, chooserTitle))
    }

    private fun start(context: Context, chooser: android.content.Intent) {
        if (context !is android.app.Activity) chooser.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}

/**
 * Tagging the chosen notes, on a slip above the selection dock: the tag (spaces become hyphens),
 * the library's tags that start with what is typed as chips, Cancel and Add tag.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun TagSlip(count: Int, known: List<String>, onCancel: () -> Unit, onTag: (String) -> Unit) {
    val s = com.daffyderp.rhylotic.core.designsystem.Rhy.spacing
    val p = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    var tag by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val clean = tag.trim().removePrefix("#")
    val matches = known.filter { clean.isEmpty() || (it.startsWith(clean, ignoreCase = true) && !it.equals(clean, ignoreCase = true)) }.take(6)
    androidx.compose.foundation.layout.Column(
        androidx.compose.ui.Modifier.fillMaxWidth()
            .padding(horizontal = s.gutter, vertical = s.xs)
            .raisedSurface(p, com.daffyderp.rhylotic.core.designsystem.RhyShapes.control).clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control)
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("tag-slip"),
    ) {
        androidx.compose.material3.Text(if (count == 1) "Tag 1 note" else "Tag $count notes", style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.meta, color = p.inkSoft)
        com.daffyderp.rhylotic.core.designsystem.RhyTextField(
            value = tag, onValueChange = { tag = it.replace("\n", "").replace(' ', '-').take(80) },
            label = { androidx.compose.material3.Text("Tag") }, prefix = { androidx.compose.material3.Text("#") }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (clean.isNotEmpty()) onTag(clean) }),
            modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(top = s.xs, end = s.sm).focusRequester(focus).testTag("tag-slip-field"),
        )
        if (matches.isNotEmpty()) androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(s.sm),
            modifier = androidx.compose.ui.Modifier.padding(top = s.xs, end = s.sm),
        ) {
            matches.forEach { t ->
                com.daffyderp.rhylotic.core.designsystem.RhyChip(selected = false, onClick = { onTag(t) }, label = { androidx.compose.material3.Text("#$t", maxLines = 1) },
                    modifier = androidx.compose.ui.Modifier.heightIn(min = 48.dp))
            }
        }
        androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.End)) {
            com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = onCancel, contentColor = p.ink) { androidx.compose.material3.Text("Cancel", maxLines = 1, softWrap = false) }
            com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = { onTag(clean) }, enabled = clean.isNotEmpty()) { androidx.compose.material3.Text("Add tag", maxLines = 1, softWrap = false) }
        }
    }
}
