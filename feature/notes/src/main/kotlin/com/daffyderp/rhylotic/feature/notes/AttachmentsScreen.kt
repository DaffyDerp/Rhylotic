package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.data.Attachment
import com.daffyderp.rhylotic.core.data.AttachmentLibrary
import com.daffyderp.rhylotic.core.data.AttachmentUse
import com.daffyderp.rhylotic.core.designsystem.EngravingArt
import com.daffyderp.rhylotic.core.designsystem.Engraving
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhySnackbarHost
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.imageFilter
import com.daffyderp.rhylotic.feature.notes.editor.Pictures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which attachments the manager lists. */
enum class AttachmentFilter(val label: String) { All("All"), Pictures("Pictures"), Recordings("Recordings"), Files("Files"), Unused("Unused") }

class AttachmentActions(
    val onBack: () -> Unit = {},
    val onOpen: (Attachment) -> Unit = {},
    val onRename: (Attachment, String) -> Unit = { _, _ -> },
    val onDelete: (AttachmentUse) -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    /** Leaves a note's own list for every attachment. */
    val onShowAll: () -> Unit = {},
)

/**
 * Settings → Storage → Attachments, or a note's More → Attachments: every picture, recording and
 * file kept in Rhylotic, with what it is, how big, and the notes that use it (tap one to open it);
 * open, rename and delete (Undo on the snackbar; the file goes only once the snackbar has gone).
 * Unused ones are flagged.
 */
@Composable
fun AttachmentsScreen(onBack: () -> Unit, onOpenNote: (String) -> Unit, noteId: String? = null) {
    val data = dataContainer()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    var reload by remember { mutableIntStateOf(0) }
    val library by produceState<AttachmentLibrary?>(null, reload) { value = data.storage.library() }
    var scopeNote by rememberSaveable { mutableStateOf(noteId) }
    val scopeTitle by produceState<String?>(null, scopeNote) { value = scopeNote?.let { data.notes.getNote(it)?.displayTitle } }
    val snackbar = remember { SnackbarHostState() }
    /** Deleted on screen but not yet on disk: Undo brings them back; the snackbar going (or leaving) deletes them. */
    val pending = remember { mutableStateListOf<String>() }
    fun commit(id: String) { if (pending.remove(id)) data.appScope.launch { data.attachments.delete(id); reload++ } }
    DisposableEffect(Unit) { onDispose { pending.toList().forEach { id -> pending.remove(id); data.appScope.launch { data.attachments.delete(id) } } } }
    val resolver = remember(data) {
        object : AttachmentResolver {
            override fun file(id: String) = data.attachments.file(id)
            override fun open(id: String) {
                val f = data.attachments.file(id) ?: return
                val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", f)
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                runCatching {
                    context.startActivity(
                        android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, mime)
                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure { scope.launch { snackbar.showSnackbar("No app on this phone opens ${typeLabel(data.attachments.get(id) ?: return@launch)} files.", withDismissAction = true) } }
            }
        }
    }
    val shown = library?.let { lib -> lib.copy(items = lib.items.filter { it.attachment.id !in pending }) }
    AttachmentsContent(
        library = shown,
        scopeNote = scopeNote?.let { it to (scopeTitle ?: "this note") },
        resolver = resolver,
        snackbar = snackbar,
        actions = AttachmentActions(
            onBack = onBack,
            onOpen = { resolver.open(it.id) },
            onRename = { a, name -> scope.launch { data.attachments.rename(a.id, name); reload++ } },
            onDelete = { use ->
                val id = use.attachment.id
                // One deletion at a time on the snackbar: the one showing goes for good as the next is made.
                snackbar.currentSnackbarData?.dismiss()
                pending += id
                scope.launch {
                    val used = use.notes.count { !it.trashed }
                    val r = snackbar.showSnackbar(
                        "Deleted “${use.attachment.name}”" + if (used > 0) (if (used == 1) " · 1 note used it" else " · $used notes used it") else "",
                        actionLabel = "Undo", withDismissAction = true, duration = androidx.compose.material3.SnackbarDuration.Long,
                    )
                    if (r == SnackbarResult.ActionPerformed) pending.remove(id) else commit(id)
                }
            },
            onOpenNote = onOpenNote,
            onShowAll = { scopeNote = null },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AttachmentsContent(
    library: AttachmentLibrary?,
    scopeNote: Pair<String, String>? = null,
    resolver: AttachmentResolver? = null,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    actions: AttachmentActions = AttachmentActions(),
    initialFilter: AttachmentFilter = AttachmentFilter.All,
    initialRenaming: String? = null,
) {
    val s = Rhy.spacing
    val pal = Rhy.palette
    var filter by rememberSaveable { mutableStateOf(initialFilter) }
    var renaming by rememberSaveable { mutableStateOf(initialRenaming) }
    RhyScaffold(
        snackbarHost = { RhySnackbarHost(snackbar) },
        topBar = {
            RhyTopBar(
                title = { Text("Attachments") },
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        if (library == null) { LoadingState(Modifier.padding(padding)); return@RhyScaffold }
        val inScope = if (scopeNote == null) library.items else library.items.filter { u -> u.notes.any { it.id == scopeNote.first } }
        val unusedIds = library.unused().map { it.attachment.id }.toSet()
        val listed = inScope.filter { u ->
            val m = u.attachment.mime
            when (filter) {
                AttachmentFilter.All -> true
                AttachmentFilter.Pictures -> m.startsWith("image/")
                AttachmentFilter.Recordings -> m.startsWith("audio/")
                AttachmentFilter.Files -> !m.startsWith("image/") && !m.startsWith("audio/")
                AttachmentFilter.Unused -> u.attachment.id in unusedIds
            }
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize().testTag("attachments-list"), contentPadding = PaddingValues(bottom = s.xxl)) {
            item(key = "head") {
                Column(Modifier.padding(horizontal = s.gutter).padding(top = s.xs, bottom = s.sm), verticalArrangement = Arrangement.spacedBy(s.sm)) {
                    DotLine(
                        listOf(plural(inScope.size, "attachment"), sizeText(inScope.sumOf { it.attachment.size }), if (scopeNote == null && unusedIds.isNotEmpty()) "${unusedIds.size} unused" else ""),
                        style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = pal.inkSoft, modifier = Modifier.testTag("attachments-summary"),
                    )
                    if (scopeNote != null) {
                        // The note's own attachments: a chosen chip naming it, × to see every attachment.
                        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                            // The name gives way (two lines, then an ellipsis) so the × always stays in the chip.
                            val room = (maxWidth - 64.dp).coerceAtLeast(48.dp)
                            RhyChip(
                                selected = true, onClick = actions.onShowAll,
                                label = { Text("In “${scopeNote.second}”", maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = room)) },
                                trailingIcon = { Icon(RhyIcons.Close, contentDescription = "Show every attachment", modifier = Modifier.size(16.dp)) },
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                        AttachmentFilter.entries.forEach { f ->
                            val n = when (f) { AttachmentFilter.Unused -> inScope.count { it.attachment.id in unusedIds }; else -> null }
                            if (f == AttachmentFilter.Unused && n == 0 && filter != f) return@forEach
                            RhyChip(selected = filter == f, onClick = { filter = f }, label = { Text(if (n != null) "${f.label} · $n" else f.label, maxLines = 1) })
                        }
                    }
                    if (library.lockedUnchecked > 0) Text(
                        "Open your locked notes (Settings → Locks) to see whether they use any of these; until then none is called unused.",
                        style = Rhy.type.caption, color = pal.inkSoft,
                    )
                }
            }
            if (listed.isEmpty()) item(key = "empty") {
                Column(Modifier.fillMaxWidth().padding(horizontal = s.xxl, vertical = s.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(s.md)) {
                    EngravingArt(Engraving.Inkwell, Modifier.size(if (com.daffyderp.rhylotic.core.designsystem.largeText()) 96.dp else 140.dp))
                    Text(
                        when { inScope.isEmpty() && scopeNote != null -> "No attachments in this note"; inScope.isEmpty() -> "No attachments yet"; else -> "None of these" },
                        style = MaterialTheme.typography.headlineSmall, color = pal.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Text(
                        if (inScope.isEmpty()) "Pictures, recordings and files you add to notes are kept here, with the notes that use them." else "Nothing here matches “${filter.label}”.",
                        style = Rhy.type.caption, color = pal.inkSoft, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    if (inScope.isEmpty()) com.daffyderp.rhylotic.core.designsystem.RhyTip("Hold New note and choose Photo or Voice note, or share a picture or file into Rhylotic from another app.")
                }
            }
            items(listed, key = { it.attachment.id }) { use ->
                AttachmentCard(
                    use, unused = use.attachment.id in unusedIds, resolver = resolver, actions = actions,
                    renaming = renaming == use.attachment.id, onRename = { renaming = if (it) use.attachment.id else null },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttachmentCard(use: AttachmentUse, unused: Boolean, resolver: AttachmentResolver?, actions: AttachmentActions, renaming: Boolean, onRename: (Boolean) -> Unit) {
    val s = Rhy.spacing
    val pal = Rhy.palette
    val a = use.attachment
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.cardGap / 2)
            .raisedSurface(pal, RhyShapes.card).clip(RhyShapes.card)
            .testTag("attachment-${a.id}"),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Open") { actions.onOpen(a) }
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Rename") { onRename(true); true },
                        CustomAccessibilityAction("Delete") { actions.onDelete(use); true },
                    )
                }
                .padding(start = s.md, top = s.md, bottom = if (renaming) s.xs else s.sm),
            verticalAlignment = Alignment.Top,
        ) {
            Thumbnail(a, resolver)
            Column(Modifier.weight(1f).padding(start = s.md), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(a.name, style = MaterialTheme.typography.titleMedium, color = pal.ink, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("attachment-name"))
                // What it is, how big, when: one small-caps line, breaking only between its parts.
                DotLine(listOf(typeLabel(a), sizeText(a.size), dateText(a.createdAt)), style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = pal.inkSoft)
                if (unused) {
                    // Flagged quietly: a sunken tag, not an alarm (nothing is wrong; it just isn't used).
                    Text(
                        "Unused", style = Rhy.type.meta, color = pal.ink,
                        modifier = Modifier.padding(top = 2.dp).background(pal.sunken, RhyShapes.small).padding(horizontal = 8.dp, vertical = 2.dp).testTag("attachment-unused"),
                    )
                } else if (use.notes.isEmpty() && use.inVersions) {
                    Text("Only in a saved version of a note", style = Rhy.type.caption, color = pal.inkSoft)
                }
                if (use.notes.isNotEmpty() && !renaming) {
                    // Where it is used: each note by name, a row to open it.
                    Text("Used in", style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.padding(top = s.xs))
                    use.notes.forEach { n ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RhyShapes.small)
                                .clickable(onClickLabel = "Open note") { actions.onOpenNote(n.id) }
                                .testTag("used-in-${n.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(RhyIcons.Note, contentDescription = null, tint = pal.inkSoft, modifier = Modifier.size(18.dp))
                            Text(
                                if (n.trashed) "${n.title} (in the trash)" else n.title,
                                style = MaterialTheme.typography.bodyMedium, color = if (n.trashed) pal.inkSoft else pal.ink,
                                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = s.sm),
                            )
                        }
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.semantics { contentDescription = "Options for ${a.name}" }) { Icon(RhyIcons.More, contentDescription = null) }
                RhyDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    RhyMenuItem("Open", onClick = { menu = false; actions.onOpen(a) })
                    RhyMenuItem("Rename…", onClick = { menu = false; onRename(true) })
                    RhyMenuItem("Delete", danger = true, onClick = { menu = false; actions.onDelete(use) })
                }
            }
        }
        if (renaming) RenameSlip(a.name, onCancel = { onRename(false) }, onRename = { actions.onRename(a, it); onRename(false) })

    }
}

/** Renaming in place: the name in a field, Cancel and Rename under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RenameSlip(current: String, onCancel: () -> Unit, onRename: (String) -> Unit) {
    val s = Rhy.spacing
    var text by rememberSaveable { mutableStateOf(current) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val ok = text.isNotBlank() && text.trim() != current
    Column(Modifier.fillMaxWidth().padding(horizontal = s.md).padding(bottom = s.xs).testTag("attachment-rename")) {
        RhyTextField(
            value = text, onValueChange = { text = it.replace("\n", " ").take(200) },
            label = { Text("Name") }, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (ok) onRename(text.trim()) }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("attachment-rename-field"),
        )
        FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.End) {
            RhyTextButton(onClick = onCancel, contentColor = Rhy.palette.ink) { Text("Cancel", maxLines = 1, softWrap = false) }
            RhyTextButton(onClick = { onRename(text.trim()) }, enabled = ok) { Text("Rename", maxLines = 1, softWrap = false) }
        }
    }
}

/** A picture as a small square crop; anything else as its glyph on the sunken well. */
@Composable
private fun Thumbnail(a: Attachment, resolver: AttachmentResolver?) {
    val pal = Rhy.palette
    val px = with(LocalDensity.current) { 56.dp.roundToPx() }
    val inspection = LocalInspectionMode.current
    // A damaged picture shows the glyph instead.
    val bitmap by produceState(if (inspection && a.isImage) resolver?.file(a.id)?.let { runCatching { Pictures.decode(it, px * 2) }.getOrNull() } else null, a.id) {
        if (value == null && a.isImage) value = withContext(Dispatchers.IO) { resolver?.file(a.id)?.let { f -> runCatching { Pictures.load("thumb:${a.id}", f, px * 2) }.getOrNull() } }
    }
    Box(Modifier.size(56.dp).clip(RhyShapes.control).background(pal.sunken), contentAlignment = Alignment.Center) {
        val b = bitmap
        if (b != null) Image(b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(), colorFilter = pal.imageFilter()) // Lamplight dims pictures, as everywhere
        else Icon(
            when { a.isImage -> RhyIcons.Image; a.mime.startsWith("audio/") -> RhyIcons.Mic; else -> RhyIcons.Note },
            contentDescription = null, tint = pal.inkSoft, modifier = Modifier.size(24.dp),
        )
    }
}

/** "PNG picture", "Recording", "PDF", "Markdown file". */
fun typeLabel(a: Attachment): String {
    val ext = a.name.substringAfterLast('.', "").uppercase().takeIf { it.length in 1..5 }
    return when {
        a.mime.startsWith("image/") -> (ext ?: a.mime.substringAfter('/').uppercase()) + " picture"
        a.mime.startsWith("audio/") -> "Recording"
        a.mime == "application/pdf" -> "PDF"
        a.mime.startsWith("video/") -> "Video"
        ext != null -> "$ext file"
        else -> "File"
    }
}

private val DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
private fun dateText(at: Long) = DAY.format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
private fun plural(n: Int, word: String) = "%,d %s".format(n, if (n == 1) word else word + "s")
