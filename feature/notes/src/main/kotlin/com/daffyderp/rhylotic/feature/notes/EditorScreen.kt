package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.graphics.asAndroidBitmap
import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySheet
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import androidx.compose.animation.togetherWith
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.offset
import com.daffyderp.rhylotic.core.designsystem.sharedElement
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.NoteVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import java.text.DateFormat
import java.util.Date

class EditorActions(
    val onBack: () -> Unit = {},
    /** Depth (NoteDepthSlips.kt): star, archive, a named snapshot, naming a kept version, an appearance shown while chosen, statuses in use. */
    val onFavorite: (Boolean) -> Unit = {},
    val onArchive: (Boolean) -> Unit = {},
    val onSnapshot: (String) -> Unit = {},
    val onNameVersion: (Long, String) -> Unit = { _, _ -> },
    val onAppearancePreview: (com.daffyderp.rhylotic.core.model.NoteAppearance?) -> Unit = {},
    val statuses: suspend () -> List<String> = { emptyList() },
    /** Margin comments: add (quote, where, text), edit, resolve or reopen, delete, and note where its words moved. */
    val onAddComment: (quote: String, start: Int, body: String) -> Unit = { _, _, _ -> },
    val onEditComment: (id: Long, body: String) -> Unit = { _, _ -> },
    val onResolveComment: (id: Long, resolved: Boolean) -> Unit = { _, _ -> },
    val onDeleteComment: (id: Long) -> Unit = {},
    val onCommentMoved: (id: Long, start: Int) -> Unit = { _, _ -> },
    /** Ctrl+N: a new note. */
    val onNewNote: () -> Unit = {},
    /** Ctrl+Shift+F: search every note. */
    val onSearchAll: () -> Unit = {},
    /** Ctrl+P: the quick switcher. */
    val onQuickSwitch: () -> Unit = {},
    /** Ctrl+D: today's daily note. */
    val onToday: () -> Unit = {},
    /** Links an unlinked mention in another note (by that note, where, this note's title). */
    val onLinkMention: (noteId: String, range: IntRange) -> Unit = { _, _ -> },
    val onTitle: (String) -> Unit = {},
    val onBody: (String) -> Unit = {},
    /** A change made all at once (Replace all, a section moved): saved now, the text before it kept as a version. */
    val onBodyKeepingVersion: (String) -> Unit = onBody,
    val onFormatted: (Boolean) -> Unit = {},
    val onTogglePin: () -> Unit = {},
    val onTrash: () -> Unit = {},
    val onWikiLink: (String) -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    val onRestoreVersion: (NoteVersion) -> Unit = {},
    val onAddTag: (String) -> Unit = {},
    val onRemoveTag: (String) -> Unit = {},
    val onPickCover: () -> Unit = {},
    val onShowInWeb: () -> Unit = {},
    /** The note's attachments in the attachments manager. */
    val onOpenAttachments: () -> Unit = {},
    val onSaveAsTemplate: () -> Unit = {},
    val onPrint: () -> Unit = {},
    /** More → Share…: the note as text, a Markdown file, a PDF or a picture, through the share sheet. */
    val onShare: ((ShareFormat) -> Unit)? = null,
    /** More → Open beside…: another note next to this one (split view); null where there's no room for it. */
    val onOpenBeside: (() -> Unit)? = null,
    val onUnlock: (CharArray) -> Unit = {},
    val onFingerprint: () -> Unit = {},
    val onLock: (Boolean, CharArray?, (String?) -> Unit) -> Unit = { _, _, _ -> },
    val onRemoveLock: () -> Unit = {},
    /** Vault set up, vault open, fingerprint available. */
    val vault: () -> Triple<Boolean, Boolean, Boolean> = { Triple(false, false, false) },
    val onPickFieldPicture: (com.daffyderp.rhylotic.core.model.CollectionField) -> Unit = {},
    val onRemoveCover: () -> Unit = {},
    /**
     * The Insert menu's picture, photo and file: opens the system's picker (or camera), keeps what
     * comes back as an attachment and hands back the Markdown for it. Null where there is no
     * storage (previews), and those items are not offered.
     */
    val onPick: ((kind: PickKind, done: (markdown: String) -> Unit) -> Unit)? = null,
    /** Keeps bytes as an attachment under [id] (a recording, a sketch and its strokes). */
    val storeAttachment: (suspend (id: String, name: String, mime: String, bytes: ByteArray) -> Unit)? = null,
    /** The templates a snippet can come from: yours, then the starters. */
    val templates: suspend () -> List<com.daffyderp.rhylotic.core.model.NoteTemplate> = { emptyList() },
    /** The note info panel's folder path and attachment details. */
    val whereabouts: suspend (folderId: String?, attachmentIds: List<String>) -> NoteWhereabouts = { _, _ -> NoteWhereabouts(emptyList(), emptyList()) },
    /** "Search for it" in the selection menu: search every note for these words. */
    val onSearchFor: (String) -> Unit = {},
    /** Titles for `[[` autocomplete. */
    val suggestTitles: suspend (String) -> List<String> = { emptyList() },
    /** The note is being left (or the app stopped): whether it was being written, and where its cursor was. */
    val onLeave: (writing: Boolean, cursor: Int) -> Unit = { _, _ -> },
)

@Composable
fun EditorScreen(
    noteId: String,
    isNew: Boolean,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
    onShowInWeb: () -> Unit = {},
    /** This note's attachments, in the attachments manager. */
    onOpenAttachments: () -> Unit = {},
    /** Where the cursor starts in a note just made from a template. */
    startCursor: Int? = null,
    /** A word to find and highlight as the note opens (from a search result). */
    find: String? = null,
    /** Opens a note just created (Ctrl+N), as a new note. */
    onCreateNote: (String) -> Unit = onOpenNote,
    /** Ctrl+Shift+F: search every note. */
    onSearchAll: () -> Unit = {},
    onQuickSwitch: () -> Unit = {},
    /** Opens a note showing [find] (a linked heading or block). */
    onOpenNoteAt: (id: String, find: String) -> Unit = { id, _ -> onOpenNote(id) },
    /** Search every note for these words (the selection menu's "Search for it"). */
    onSearchFor: (String) -> Unit = { onSearchAll() },
    /** More → Open beside…: pick a note to read or write next to this one; null hides the row. */
    onOpenBeside: (() -> Unit)? = null,
) {
    val data = dataContainer()
    val placeContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    // Left while writing last time: open for writing, the cursor where it was (not when a search or a template says where).
    val leftAt = remember(noteId) { if (find == null && startCursor == null && !isNew) NotePlaces.writingAt(placeContext, noteId) else null }
    val vm: EditorViewModel = viewModel(key = "editor-$noteId") { EditorViewModel(noteId, isNew, data.notes, data.appScope, data.locks, openWriting = leftAt != null) }
    val state by vm.state.collectAsStateWithLifecycle()
    val backlinks by vm.backlinks.collectAsState(initial = emptyList())
    val versions by vm.versions.collectAsState(initial = emptyList())
    val comments by remember(noteId) { data.comments.observe(noteId) }.collectAsState(initial = emptyList())
    // Unlinked mentions, looked up again when the title changes or one is linked.
    var mentionsVersion by remember { mutableStateOf(0) }
    val mentions by androidx.compose.runtime.produceState(emptyList<com.daffyderp.rhylotic.core.data.NotesRepository.Mention>(), state.title, mentionsVersion, state.isLocked) {
        value = if (state.isLocked || state.title.isBlank()) emptyList() else data.notes.unlinkedMentions(state.title, noteId)
    }
    val knownTags by data.notes.tagCounts.collectAsState(initial = emptyList())
    val dailyDays by data.notes.dailyNotes.collectAsState(initial = emptyMap())
    // Main.immediate: work that suspends on the database must resume on the main thread before it navigates or touches UI state.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    /**
     * Follows `[[Title]]`, `[[Title#Heading]]` or `[[Title#^block]]`: a missing note is made (by its
     * title, never with the anchor in it); an anchor opens the note at those words.
     */
    suspend fun openLink(target: String) {
        val title = target.substringBefore('#').trim()
        val anchor = target.substringAfter('#', "").trim()
        val id = vm.resolveLink(title)
        if (anchor.isEmpty()) { onOpenNote(id); return }
        val body = data.notes.getNote(id)?.body.orEmpty()
        val words = if (anchor.startsWith("^")) com.daffyderp.rhylotic.core.model.BlockRefs.block(body, anchor.drop(1)) else anchor
        val find = words?.let { w -> Markdown.preview(w, 400).split(Regex("\\s+")).filter { it.isNotBlank() }.take(6).joinToString(" ") }
        if (find.isNullOrBlank()) onOpenNote(id) else onOpenNoteAt(id, find)
    }

    DisposableEffect(Unit) { onDispose { vm.flush() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.saveNow() }
    // Back from the background after the vault re-locked: hide the text again.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (vm.state.value.isLocked && !data.locks.isOpen) vm.reloadLocked() }
    // Leaving: links to the note follow a new title (no question asked), then back.
    val leave: () -> Unit = {
        scope.launch {
            vm.linksFollowTitle()
            onBack()
        }
    }
    BackHandler { leave() }

    val context = androidx.compose.ui.platform.LocalContext.current
    val sharePalette = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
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
                            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    )
                }
            }
        }
    }
    val collection by remember(state.note?.folderId) { data.collections.collectionForFolder(state.note?.folderId) }.collectAsState(initial = null)
    // A note of a manuscript with a research folder: the research notes (not this one), read on demand.
    val researchNotes by remember(state.note?.folderId) { data.manuscripts.research(state.note?.folderId) }.collectAsState(initial = null)
    val research = remember(researchNotes, noteId) {
        researchNotes?.filter { it.id != noteId }?.let { list -> ResearchShelf(list) { id -> data.notes.getNote(id)?.takeIf { !it.locked }?.body } }
    }
    // The photo picker serves the cover and picture fields; this says which asked.
    var pictureFor by remember { mutableStateOf<com.daffyderp.rhylotic.core.model.CollectionField?>(null) }
    val pickCover = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        val forField = pictureFor.also { pictureFor = null }
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } } ?: return@launch
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            val id = java.util.UUID.randomUUID().toString()
            data.attachments.put(id, "cover." + (android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"), mime, System.currentTimeMillis(), bytes)
            val body = vm.state.value.body
            vm.setBody(if (forField != null) com.daffyderp.rhylotic.core.model.Props.write(body, forField.key, com.daffyderp.rhylotic.core.model.PropValue.One("att:$id")) else Markdown.setCover(body, "att:$id"))
        }
    }
    // The Insert menu's picture, photo and file: each kept as an attachment, its Markdown handed back.
    var pickDone by remember { mutableStateOf<((String) -> Unit)?>(null) }
    fun keep(uri: android.net.Uri?, kind: PickKind) {
        val done = pickDone.also { pickDone = null }
        if (uri == null || done == null) return
        scope.launch {
            val picked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val cr = context.contentResolver
                    val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                    val mime = cr.getType(uri) ?: if (kind == PickKind.FILE) "application/octet-stream" else "image/jpeg"
                    val name = runCatching { cr.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull()
                        ?: uri.lastPathSegment?.substringAfterLast('/') ?: "File"
                    Triple(name, mime, bytes)
                }.getOrNull()
            } ?: return@launch
            val (name, mime, bytes) = picked
            val id = java.util.UUID.randomUUID().toString()
            data.attachments.put(id, name, mime, System.currentTimeMillis(), bytes)
            done(InsertMarkdown.attachment(kind, name, mime, id))
        }
    }
    val pickImage = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { keep(it, PickKind.IMAGE) }
    val pickFile = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { keep(it, PickKind.FILE) }
    val photoFile = remember { java.io.File(context.cacheDir, "exports/insert-photo.jpg") }
    val takePhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        if (ok && photoFile.length() > 0) keep(android.net.Uri.fromFile(photoFile), PickKind.CAMERA) else pickDone = null
    }
    val lookup = remember(data) {
        // A locked note embeds as a locked card: its text stays sealed even when shown inside another note.
        NoteLookup { title -> data.notes.idForTitle(title)?.let { data.notes.getNote(it) }?.let { EmbeddedNoteText(it.title, if (it.locked) "🔒 This note is locked." else it.body) } }
    }
    // The note's own font, size and width (More → Appearance), or the one being chosen.
    var appearancePreview by remember { mutableStateOf<com.daffyderp.rhylotic.core.model.NoteAppearance?>(null) }
    val noteFrontMatter = remember(state.body) { Markdown.frontMatterBlock(state.body) }
    val appearance = remember(noteFrontMatter) { com.daffyderp.rhylotic.core.model.NoteLooks.appearance(noteFrontMatter + "\n") }
    androidx.compose.runtime.CompositionLocalProvider(LocalAttachments provides resolver, LocalNoteLookup provides lookup) {
    // The page the tapped note card grows into (DESIGN.md §7).
    androidx.compose.foundation.layout.Box(Modifier.sharedElement(com.daffyderp.rhylotic.core.designsystem.SharedKeys.note(noteId))) {
      com.daffyderp.rhylotic.core.designsystem.NoteAppearanceScope(appearancePreview ?: appearance) {
        EditorContent(
            state = state,
            backlinks = backlinks,
            versions = versions,
            knownTags = knownTags.map { it.tag },
            initialCursor = startCursor ?: leftAt,
            collection = collection,
            research = research,
            initialFind = find,
            // A note just made with New note opens with its title ready to type in (keyboard up).
            focusTitle = isNew && startCursor == null,
            comments = comments,
            mentions = mentions,
            daily = DailyInfo(java.time.LocalDate.now(), dailyDays.keys) { d ->
                // Another day: its note, made if needed. Opened as a page on top, so Back returns here.
                scope.launch { onOpenNote(data.notes.dailyNote(d)) }
            },
            actions = EditorActions(
                onFavorite = { on -> scope.launch { vm.setFavorite(on) } },
                onArchive = { on ->
                    scope.launch {
                        vm.setArchived(on)
                        if (on) {
                            val title = vm.state.value.title.ifBlank { "Untitled" }
                            DepthUndo.post("Archived “$title”") { data.notes.unarchive(listOf(noteId)) }
                            leave()
                        }
                    }
                },
                onSnapshot = { name -> scope.launch { val s = vm.state.value; data.notes.snapshot(noteId, name, title = s.title, body = s.body) } },
                onNameVersion = { id, name -> scope.launch { data.notes.nameVersion(id, name) } },
                onAppearancePreview = { appearancePreview = it },
                statuses = { data.notes.statusCounts.first().map { it.tag } },
                onLeave = { writing, cursor ->
                    if (writing && !vm.state.value.isLocked) NotePlaces.leftWriting(placeContext, noteId, cursor) else NotePlaces.leftReading(placeContext, noteId)
                },
                onLinkMention = { id, r -> scope.launch { data.notes.linkMention(id, r, state.title); mentionsVersion++ } },
                onAddComment = { q, at, body -> scope.launch { data.comments.add(noteId, q, at, body) } },
                onEditComment = { id, body -> scope.launch { data.comments.edit(id, body) } },
                onResolveComment = { id, done -> scope.launch { if (done) data.comments.resolve(id) else data.comments.reopen(id) } },
                onDeleteComment = { id -> scope.launch { data.comments.delete(id) } },
                onCommentMoved = { id, at -> scope.launch { data.comments.moved(id, at) } },
                onPickFieldPicture = { f -> pictureFor = f; pickCover.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onBack = leave,
                onTitle = vm::setTitle,
                onBody = vm::setBody,
                onBodyKeepingVersion = vm::setBodyKeepingVersion,
                onFormatted = vm::setFormatted,
                onTogglePin = { scope.launch { vm.togglePin() } },
                onTrash = { scope.launch { vm.trash(); ListUndo.trashed(noteId, vm.state.value.title.ifBlank { "Untitled" }); onBack() } },
                onWikiLink = { target -> scope.launch { openLink(target) } },
                onOpenNote = onOpenNote,
                onRestoreVersion = vm::restoreVersion,
                onAddTag = vm::addTag,
                onRemoveTag = vm::removeTag,
                suggestTitles = { q -> data.notes.titlesMatching(q, excludeId = noteId) },
                onShowInWeb = onShowInWeb,
                onOpenAttachments = onOpenAttachments,
                onNewNote = { scope.launch { onCreateNote(data.notes.createNote()) } },
                onSearchAll = onSearchAll,
                onQuickSwitch = onQuickSwitch,
                onToday = { scope.launch { data.notes.dailyNote(java.time.LocalDate.now()).let { if (it != noteId) onOpenNote(it) } } },
                onUnlock = vm::unlockWith,
                onLock = vm::lock,
                onRemoveLock = vm::removeLock,
                vault = { Triple(data.locks.isSetUp, data.locks.isOpen, BiometricLock.enabled(data.locks) && BiometricLock.available(context)) },
                onFingerprint = {
                    (context as? androidx.fragment.app.FragmentActivity)?.let { act ->
                        BiometricLock.unlock(act, data.locks) { err -> if (err == null) vm.reloadLocked() else vm.showLockError(err) }
                    }
                },
                onPrint = {
                    val s = vm.state.value
                    (context as? android.app.Activity)?.let { NotePrinter.print(it, s.title, s.body, resolver) }
                },
                onShare = { format ->
                    val s = vm.state.value
                    scope.launch { NoteShare.share(context, s.title, s.body, format, pictures = { data.attachments.file(it) }, attachmentName = { data.attachments.get(it)?.name }, screen = sharePalette) }
                },
                onOpenBeside = onOpenBeside,
                onSaveAsTemplate = {
                    scope.launch {
                        vm.saveNow()
                        // The text on screen, not the last save: what you see is what becomes the template.
                        val s = vm.state.value
                        val n = s.note?.copy(title = s.title, body = s.body) ?: return@launch
                        onOpenNote(data.templates.saveAsTemplate(n))
                    }
                },
                onPickCover = { pickCover.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onRemoveCover = { vm.setBody(Markdown.setCover(state.body, null)) },
                onPick = { kind, done ->
                    pickDone = done
                    runCatching {
                        when (kind) {
                            PickKind.IMAGE -> pickImage.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                            PickKind.FILE -> pickFile.launch(arrayOf("*/*"))
                            PickKind.CAMERA -> {
                                photoFile.parentFile?.mkdirs()
                                takePhoto.launch(androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", photoFile))
                            }
                        }
                    }.onFailure { pickDone = null }
                },
                storeAttachment = { id, name, mime, bytes -> data.attachments.put(id, name, mime, System.currentTimeMillis(), bytes) },
                templates = { data.templates.yours.first() + data.templates.starters },
                onSearchFor = onSearchFor,
                whereabouts = { folderId, ids ->
                    val folders = data.notes.folderList.first().associateBy { it.id }
                    val path = generateSequence(folderId?.let { folders[it] }) { f -> f.parentId?.let { folders[it] } }.take(32).map { it.name }.toList().reversed()
                    NoteWhereabouts(path, ids.mapNotNull { id -> data.attachments.get(id)?.let { AttachmentRow(it.id, it.name, it.mime, it.size) } })
                },
            ),
        )
      }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorContent(
    state: EditorState,
    backlinks: List<Note>,
    versions: List<NoteVersion>,
    actions: EditorActions,
    knownTags: List<String> = emptyList(),
    /** For previews/screenshots: start with the cursor at this offset in raw mode. */
    initialCursor: Int? = null,
    /** The collection this note is an item of, if any: shows its fields. */
    collection: com.daffyderp.rhylotic.core.model.NoteCollection? = null,
    /** For previews/screenshots: open with the find bar showing this query. */
    initialFind: String? = null,
    /** Margin comments on this note. */
    comments: List<com.daffyderp.rhylotic.core.model.NoteComment> = emptyList(),
    /** Other notes that name this one in plain words. */
    mentions: List<com.daffyderp.rhylotic.core.data.NotesRepository.Mention> = emptyList(),
    /** For previews/screenshots: open with the comments sheet showing. */
    initialCommentsOpen: Boolean = false,
    /** For previews/screenshots: the find bar opened out to replace and its options. */
    initialReplaceOpen: Boolean = false,
    /** For a daily note (titled by its date): the calendar strip's days and what a tap does. */
    daily: DailyInfo? = null,
    /** For previews/screenshots: open writing a comment on these words (quote, where). */
    initialCommentDraft: Pair<String, Int>? = null,
    /** For previews/screenshots: focus mode on, whatever this phone has chosen (the menu still turns it off). */
    initialFocusMode: Boolean = false,
    /** For previews/screenshots: typewriter scrolling on, whatever this phone has chosen. */
    initialTypewriter: Boolean = false,
    /** For previews/screenshots: open writing in full screen. */
    initialFullScreen: Boolean = false,
    /** For previews/screenshots: the session line's word counts, in place of this phone's. */
    writingStats: com.daffyderp.rhylotic.feature.notes.editor.WritingStats? = null,
    /** For a note of a manuscript with research: its research notes (the Research row, Ctrl+R; a pane or a sheet). */
    research: ResearchShelf? = null,
    /** For previews/screenshots: open with research showing this note. */
    initialResearch: String? = null,
    /** A note just made: the title takes the focus (and the keyboard) as it opens, ready to type. */
    focusTitle: Boolean = false,
    /** For previews/screenshots: open setting the word goal. */
    initialGoalOpen: Boolean = false,
    /** For previews/screenshots: open setting a reminder. */
    initialReminderOpen: Boolean = false,
    /** For previews/screenshots: the format bar's highlight colours showing. */
    initialHighlightOpen: Boolean = false,
    /** For previews/screenshots: the Insert menu open (from +). */
    initialInsertOpen: Boolean = false,
    /** For previews/screenshots: the selection menu's Format slip showing. */
    initialFormatSlip: Boolean = false,
    /** For previews/screenshots: the sketch sheet open on these strokes. */
    initialSketch: com.daffyderp.rhylotic.core.model.Sketch? = null,
    /** For previews/screenshots: one of the depth slips (icon and colour, status, appearance, snapshot) open. */
    initialDepthSlip: DepthSlip? = null,
    /** For previews/screenshots: long sentences marked (Writing tools). */
    initialLongSentences: Boolean = false,
    /** For previews/screenshots: a writing session under way (in place of this phone's), or its summary. */
    initialSession: com.daffyderp.rhylotic.core.model.WritingSession? = null,
    initialSessionDone: com.daffyderp.rhylotic.core.model.WritingSession.Record? = null,
) {
    /**
     * The one slip open under the bar ([EditorSlip]): the word goal, a reminder, the depth slips, a
     * writing session and its summary, a comment. Opening one puts away the one that was open; each
     * is read and set below as before, through this one state.
     */
    val openSlip = androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(
            when {
                initialSessionDone != null -> EditorSlip.SESSION_DONE
                initialCommentDraft != null -> EditorSlip.COMMENT
                initialDepthSlip != null -> EditorSlip.of(initialDepthSlip)
                initialGoalOpen -> EditorSlip.GOAL
                initialReminderOpen -> EditorSlip.REMINDER
                else -> null
            },
        )
    }
    /** The open depth slip (More → Icon and colour…, Status…, Appearance…, Keep a snapshot…), and a kept version being named. */
    var depthSlip by remember<DepthSlipState> { DepthSlipState(openSlip) }
    var namingVersion by remember { mutableStateOf<NoteVersion?>(null) }
    val reading = rememberReadingPrefs()
    var menu by remember { mutableStateOf(false) }
    var findOpen by remember { mutableStateOf(initialFind != null) }
    /** Find was opened from Find and replace: the replacement shows at once. */
    var replaceOpen by remember { mutableStateOf(initialReplaceOpen) }
    var query by remember { mutableStateOf(initialFind.orEmpty()) }
    var current by remember { mutableStateOf(0) }
    var scrollTo by remember { mutableStateOf<IntRange?>(null) }
    /** A bare web address just pasted, offered as a Markdown link until the next edit. */
    var pastedLink by remember { mutableStateOf<IntRange?>(null) }
    var goalDialog by remember<SlipFlag> { SlipFlag(openSlip, EditorSlip.GOAL) }
    var reminderOpen by remember<SlipFlag> { SlipFlag(openSlip, EditorSlip.REMINDER) }
    var shortcutsOpen by remember { mutableStateOf(false) }
    var lockDialog by remember { mutableStateOf(false) }
    var shareOpen by remember { mutableStateOf(false) }
    // The raw editor keeps its own selection; the ViewModel only needs the text.
    var field by remember { mutableStateOf(TextFieldValue(state.body, TextRange(initialCursor ?: state.body.length))) }
    /** The live editor while writing, for undo/redo and keyboard commands; null while reading. */
    val liveView = remember { mutableStateOf<com.daffyderp.rhylotic.feature.notes.editor.LiveEditText?>(null) }
    val titleFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var titleFocusedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(focusTitle, state.note != null, state.formatted) {
        if (!focusTitle || titleFocusedOnce || state.note == null || state.formatted || state.lockedClosed) return@LaunchedEffect
        titleFocusedOnce = true
        // The title lives in the header, laid out a frame after the editor.
        androidx.compose.runtime.withFrameNanos { }
        runCatching { titleFocus.requestFocus() }
    }
    /**
     * Enter at the title: the writer goes on into the text, its cursor at the start of the words
     * (after any front matter), keyboard up, as a new line would take them in any editor.
     */
    fun titleEnter() {
        val v = liveView.value ?: return
        val fm = Markdown.frontMatterBlock(field.text).length
        // Front matter and nothing after it: a line for the words, so typing never lands in the block.
        if (fm > 0 && fm == field.text.length) { field = TextFieldValue(field.text + "\n", TextRange(fm + 1)); actions.onBody(field.text) }
        val at = if (fm == 0) 0 else (fm + 1).coerceAtMost(field.text.length)
        v.requestFocus()
        if (at <= v.length()) v.setSelection(at)
        field = field.copy(selection = TextRange(at))
        v.context.getSystemService(android.view.inputmethod.InputMethodManager::class.java)?.showSoftInput(v, 0)
    }
    /** Whether the live editor's own history has a step to undo or redo (Undo and Redo walk only it). */
    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    val appContext = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val undoStore = remember { com.daffyderp.rhylotic.feature.notes.editor.UndoStore(appContext) }
    // A locked note's text must not sit in an undo file.
    // Refused before the editor's own save on leaving runs (that save is queued off the main thread).
    val lockedId = state.note?.id?.takeIf { state.isLocked }
    if (lockedId != null) remember(lockedId) { undoStore.refuse(lockedId) }
    LaunchedEffect(state.isLocked, state.note?.id) { val id = state.note?.id ?: return@LaunchedEffect; if (state.isLocked) undoStore.refuse(id) else undoStore.allow(id) }
    /** Texts handed on to be saved and not back yet: a late return of one is not a change from outside. */
    val sentBodies = remember { com.daffyderp.rhylotic.feature.notes.editor.SentBodies() }
    LaunchedEffect(state.body) {
        if (sentBodies.isReturn(state.body)) return@LaunchedEffect
        // Undo, redo, restoring a version or ticking a box changes the text from outside.
        if (state.body != field.text) {
            sentBodies.outside()
            // First load puts the cursor at the end; later outside changes keep it where it was.
            val at = if (field.text.isEmpty()) (initialCursor ?: state.body.length).coerceIn(0, state.body.length) else minOf(field.selection.start, state.body.length)
            field = TextFieldValue(state.body, TextRange(at))
        }
    }
    fun applyEdit(e: Edit, keepVersion: Boolean = false) {
        field = TextFieldValue(e.text, TextRange(e.start, e.end))
        sentBodies.sent(e.text)
        if (keepVersion) actions.onBodyKeepingVersion(e.text) else actions.onBody(e.text)
    }
    /** The picture line holding attachment [id], if any: (start, end, the image). */
    fun pictureLine(id: String): Triple<Int, Int, com.daffyderp.rhylotic.core.model.ImageMarkup.Image>? {
        val t = field.text
        var at = t.indexOf("att:$id")
        while (at >= 0) {
            val a = t.lastIndexOf('\n', at - 1) + 1
            val b = t.indexOf('\n', at).let { if (it < 0) t.length else it }
            com.daffyderp.rhylotic.core.model.ImageMarkup.parseLine(t.substring(a, b))?.takeIf { it.target == "att:$id" }?.let { return Triple(a, b, it) }
            at = t.indexOf("att:$id", at + 1)
        }
        return null
    }
    var findOptions by remember { mutableStateOf(com.daffyderp.rhylotic.core.model.TextFind.Options()) }
    var replacement by remember { mutableStateOf("") }
    // Matches are worked out off the main thread, a moment after typing pauses, within a time
    // budget: a long note or a runaway pattern like (a+)+b never holds up the keyboard.
    // (Previews and screenshots work them out at once, so they show the matches.)
    val inspecting = androidx.compose.ui.platform.LocalInspectionMode.current
    var found by remember { mutableStateOf(FindResult()) }
    /** The highlights carried through edits since the last result, and the text and search they are for. */
    var carried by remember { mutableStateOf<CarriedMarks?>(null) }
    /** Once the next result is in, jump to the match nearest this position (a new query, a replace). */
    var jumpFrom by remember { mutableStateOf<Int?>(null) }
    val result = if (!inspecting) found else remember(field.text, query, findOpen, findOptions) {
        FindResult(field.text, query, findOptions, if (findOpen && query.isNotEmpty()) com.daffyderp.rhylotic.core.model.TextFind.find(field.text, query, findOptions) else com.daffyderp.rhylotic.core.model.TextFind.Found(emptyList()))
    }
    LaunchedEffect(field.text, query, findOpen, findOptions) {
        if (inspecting) return@LaunchedEffect
        val text = field.text; val q = query; val o = findOptions
        if (!findOpen || q.isEmpty()) { found = FindResult(text, q, o); return@LaunchedEffect }
        kotlinx.coroutines.delay(FIND_DEBOUNCE_MS)
        val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.daffyderp.rhylotic.core.model.TextFind.find(text, q, o) }
        found = FindResult(text, q, o, f)
        jumpFrom?.let { from ->
            jumpFrom = null
            current = com.daffyderp.rhylotic.core.model.TextFind.nearest(f.matches, from)
            scrollTo = f.matches.getOrNull(current)
        }
    }
    // Only matches found in this very text are marked; until the next result is in, the count
    // stays as it was (rather than flashing "No matches" at every keystroke), and the last result's
    // highlights are carried through the edits made since (moved by them, those an edit touched
    // dropped), so they don't blink off at every keystroke.
    val sameSearch = findOpen && result.query == query && result.options == findOptions
    /** The highlights for [text] under the current search: the result's own, or those carried to it. Reads state, so edit callbacks see the latest. */
    fun marksFor(text: String): List<IntRange> {
        val r = if (inspecting) result else found
        if (!findOpen || r.query != query || r.options != findOptions) return emptyList()
        if (r.text == text) return r.found.matches
        return carried?.takeIf { it.text == text && it.query == query && it.options == findOptions }?.ranges ?: emptyList()
    }
    val matches = if (sameSearch) marksFor(field.text) else emptyList()
    val shownCount = if (findOpen) result.found.matches.size else 0
    var replaceError by remember { mutableStateOf<String?>(null) }
    /** The last Replace all: how many it changed, and the text it made (the count shows only while that text stands). */
    var replacedAll by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val findScope = rememberCoroutineScope()
    LaunchedEffect(query, findOptions) { replaceError = null; replacedAll = null }
    val findError = (if (findOptions.regex) com.daffyderp.rhylotic.core.model.TextFind.regexError(query) else null)
        ?: result.found.error?.takeIf { sameSearch } ?: replaceError
    fun showMatch(i: Int) {
        if (matches.isEmpty()) return
        current = ((i % matches.size) + matches.size) % matches.size
        val m = matches[current]
        // Select it (so the editor shows where it is) and bring it into view.
        field = field.copy(selection = TextRange(m.first, m.last + 1))
        scrollTo = m
    }
    androidx.activity.compose.BackHandler(enabled = findOpen) { findOpen = false; query = "" }
    // Opened from a search: show the text (matches can only be marked there) and the first match.
    LaunchedEffect(initialFind, state.note != null) {
        if (!initialFind.isNullOrBlank() && state.note != null && state.formatted && !state.lockedClosed) actions.onFormatted(false)
    }
    LaunchedEffect(matches.isNotEmpty()) {
        if (!initialFind.isNullOrBlank() && scrollTo == null && matches.isNotEmpty()) { current = 0; scrollTo = matches[0] }
    }
    val currentEdit = Edit(field.text, field.selection.min, field.selection.max)
    val linkQuery = if (state.formatted) null else MarkdownEditing.linkQuery(currentEdit)
    // ---- The Insert menu: the + button, or "/" typed at the start of a line (filtering as you type).
    /** The text and selection now (state read at the moment, not the value composed with). */
    fun editNow() = Edit(field.text, field.selection.min, field.selection.max)
    var insertOpen by remember { mutableStateOf(initialInsertOpen) }
    var insertPage by remember { mutableStateOf(InsertPage.MENU) }
    /** The line whose slash command was put away (Esc, Back, ×): its menu stays shut until the slash goes. */
    var slashDismissedAt by remember { mutableStateOf<Int?>(null) }
    val slash = if (state.formatted || state.note == null || state.lockedClosed) null else slashCommand(currentEdit)
    LaunchedEffect(slash == null) { if (slash == null) slashDismissedAt = null }
    val slashShown = slash != null && slash.lineStart != slashDismissedAt
    val insertShowing = !state.formatted && state.note != null && (insertOpen || slashShown)
    fun closeInsert() {
        insertOpen = false; insertPage = InsertPage.MENU
        slashCommand(editNow())?.let { slashDismissedAt = it.lineStart }
    }
    /** The sketch being drawn: a new one, or the one in the picture line it came from. */
    var sketching by remember { mutableStateOf<SketchTarget?>(initialSketch?.let { SketchTarget(it, null) }) }
    val insertScope = rememberCoroutineScope()
    val insertItems = InsertItem.entries.filter { item ->
        when (item) {
            InsertItem.IMAGE, InsertItem.CAMERA, InsertItem.FILE -> actions.onPick != null
            InsertItem.AUDIO, InsertItem.SKETCH -> actions.storeAttachment != null
            else -> true
        }
    }
    val suggestions by produceState(emptyList<String>(), linkQuery) { value = linkQuery?.let { actions.suggestTitles(it) } ?: emptyList() }
    var historyOpen by remember { mutableStateOf(false) }
    /** A version put back from Read, applied once the writing view (whose Undo takes it out) is up. */
    var restoreLater by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(restoreLater, liveView.value) {
        val r = restoreLater ?: return@LaunchedEffect
        if (liveView.value == null) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        restoreLater = null
        r()
    }
    var outlineOpen by remember { mutableStateOf(false) }
    // A picture's sketch, opened from Read: the writing view opens first, then its sketch sheet.
    // (Not state: it is set again at every composition, and Read reads it through a stable lambda.)
    val openSketchHolder = remember { arrayOfNulls<(String) -> Unit>(1) }
    val openSketch = remember { androidx.compose.runtime.mutableStateOf<((String) -> Unit)?>({ id: String -> openSketchHolder[0]?.invoke(id); Unit }) }
    /** The note info panel (More → Note info). */
    var infoOpen by remember { mutableStateOf(false) }
    /** The selection menu's Format: its slip of emphasis shows over the format bar. */
    var formatSlip by remember { mutableStateOf(initialFormatSlip) }
    /** The format bar's highlight colours are showing. */
    var highlightOpen by remember { mutableStateOf(initialHighlightOpen) }
    /** The selection menu's Look up: the words and where they are (a synonym takes their place). */
    var lookUp by remember { mutableStateOf<Pair<String, IntRange>?>(null) }
    /** The Writing tools sheet (readability, long sentences, most used words), and long sentences marked in the text. */
    var toolsOpen by remember { mutableStateOf(false) }
    var longOn by remember { mutableStateOf(initialLongSentences) }
    var longOver by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(com.daffyderp.rhylotic.core.model.WritingAnalysis.LONG_SENTENCE) }
    // Research beside the writing (or over it on a phone). The editor stays where it is under it:
    // same view, same caret, same scroll, same undo history.
    var researchOpen by remember { mutableStateOf(initialResearch != null) }
    var researchChosen by remember { mutableStateOf(initialResearch) }
    val canResearch = research != null && research.notes.isNotEmpty() && state.note != null && !state.lockedClosed
    val showResearch = researchOpen && canResearch
    androidx.activity.compose.BackHandler(enabled = showResearch) { researchOpen = false }
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    /** The table being edited as a grid, and where it is in the text (null range: a new one). */
    var tableEditing by remember { mutableStateOf<Pair<com.daffyderp.rhylotic.core.model.MarkdownTable, IntRange?>?>(null) }
    // Read outward from the cursor's line only, so a keystroke or cursor move costs the table, not the note.
    val tableHere = remember(field.text, field.selection.start) { com.daffyderp.rhylotic.core.model.MarkdownTable.at(field.text, field.selection.start) }
    // The cover is remembered by the front matter it is read from (a cheap prefix), not the whole text.
    val frontMatter = remember(state.body) { Markdown.frontMatterBlock(state.body) }
    val cover = remember(frontMatter) { Markdown.coverOf(frontMatter) }
    val attachments = LocalAttachments.current
    /** The note's text with the slash command being typed taken out (the item replaces it), or as it is. */
    fun withoutSlash(): Edit {
        val e = editNow()
        val sl = slashCommand(e)?.takeIf { insertShowing && !insertOpen }
        return if (sl != null) Edit(e.text.removeRange(sl.lineStart, e.start), sl.lineStart) else e
    }
    /** An item chosen from the Insert menu: one edit for what is written at once; a sheet, picker or page for the rest. */
    fun pickInsert(item: InsertItem) {
        val b = withoutSlash()
        val fromSlash = b.text != field.text
        insertOpen = false; insertPage = InsertPage.MENU
        fun clearSlash() { if (fromSlash) applyEdit(b) }
        when (item) {
            InsertItem.IMAGE, InsertItem.CAMERA, InsertItem.FILE -> {
                clearSlash()
                val kind = when (item) { InsertItem.IMAGE -> PickKind.IMAGE; InsertItem.CAMERA -> PickKind.CAMERA; else -> PickKind.FILE }
                actions.onPick?.invoke(kind) { md -> applyEdit(MarkdownEditing.insertBlock(editNow(), md)) }
            }
            InsertItem.AUDIO -> { clearSlash(); insertPage = InsertPage.RECORD; insertOpen = true }
            InsertItem.SKETCH -> { clearSlash(); sketching = SketchTarget(null, null) }
            InsertItem.TABLE -> { clearSlash(); tableEditing = com.daffyderp.rhylotic.core.model.MarkdownTable.blank() to null }
            InsertItem.CALLOUT -> applyEdit(MarkdownEditing.callout(b))
            InsertItem.TOGGLE -> applyEdit(MarkdownEditing.callout(b, kind = "toggle", title = "Section", fold = "-"))
            InsertItem.DIVIDER -> applyEdit(MarkdownEditing.divider(b))
            InsertItem.MATH -> applyEdit(MarkdownEditing.mathBlock(b))
            InsertItem.DATE -> applyEdit(MarkdownEditing.todaysDate(b))
            // `![[` and the link suggestions take it from there.
            InsertItem.EMBED -> applyEdit(MarkdownEditing.insertBlock(b, "![[]]", 3))
            InsertItem.LINK_CARD -> { clearSlash(); insertPage = InsertPage.LINK; insertOpen = true }
            InsertItem.TEMPLATE -> { clearSlash(); insertPage = InsertPage.TEMPLATES; insertOpen = true }
        }
    }
    /** Opens the sketch sheet on the picture with attachment [id], if its strokes were kept. */
    fun editSketch(id: String) {
        val strokes = attachments?.file(id + com.daffyderp.rhylotic.core.model.Sketch.STROKES) ?: return
        val sketch = runCatching { com.daffyderp.rhylotic.core.model.Sketch.decode(strokes.readText()) }.getOrNull() ?: return
        sketching = SketchTarget(sketch, id)
    }
    openSketchHolder[0] = { id -> if (state.formatted) { actions.onFormatted(false) }; editSketch(id) }
    /** The image line under the cursor, if any: (line start, line end, the image). */
    val imageHere = remember(field.text, field.selection.start) {
        val t = field.text; val c = field.selection.start.coerceIn(0, t.length)
        val a = t.lastIndexOf('\n', c - 1) + 1
        val b = t.indexOf('\n', c).let { if (it < 0) t.length else it }
        com.daffyderp.rhylotic.core.model.ImageMarkup.parseLine(t.substring(a, b))?.let { Triple(a, b, it) }
    }
    var commentsOpen by remember { mutableStateOf(initialCommentsOpen) }
    var commentFocus by remember { mutableStateOf<Long?>(null) }
    /** Writing a new comment on (quote, start), or editing one. */
    var commentDraft by remember<SlipWith<Pair<String, Int>>> { SlipWith(openSlip, EditorSlip.COMMENT, mutableStateOf(initialCommentDraft)) }
    var commentEditing by remember<SlipWith<com.daffyderp.rhylotic.core.model.NoteComment>> { SlipWith(openSlip, EditorSlip.COMMENT_EDIT, mutableStateOf(null)) }
    val canComment = !state.isLocked && state.note != null
    // Where each open comment's words are now; once the text settles, remember the new places.
    // At each keystroke they are looked for only near where they were (or where a whole-text search
    // last found them); words that moved far or were rewritten are looked for through the whole
    // text once typing pauses, off the main thread.
    val openComments = remember(comments) { comments.filter { it.resolvedAt == null } }
    /** Where the whole-text search last found a comment's words (by id), for those not found near their place. */
    var farFound by remember { mutableStateOf<Map<Long, Int>>(emptyMap()) }
    val anchors = remember(field.text, openComments, farFound) {
        val text = field.text
        openComments.mapNotNull { c ->
            val at = com.daffyderp.rhylotic.core.model.CommentAnchor.near(text, c.quote, c.start)
                ?: farFound[c.id]?.let { com.daffyderp.rhylotic.core.model.CommentAnchor.near(text, c.quote, it) }
                // Previews and screenshots are one frame: look everywhere at once.
                ?: if (inspecting) com.daffyderp.rhylotic.core.model.CommentAnchor.everywhere(text, c.quote, c.start) else null
            at?.let { c to it }
        }
    }
    LaunchedEffect(field.text, openComments) {
        if (inspecting) return@LaunchedEffect
        val text = field.text
        val placed = anchors.mapTo(HashSet()) { it.first.id }
        val lost = openComments.filter { it.id !in placed }
        if (lost.isEmpty()) return@LaunchedEffect
        kotlinx.coroutines.delay(COMMENT_SEARCH_DELAY_MS)
        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            lost.mapNotNull { c -> com.daffyderp.rhylotic.core.model.CommentAnchor.everywhere(text, c.quote, c.start)?.let { c.id to it.first } }
        }
        if (found.isNotEmpty()) farFound = farFound + found
    }
    LaunchedEffect(anchors) {
        kotlinx.coroutines.delay(1_500)
        for ((c, r) in anchors) if (r.first != c.start) actions.onCommentMoved(c.id, r.first)
    }
    fun requestComment() {
        com.daffyderp.rhylotic.core.model.CommentAnchor.quoteFor(field.text, field.selection.start, field.selection.end)?.let { q ->
            // The words are captured; let the selection (and its toolbar) go before the dialog takes focus.
            field = field.copy(selection = TextRange(q.second + q.first.length))
            liveView.value?.let { v -> if (v.hasSelection()) v.setDocSelection(q.second + q.first.length) }
            commentDraft = q
        }
    }
    // An outline jump or move scrolls once the editor has the new text and selection (a frame later).
    var revealAt by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(revealAt) {
        val at = revealAt ?: return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        liveView.value?.revealNearTop(at)
        revealAt = null
    }
    // The writer's place carries between Write and Read: Read opens at the paragraph being written,
    // and Write comes back where Read was (to the very line, if Read wasn't scrolled meanwhile).
    val readList = androidx.compose.foundation.lazy.rememberLazyListState()
    /** Read's blocks as last shown (by item: item 0 is the header), to tell which block the list shows at its top. */
    val readShown = remember { arrayOf<List<Int>>(emptyList()) }
    /** Where Read is to open: the writer's place (offset, px below the top of the page). */
    var readFrom by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    /** Where Read was put (first item, its offset) and the writing place it stood for. */
    var readAnchor by remember { mutableStateOf<Triple<Int, Int, Pair<Int, Int>>?>(null) }
    /** Where Write is to come back: an exact place (offset, px), or Read's top block (as -1 - index, px). */
    var writeFrom by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var readSeen by remember { mutableStateOf(false) }
    LaunchedEffect(state.formatted) {
        if (state.formatted) {
            // The writing view is still on screen (fading out): take its place before it goes.
            readFrom = liveView.value?.placeOnScreen()
            readSeen = true
        } else if (readSeen) {
            val i = readList.firstVisibleItemIndex; val o = readList.firstVisibleItemScrollOffset
            val anchor = readAnchor
            writeFrom = when {
                anchor != null && anchor.first == i && anchor.second == o -> anchor.third
                i == 0 -> null
                else -> readShown[0].getOrNull(i - 1)?.let { block -> (-1 - block) to -o }
            }
            readAnchor = null
        }
    }
    LaunchedEffect(writeFrom, liveView.value) {
        val (at, y) = writeFrom ?: return@LaunchedEffect
        val v = liveView.value ?: return@LaunchedEffect
        val md = field.text; val title = state.title
        val offset = if (at >= 0) at else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ReadPlace.offsetOf(md, title, -1 - at) }
        androidx.compose.runtime.withFrameNanos { }
        v.showLineAt(offset, y.coerceAtLeast(0))
        // Cleared only now: clearing the key earlier would cancel this before it got there.
        writeFrom = null
    }
    // Where the note is left: on leaving and when the app stops (it may be killed in the background).
    val leaving by androidx.compose.runtime.rememberUpdatedState(Triple(state.note != null && !state.formatted && !state.lockedClosed, field.selection.start, state.note != null))
    fun reportLeave() { if (leaving.third) actions.onLeave(leaving.first, leaving.second) }
    DisposableEffect(Unit) { onDispose { reportLeave() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { reportLeave() }
    // Opened at a given place (where it was left, or a template's blank): show that place, not the top.
    // (Previews and screenshots are taken as laid out.)
    var initialShown by remember { mutableStateOf(initialCursor == null || inspecting) }
    LaunchedEffect(liveView.value) {
        if (initialShown || liveView.value == null) return@LaunchedEffect
        initialShown = true
        revealAt = field.selection.start
    }
    val s = Rhy.spacing

    // Full screen: only the words. Bars and system bars go; back (or the menu) brings them back.
    var fullScreen by remember { mutableStateOf(initialFullScreen) }
    var focusPreview by remember { mutableStateOf(initialFocusMode) }
    val focusOn = reading.focus || focusPreview
    val typewriterOn = reading.typewriter || initialTypewriter
    val writing = !state.formatted && state.note != null && !state.lockedClosed
    val inFullScreen = fullScreen && writing
    // Long sentences marked in the text (Writing tools): found off the main thread, moved with each edit.
    val longMarks = rememberLongSentences(field.text, longOn && writing, longOver)
    val longShown = if (longOn && writing) longMarks.marksFor(field.text) else emptyList()
    fun showLong(i: Int) {
        if (longShown.isEmpty()) return
        longMarks.current = ((i % longShown.size) + longShown.size) % longShown.size
        val r = longShown[longMarks.current]
        field = field.copy(selection = TextRange(r.first, r.last + 1))
    }
    androidx.activity.compose.BackHandler(enabled = longOn) { longOn = false }
    LaunchedEffect(findOpen) { if (findOpen) longOn = false }
    // One thing open over the text at a time: a slip (goal, reminder, a comment…) puts find and the
    // long-sentence marks away, and opening either of those puts the slip away.
    LaunchedEffect(openSlip.value) { if (openSlip.value != null && (findOpen || longOn)) { findOpen = false; query = ""; longOn = false } }
    LaunchedEffect(findOpen, longOn) { if (findOpen || longOn) openSlip.value = null }
    androidx.activity.compose.BackHandler(enabled = inFullScreen) { fullScreen = false }
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(inFullScreen) {
        val window = (view.context as? android.app.Activity)?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        if (inFullScreen) {
            controller?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
    // Words written today and the streak, counted when typing pauses (a long note isn't recounted per keystroke).
    val stats = remember { writingStats ?: com.daffyderp.rhylotic.feature.notes.editor.WritingStats.load(appContext) }
    var countedWords by remember(state.note?.id) { mutableStateOf<Int?>(null) }
    /** The meta line's word count: counted once as the note opens, then when typing pauses (off the main thread). */
    var metaWords by remember(state.note?.id) { mutableStateOf(Markdown.wordCount(state.body)) }
    /** Tags written in the text (#like-this): read as the note opens, then when typing pauses (off the main thread). */
    var inlineTags by remember(state.note?.id) { mutableStateOf(Markdown.inlineTags(state.body)) }
    var statsLine by remember { mutableStateOf(stats.line(java.time.LocalDate.now())) }
    LaunchedEffect(field.text, state.note?.id) {
        if (state.note == null) return@LaunchedEffect
        kotlinx.coroutines.delay(if (countedWords == null) 0 else 1_500)
        val text = field.text
        val (words, tags) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Markdown.wordCount(text) to Markdown.inlineTags(text) }
        metaWords = words
        if (tags != inlineTags) inlineTags = tags
        if (state.isLocked) return@LaunchedEffect
        countedWords?.let { before ->
            val today = java.time.LocalDate.now()
            if (words != before) { stats.record(before, words, today); com.daffyderp.rhylotic.feature.notes.editor.WritingStats.save(appContext, stats) }
            statsLine = stats.line(today)
        }
        countedWords = words
    }
    // ---- A writing session (More → Writing session…): kept on the phone, so it outlives leaving the app.
    val sessionNow by remember { com.daffyderp.rhylotic.feature.notes.editor.WritingSessions.current(appContext) }.collectAsState()
    val session = initialSession ?: sessionNow
    val sessionHere = session?.takeIf { it.noteId == state.note?.id && !state.isLocked }
    var sessionSlip by remember<SlipFlag> { SlipFlag(openSlip, EditorSlip.SESSION) }
    /** The summary of the session just ended (encoded, so it survives a rotation). */
    val sessionDoneHeld = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialSessionDone?.encode()) }
    var sessionDone by remember<SlipWith<String>> { SlipWith(openSlip, EditorSlip.SESSION_DONE, sessionDoneHeld) }
    val sessionScope = rememberCoroutineScope()
    // A session that ends while a comment is being written waits for the comment to be put away
    // (its words would go with the slip); otherwise its summary opens at once.
    var summaryWaiting by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    SessionEffects(session.takeIf { initialSession == null }, state.note?.id?.takeIf { !state.isLocked }, metaWords) { r ->
        if (openSlip.value == EditorSlip.COMMENT || openSlip.value == EditorSlip.COMMENT_EDIT) { sessionDoneHeld.value = r.encode(); summaryWaiting = true }
        else sessionDone = r.encode()
    }
    LaunchedEffect(openSlip.value) {
        if (openSlip.value == null && summaryWaiting && sessionDoneHeld.value != null) { summaryWaiting = false; openSlip.value = EditorSlip.SESSION_DONE }
    }
    /** Starts or ends the session with the note's words counted now (off the main thread), not at the last pause. */
    fun withWordsNow(then: (Int) -> Unit) {
        val text = field.text
        sessionScope.launch { then(kotlinx.coroutines.withContext(Dispatchers.Default) { Markdown.wordCount(text) }) }
    }
    fun startSession(minutes: Int?, target: Int?) {
        val note = state.note ?: return
        withWordsNow { w ->
            // The count is fresh: the header takes it too, so the session's own count (written from
            // the header's) never falls back to the one taken before typing paused.
            metaWords = w
            com.daffyderp.rhylotic.feature.notes.editor.WritingSessions.start(appContext, com.daffyderp.rhylotic.core.model.WritingSession(note.id, state.title, minutes, target, w, System.currentTimeMillis()))
        }
    }
    fun endSession() = withWordsNow { w -> metaWords = w; com.daffyderp.rhylotic.feature.notes.editor.WritingSessions.end(appContext, w)?.let { sessionDone = it.encode() } }
    // The editor's own width decides where research goes: beside the column from 840 dp (a tablet,
    // or a wide window), else a sheet over it. (Not indented further, to keep the scaffold's history readable.)
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            // Ctrl+R from anywhere in the screen's own controls (the writing view takes it in onShortcut).
            if (canResearch && e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.isCtrlPressed && e.key == androidx.compose.ui.input.key.Key.R) { researchOpen = !showResearch; true } else false
        },
    ) {
    val researchBeside = maxWidth >= RESEARCH_PANE_MIN_WIDTH
    val paneWidth = researchPaneWidth(maxWidth)
    val researchSheetUp = showResearch && !researchBeside
    // A phone's sheet covers the writing: the keyboard goes while it is up, and comes back with the
    // caret exactly where it was when the sheet goes (the view, its text and undo never left).
    var resumeAt by remember { mutableStateOf<TextRange?>(null) }
    LaunchedEffect(researchSheetUp) {
        val v = liveView.value?.takeIf { it.isAttachedToWindow }
        val ime = v?.context?.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
        if (researchSheetUp) {
            if (v != null && v.hasFocus()) {
                resumeAt = TextRange(v.docSelectionStart.coerceAtLeast(0), v.docSelectionEnd.coerceAtLeast(0))
                ime?.hideSoftInputFromWindow(v.windowToken, 0)
                v.clearFocus()
            }
        } else resumeAt?.let { r ->
            resumeAt = null
            if (v == null) return@let
            v.requestFocus()
            if (r.max <= v.docLength) v.setDocSelection(r.start, r.end)
            ime?.showSoftInput(v, 0)
        }
    }
    RhyScaffold(
        topBar = {
          if (!inFullScreen) Column {
            RhyTopBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = actions.onBack) { Icon(RhyIcons.Back, contentDescription = "Back to notes") }
                },
                actions = {
                    // No note yet (loading) or no note at all (missing): nothing to edit, so no edit controls.
                    if (state.note == null) return@RhyTopBar
                    // A closed locked note has nothing to edit or act on until it's unlocked.
                    if (state.lockedClosed) return@RhyTopBar
                    if (!state.formatted) {
                        // Undo walks the editor's own word-by-word history (kept across sessions), exactly as
                        // Ctrl+Z does; with nothing left to undo the button is off, and the text stays as it is.
                        IconButton(onClick = { liveView.value?.undo() }, enabled = canUndo) { Icon(RhyIcons.Undo, contentDescription = "Undo") }
                        IconButton(onClick = { liveView.value?.redo() }, enabled = canRedo) { Icon(RhyIcons.Redo, contentDescription = "Redo") }
                    }
                    // Said in words, not a quill or an eye: which view you are in, and the other one beside it.
                    // Its words grow with the text size only to 1.3x (as the dock's labels hold), so back,
                    // undo, redo, the switch and the menu still share one row on a 360dp phone at 2.0.
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(VIEW_SWITCH_MAX_FONT_SCALE)),
                    ) {
                        com.daffyderp.rhylotic.core.designsystem.RhySegmented(
                            options = listOf(false, true), selected = state.formatted, onSelect = { actions.onFormatted(it) },
                            label = { if (it) "Read" else "Write" },
                            // As wide as its two words, segments equal: it must leave room for the menu.
                            modifier = Modifier.padding(end = 4.dp).width(androidx.compose.foundation.layout.IntrinsicSize.Max).testTag("view-switch"),
                        )
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(RhyIcons.More, contentDescription = "More options") }
                        RhyDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            // The writing tools first, in the order a draft needs them; the note's own
                            // housekeeping (pin, cover, sharing, lock, trash) after them.
                            RhyMenuItem("Find and replace", onClick = { menu = false; if (state.formatted) actions.onFormatted(false); replaceOpen = true; findOpen = true })
                            if (writing) RhyMenuItem("Outline", onClick = { menu = false; outlineOpen = true })
                            if (canResearch) RhyMenuItem(if (showResearch) "Hide research" else "Research", onClick = { menu = false; researchOpen = !showResearch })
                            if (!state.isLocked) RhyMenuItem("Word goal…", onClick = { menu = false; goalDialog = true })
                            RhyMenuItem("Writing tools", onClick = { menu = false; toolsOpen = true })
                            if (sessionHere != null) RhyMenuItem("End writing session", onClick = { menu = false; endSession() })
                            else if (!state.isLocked) RhyMenuItem("Writing session…", onClick = { menu = false; sessionDone = null; sessionSlip = true })
                            if (state.formatted) RhyMenuItem("Drop cap", leading = { com.daffyderp.rhylotic.core.designsystem.RhyCheckbox(reading.dropCap, null) },
                                onClick = { menu = false; reading.chooseDropCap(!reading.dropCap) },
                            ) else {
                                RhyMenuItem("Focus mode", leading = { com.daffyderp.rhylotic.core.designsystem.RhyCheckbox(focusOn, null) },
                                    onClick = { menu = false; reading.chooseFocus(!focusOn); focusPreview = false },
                                )
                                RhyMenuItem("Typewriter scrolling", leading = { com.daffyderp.rhylotic.core.designsystem.RhyCheckbox(reading.typewriter, null) },
                                    onClick = { menu = false; reading.chooseTypewriter(!reading.typewriter) },
                                )
                            }
                            if (writing) RhyMenuItem("Full screen", onClick = { menu = false; fullScreen = true })
                            RhyMenuItem("Version history", onClick = { menu = false; historyOpen = true })
                            // Offered only when there are words to comment on (the selection, or the word at the cursor):
                            // in an empty note, or with the cursor between words, the row would do nothing.
                            val commentable = writing && canComment && com.daffyderp.rhylotic.core.model.CommentAnchor.quoteFor(field.text, field.selection.start, field.selection.end) != null
                            if (commentable) RhyMenuItem("Comment on selection", onClick = { menu = false; requestComment() })
                            if (canComment) RhyMenuItem(if (comments.any { it.resolvedAt == null }) "Comments (${comments.count { it.resolvedAt == null }})" else "Comments",
                                onClick = { menu = false; commentFocus = null; commentsOpen = true },
                            )
                            if (writing) RhyMenuItem(if (tableHere != null) "Edit table" else "Insert table",
                                onClick = { menu = false; tableEditing = tableHere?.let { it.table to (it.start..it.end) } ?: (com.daffyderp.rhylotic.core.model.MarkdownTable.blank() to null) },
                            )
                            // Only with the cursor in a paragraph: on a blank line (or in an empty note) there's nothing to link to.
                            if (writing && state.title.isNotBlank() && !state.isLocked && com.daffyderp.rhylotic.core.model.BlockRefs.ensureId(field.text, field.selection.start) != null) RhyMenuItem("Copy link to this paragraph",
                                onClick = {
                                    menu = false
                                    com.daffyderp.rhylotic.core.model.BlockRefs.ensureId(field.text, field.selection.start)?.let { m ->
                                        if (m.body != field.text) applyEdit(Edit(m.body, field.selection.start, field.selection.end))
                                        clipboard.setText(androidx.compose.ui.text.AnnotatedString("[[${state.title}#^${m.id}]]"))
                                    }
                                },
                            )
                            RhyMenuItem("Note info", onClick = { menu = false; infoOpen = true })
                            RhyMenuItem(if (state.note?.pinned == true) "Unpin" else "Pin to top",
                                onClick = { menu = false; actions.onTogglePin() },
                            )
                            if (!state.isLocked && !state.lockedClosed) RhyMenuItem("Remind me…", onClick = { menu = false; reminderOpen = true })
                            DepthMenuItems(state, onSlip = { menu = false; namingVersion = null; depthSlip = it }, onFavorite = { menu = false; actions.onFavorite(it) }, onArchive = { menu = false; actions.onArchive(it) })
                            val hasCover = cover != null
                            RhyMenuItem(if (hasCover) "Change cover picture" else "Add cover picture", onClick = { menu = false; actions.onPickCover() })
                            if (hasCover) RhyMenuItem("Remove cover picture", onClick = { menu = false; actions.onRemoveCover() })
                            RhyMenuItem("Show in Web", onClick = { menu = false; actions.onShowInWeb() })
                            // Read once as the menu opens, never per keystroke.
                            if (!state.lockedClosed && remember { field.text.contains("att:") }) RhyMenuItem("Attachments", onClick = { menu = false; actions.onOpenAttachments() })
                            RhyMenuItem("Print or save as PDF", onClick = { menu = false; actions.onPrint() })
                            if (state.isLocked) RhyMenuItem("Remove lock", onClick = { menu = false; actions.onRemoveLock() })
                            else if (!state.lockedClosed) RhyMenuItem("Lock note…", onClick = { menu = false; lockDialog = true })
                            // Not for locked notes: a template is an ordinary note, so it would expose the text.
                            if (state.note?.folderId != com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID && !state.isLocked) {
                                RhyMenuItem("Save as template", onClick = { menu = false; actions.onSaveAsTemplate() })
                            }
                            if (actions.onShare != null && !state.lockedClosed) RhyMenuItem("Share…", onClick = { menu = false; shareOpen = true })
                            actions.onOpenBeside?.let { beside -> RhyMenuItem("Open beside…", onClick = { menu = false; beside() }) }
                            RhyMenuItem("Move to trash", danger = true, onClick = { menu = false; actions.onTrash() })
                        }
                    }
                },
)
            commentDraft?.let { (quote, start) ->
                CommentSlip(quote, initial = "", onCancel = { commentDraft = null }, onSave = { body -> actions.onAddComment(quote, start, body); commentDraft = null })
            }
            commentEditing?.let { c ->
                CommentSlip(c.quote, initial = c.body, onCancel = { commentEditing = null }, onSave = { body -> actions.onEditComment(c.id, body); commentEditing = null })
            }
            // The word goal in a slip under the bar (not a dialog): the page and its cursor stay where they are.
            if (goalDialog && state.note != null && !state.lockedClosed) {
                fun backToWriting() {
                    goalDialog = false
                    // Back to the words; the new text and its cursor reach the view with the next frame.
                    liveView.value?.requestFocus()
                }
                GoalSlip(
                    current = com.daffyderp.rhylotic.core.model.WordGoal.goal(field.text),
                    onCancel = ::backToWriting,
                    onSet = { n ->
                        // The goal lives in the front matter, above the words: the cursor moves with the words it was in.
                        val b = com.daffyderp.rhylotic.core.model.WordGoal.set(field.text, n)
                        applyEdit(Edit(b, shiftedCaret(field.text, b, field.selection.start), shiftedCaret(field.text, b, field.selection.end)))
                        backToWriting()
                    },
                )
            }
            // A reminder, in a slip under the bar as the goal is: kept in the front matter, the cursor moving with its words.
            if (reminderOpen && state.note != null && !state.lockedClosed) {
                val askToNotify = rememberAskToNotify()
                ReminderSlip(
                    current = remember { com.daffyderp.rhylotic.core.model.NoteReminders.read(field.text) },
                    onCancel = { reminderOpen = false; liveView.value?.requestFocus() },
                    onSet = { r ->
                        val b = com.daffyderp.rhylotic.core.model.NoteReminders.write(field.text, r)
                        applyEdit(Edit(b, shiftedCaret(field.text, b, field.selection.start), shiftedCaret(field.text, b, field.selection.end)))
                        reminderOpen = false
                        if (r != null) askToNotify()
                    },
                )
            }
            depthSlip?.takeIf { state.note != null && !state.lockedClosed }?.let { slip ->
                val knownStatuses by produceState(emptyList<String>(), slip) { if (slip == DepthSlip.STATUS) value = actions.statuses() }
                DepthSlipHost(
                    slip, field.text, namingVersion, knownStatuses,
                    onText = { b -> applyEdit(Edit(b, shiftedCaret(field.text, b, field.selection.start), shiftedCaret(field.text, b, field.selection.end))) },
                    onClose = { depthSlip = null; namingVersion = null },
                    onPreview = actions.onAppearancePreview, onSnapshot = actions.onSnapshot, onNameVersion = actions.onNameVersion,
                )
            }
            // A session running here: its slip has its words, Pause and End; otherwise it starts one.
            if (sessionSlip && state.note != null && !state.lockedClosed) sessionHere?.let { running ->
                SessionNowSlip(
                    running, metaWords,
                    onPause = { com.daffyderp.rhylotic.feature.notes.editor.WritingSessions.pause(appContext) },
                    onResume = { com.daffyderp.rhylotic.feature.notes.editor.WritingSessions.resume(appContext) },
                    onEnd = ::endSession,
                    onClose = { sessionSlip = false },
                )
            } ?: SessionSlip(
                onCancel = { sessionSlip = false; liveView.value?.requestFocus() },
                onStart = { m, w -> sessionSlip = false; startSession(m, w); liveView.value?.requestFocus() },
            )
            sessionDone?.let { com.daffyderp.rhylotic.core.model.WritingSession.Record.decode(it) }?.let { r ->
                SessionSummary(r, onDone = { sessionDone = null }, onAnother = { sessionDone = null; sessionSlip = true })
            }
            if (findOpen && state.note != null && !state.lockedClosed) FindBar(
                query = query, matches = shownCount, current = current.coerceAtMost((shownCount - 1).coerceAtLeast(0)), searching = !sameSearch || result.text != field.text,
                onQuery = { q -> query = q; jumpFrom = field.selection.start },
                onPrevious = { showMatch(current - 1) }, onNext = { showMatch(current + 1) },
                onClose = { findOpen = false; query = "" },
                options = findOptions,
                onOptions = if (state.formatted) null else ({ o -> findOptions = o; current = 0 }),
                replacement = replacement,
                onReplacement = { replacement = it },
                onReplace = {
                    // The match is already known: replace it, and find again (off the main thread) from there.
                    // Within the same budget as find, so a runaway pattern says so rather than freeze the note.
                    matches.getOrNull(current.coerceAtMost(matches.size - 1))?.let { m ->
                        val done = try {
                            com.daffyderp.rhylotic.core.model.TextFind.replaceAt(field.text, m, query, replacement, findOptions, deadline = System.nanoTime() + REPLACE_ONE_BUDGET_MS * 1_000_000)
                        } catch (e: com.daffyderp.rhylotic.core.model.TextFind.TooSlow) { replaceError = e.message; null }
                        done?.let { (t, at) ->
                            // The other highlights stay where they are (moved by the change) until the next result.
                            val base = matches
                            applyEdit(Edit(t, at, at))
                            carried = CarriedMarks(t, query, findOptions, com.daffyderp.rhylotic.core.model.TextFind.shifted(base, m.first, m.last + 1 - m.first, at - m.first))
                            jumpFrom = at
                        }
                    }
                },
                onReplaceAll = {
                    val text = field.text; val q = query; val o = findOptions; val with = replacement; val caret = field.selection.start
                    findScope.launch {
                        val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            try { com.daffyderp.rhylotic.core.model.TextFind.replaceAll(text, q, with, o, deadline = System.nanoTime() + REPLACE_BUDGET_MS * 1_000_000, cursor = caret) }
                            catch (e: com.daffyderp.rhylotic.core.model.TextFind.TooSlow) { replaceError = e.message; null }
                        } ?: return@launch
                        // Typing went on meanwhile: this replacement no longer fits the text.
                        if (field.text != text) return@launch
                        if (r.count > 0) {
                            // The cursor stays among the words it was in, and the slip says how many changed.
                            applyEdit(Edit(r.text, r.cursor, r.cursor), keepVersion = true)
                            current = 0
                            replacedAll = r.count to r.text
                        }
                    }
                },
                replaced = replacedAll?.takeIf { (_, t) -> t == field.text && sameSearch }?.first,
                error = findError,
                initiallyExpanded = replaceOpen,
            )
            if (longOn && writing) LongSentencesBar(
                count = longShown.size, over = longOver, current = longMarks.current.coerceAtMost((longShown.size - 1).coerceAtLeast(0)), settled = longMarks.settled,
                onPrevious = { showLong(longMarks.current - 1) }, onNext = { showLong(longMarks.current + 1) }, onClose = { longOn = false },
            )
          }
        },
        bottomBar = {
            // (Not while a sketch is drawn over the page: its own controls are the only ones then.)
            if (state.note != null && !state.formatted && !inFullScreen && sketching == null) {
                // Docked, not floating: one opaque paper strip under a hairline, from the text's end
                // down through the gesture bar (or to the keyboard), so no line shows around it.
                val dockRule = Rhy.palette.inkFaint.copy(alpha = if (Rhy.palette.dark) 0.30f else 0.26f)
                Column(
                    Modifier.fillMaxWidth().background(Rhy.palette.page)
                        .drawBehind { drawLine(dockRule, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(size.width, 0f), strokeWidth = 1.dp.toPx()) }
                        .navigationBarsPadding().imePadding().testTag("editor-dock"),
                ) {
                    if (state.note.folderId == com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID) {
                        TemplateBar(onInsert = { p -> applyEdit(MarkdownEditing.insert(currentEdit, p.text, p.caretFromEnd)) })
                    }
                    if (formatSlip) {
                        androidx.activity.compose.BackHandler { formatSlip = false }
                        FormatSlip(
                            onAction = { a ->
                                if (a == ToolbarAction.HIGHLIGHT) { formatSlip = false; highlightOpen = true }
                                else a.apply(editNow())?.let { applyEdit(it) }
                            },
                            onClose = { formatSlip = false },
                        )
                        com.daffyderp.rhylotic.core.designsystem.RhyRule()
                    }
                    if (insertShowing) {
                        androidx.activity.compose.BackHandler { closeInsert() }
                        when (insertPage) {
                            InsertPage.MENU -> InsertMenu(
                                items = insertItems.filter { it in InsertItem.matching(if (insertOpen) "" else slash?.query.orEmpty()) },
                                query = if (insertOpen) null else slash?.query,
                                onPick = ::pickInsert, onClose = ::closeInsert,
                            )
                            InsertPage.LINK -> LinkCardSlip(
                                onBack = { insertPage = InsertPage.MENU },
                                onAdd = { url, done ->
                                    insertScope.launch {
                                        val preview = LinkPreview.fetch(url)
                                        applyEdit(MarkdownEditing.insertBlock(editNow(), LinkPreview.card(url, preview)))
                                        done(); closeInsert()
                                    }
                                },
                            )
                            InsertPage.TEMPLATES -> TemplateSnippets(
                                load = actions.templates,
                                onBack = { insertPage = InsertPage.MENU },
                                onPick = { t ->
                                    val x = com.daffyderp.rhylotic.core.model.TemplateEngine.expand(t.body, title = state.title)
                                    val e = editNow()
                                    val at = x.cursor?.let { x.text.length - it } ?: 0
                                    applyEdit(MarkdownEditing.insert(e, x.text, caretFromEnd = at))
                                    closeInsert()
                                },
                            )
                            InsertPage.RECORD -> RecordingSlip(
                                onCancel = ::closeInsert,
                                onDone = { bytes, ms ->
                                    val store = actions.storeAttachment
                                    if (store != null) insertScope.launch {
                                        val id = java.util.UUID.randomUUID().toString()
                                        store(id, "Voice recording.m4a", "audio/mp4", bytes)
                                        applyEdit(MarkdownEditing.insertBlock(editNow(), InsertMarkdown.recording(id, ms)))
                                    }
                                    closeInsert()
                                },
                            )
                        }
                        com.daffyderp.rhylotic.core.designsystem.RhyRule()
                    }
                    pastedLink?.let { r ->
                        if (r.last < field.text.length) PasteLinkBar(
                            label = MarkdownEditing.linkLabel(field.text.substring(r)),
                            onAccept = { applyEdit(MarkdownEditing.linkifyPaste(currentEdit, r)); pastedLink = null },
                            onDismiss = { pastedLink = null },
                        )
                    }
                    EditorToolbar(
                        linkQuery = linkQuery,
                        suggestions = suggestions,
                        onPickSuggestion = { title -> applyEdit(MarkdownEditing.completeLink(currentEdit, title)) },
                        onAction = { a ->
                            when (a) {
                                // The table editor over the page: the table under the cursor, or a new one.
                                ToolbarAction.TABLE -> tableEditing = tableHere?.let { it.table to (it.start..it.end) } ?: (com.daffyderp.rhylotic.core.model.MarkdownTable.blank() to null)
                                ToolbarAction.HIGHLIGHT -> highlightOpen = !highlightOpen
                                else -> a.apply(currentEdit)?.let { applyEdit(it) }
                            }
                        },
                        highlightOpen = highlightOpen,
                        onHighlight = { name -> applyEdit(MarkdownEditing.highlight(currentEdit, name)); highlightOpen = false },
                        onInsert = { if (insertShowing) closeInsert() else { insertPage = InsertPage.MENU; insertOpen = true; highlightOpen = false } },
                        insertOpen = insertShowing,
                    )
                }
            }
        },
) { padding ->
        when {
            state.loading -> LoadingState(Modifier.padding(padding))
            state.missing -> MessageState(
                RhyIcons.Error, "This note is gone",
                "It may have been deleted. Your other notes are safe.",
                modifier = Modifier.padding(padding),
                actionLabel = "Back to notes", onAction = actions.onBack,
            )
            state.lockedClosed -> LockedGate(
                title = state.title, error = state.lockError, fingerprint = actions.vault().third,
                onUnlock = actions.onUnlock, onFingerprint = actions.onFingerprint, modifier = Modifier.padding(padding),
            )
            else -> Row(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().imePadding()) {
            // The writing column always sits here, so research opening beside it never makes a new editor.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                // The real margin beside the text: the gutter, plus half of what the reading column
                // leaves on a wide screen. An opening quote may hang into it.
                val readingMargin = s.gutter + ((maxWidth - s.readingWidth) / 2).coerceAtLeast(0.dp)
                /** What is visible of the page (it shrinks as the keyboard opens). */
                val visibleHeight = maxHeight
                // The note's settings, read from its front matter alone (never the whole note per keystroke):
                // the header's chips show them, and the folded block in Write needs no line for those.
                val frontMatter = com.daffyderp.rhylotic.core.model.Markdown.frontMatterBlock(field.text)
                val chips = HeaderChips(
                    looks = remember(frontMatter) { if (frontMatter.isEmpty()) com.daffyderp.rhylotic.core.model.NoteLooks.Looks() else com.daffyderp.rhylotic.core.model.NoteLooks.read(frontMatter + "\n") },
                    favourite = state.note?.favorite == true,
                    // The goal as you type; the words are the count taken when typing pauses.
                    goal = remember(frontMatter) { if (frontMatter.isEmpty()) null else com.daffyderp.rhylotic.core.model.WordGoal.goal(frontMatter + "\n") }
                        ?.let { com.daffyderp.rhylotic.core.model.WordGoal.Progress(it, metaWords) },
                    session = sessionHere,
                    words = metaWords,
                    reminder = remember(frontMatter) { if (frontMatter.isEmpty()) null else com.daffyderp.rhylotic.core.model.NoteReminders.read(frontMatter + "\n") },
                    today = statsLine?.takeIf { !state.formatted },
                )
                val frontKeysShown = remember(chips.looks, chips.goal != null, chips.reminder) { chips.frontKeys }
                // Cover, title, meta, goal, tags and fields: above the text in both modes.
                val header: @Composable () -> Unit = {
                    cover?.let { CoverImage(it, Modifier.padding(top = s.xs, bottom = s.lg)) }
                    // A daily note keeps its ISO title (it sorts and links: it is the note's identity), but
                    // reads as words: in Read the date in words is the title with the ISO date small under
                    // it; in Write the ISO title stays editable with the words under it.
                    val titleDay = remember(state.title) { com.daffyderp.rhylotic.core.model.DailyNotes.dateOf(state.title) }
                    if (titleDay != null && state.formatted) {
                        val words = com.daffyderp.rhylotic.core.model.DailyNotes.heading(titleDay)
                        Text(
                            words, style = MaterialTheme.typography.displaySmall.copy(color = Rhy.palette.ink),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("daily-title")
                                .semantics { heading() }
                                .clickable(onClickLabel = "Edit title", onClick = { actions.onFormatted(false) }),
                        )
                        Text(state.title.trim(), style = Rhy.type.meta.copy(fontFeatureSettings = "lnum, tnum"), color = Rhy.palette.inkSoft, modifier = Modifier.padding(top = s.xs).testTag("daily-iso"))
                    } else {
                        TitleField(state.title, actions.onTitle, readOnly = state.formatted, onTapReadOnly = { actions.onFormatted(false) }, focus = titleFocus, onEnter = ::titleEnter)
                        titleDay?.let { d ->
                            Text(com.daffyderp.rhylotic.core.model.DailyNotes.heading(d), style = Rhy.type.caption.copy(fontSize = 17.sp, lineHeight = 24.sp), color = Rhy.palette.inkSoft, modifier = Modifier.padding(top = s.xs))
                        }
                    }
                    // The count is in the goal chip when there is one ("66/3,000"), so not here twice.
                    val meta = metaParts(state.note?.updatedAt, metaWords, state.saved, withWords = chips.goal == null)
                    if (meta.isNotEmpty()) MetaLine(meta, style = Rhy.type.meta, color = Rhy.palette.inkSoft, modifier = Modifier.padding(top = s.sm))
                    // The note's mark, status and star, its goal, a session, its reminder, the day's
                    // words and its tags: one wrapping row of chips, each opening its slip.
                    EditorChipRow(
                        chips,
                        onSlip = { slip -> if (slip.depth != null) namingVersion = null; openSlip.value = slip },
                        onPause = { com.daffyderp.rhylotic.feature.notes.editor.WritingSessions.pause(appContext) },
                        onResume = { com.daffyderp.rhylotic.feature.notes.editor.WritingSessions.resume(appContext) },
                        modifier = Modifier.padding(top = if (meta.isEmpty()) s.sm else 0.dp, bottom = s.sm),
                        tags = {
                            TagChips(
                                explicit = state.tags,
                                inline = inlineTags,
                                known = knownTags,
                                onAdd = actions.onAddTag,
                                onRemove = actions.onRemoveTag,
                            )
                        },
                    )
                    val day = remember(state.title) { com.daffyderp.rhylotic.core.model.DailyNotes.dateOf(state.title) }
                    if (day != null && daily != null) DailyStrip(
                        today = daily.today, selected = day, withNotes = daily.withNotes, onDay = { if (it != day) daily.onDay(it) },
                        modifier = Modifier.padding(bottom = s.md),
                    )
                    if (collection != null) {
                        PropertiesPanel(
                            collection, field.text,
                            onBody = { b -> applyEdit(Edit(b, minOf(field.selection.start, b.length), minOf(field.selection.start, b.length))) },
                            onPickPicture = actions.onPickFieldPicture,
                            modifier = Modifier.padding(bottom = s.lg),
                        )
                    }
                }
                // Reading and writing cross over with a soft spring, not a cut.
                androidx.compose.animation.AnimatedContent(
                    targetState = state.formatted,
                    transitionSpec = {
                        (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 60)) +
                            androidx.compose.animation.scaleIn(com.daffyderp.rhylotic.core.designsystem.RhyMotion.gentle(), initialScale = 0.985f)) togetherWith
                            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120))
                    },
                    contentAlignment = Alignment.TopCenter,
                    label = "morph",
                ) { formatted ->
                    if (formatted) {
                        // A lazy list: a 100,000-word manuscript composes and lays out only the paragraphs on
                        // screen (as a plain column it drew every one at once and froze on opening).
                        val blocks = rememberMarkdownBlocks(
                            md = state.body,
                            onWikiLink = actions.onWikiLink,
                            onToggleTask = { line -> actions.onBody(toggleTaskAtLine(state.body, line)) },
                            dropCap = reading.dropCap,
                            title = state.title,
                        )
                        readShown[0] = blocks.visible
                        LaunchedEffect(readFrom) {
                            val (at, y) = readFrom ?: return@LaunchedEffect
                            if (state.body.isBlank()) { readFrom = null; return@LaunchedEffect }
                            val md = state.body; val title = state.title
                            val block = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { ReadPlace.blockAt(md, title, at) }
                            val pos = blocks.visible.indexOfLast { it <= block }.coerceAtLeast(0)
                            readList.scrollToItem(1 + pos)
                            readList.dispatchRawDelta(-y.toFloat())
                            readAnchor = Triple(readList.firstVisibleItemIndex, readList.firstVisibleItemScrollOffset, at to y)
                            readFrom = null
                        }
                        androidx.compose.runtime.CompositionLocalProvider(LocalReadingMargin provides readingMargin, LocalSketchOpener provides openSketch.value) {
                        LazyColumn(
                            Modifier.widthIn(max = s.readingWidth).fillMaxSize().testTag("read-page"),
                            state = readList,
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = s.gutter, end = s.gutter, bottom = s.xxxl * 2),
                        ) {
                            item(key = "header") { header() }
                            if (state.body.isBlank()) item(key = "empty") {
                                Text(
                                    "Nothing written yet. Tap here or Write to start.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.heightIn(min = 48.dp).clickable { actions.onFormatted(false) },
                                )
                            } else blocks.visible.forEachIndexed { n, i ->
                                item(key = "block-$i") {
                                    Box(Modifier.fillMaxWidth().padding(top = if (n == 0) 0.dp else MARKDOWN_BLOCK_GAP)) { blocks.render(i) }
                                }
                            }
                            if (backlinks.isNotEmpty()) item(key = "backlinks") {
                                Column {
                                    Spacer(Modifier.height(s.xxl))
                                    RhyRule()
                                    com.daffyderp.rhylotic.core.designsystem.RhySectionLabel("Linked from", Modifier.padding(top = s.lg, bottom = s.sm))
                                    backlinks.forEach { n ->
                                        Text(
                                            n.displayTitle,
                                            style = MaterialTheme.typography.titleMedium.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                                            color = Rhy.palette.accent,
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { actions.onOpenNote(n.id) }.padding(vertical = s.md),
                                        )
                                    }
                                }
                            }
                            if (mentions.isNotEmpty()) item(key = "mentions") { UnlinkedMentions(mentions, onOpen = actions.onOpenNote, onLink = actions.onLinkMention) }
                        }
                        }
                    } else {
                        // Writing: the native live-preview editor; the header scrolls with the text in the
                        // same native scroll container, so the two move together frame for frame.
                        val uri = androidx.compose.ui.platform.LocalUriHandler.current
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                            com.daffyderp.rhylotic.feature.notes.editor.LiveMarkdownEditor(
                                value = field,
                                onEdits = { edits, text ->
                                    // While find is open, its highlights move with the edit until the next result lands.
                                    var marks = marksFor(field.text)
                                    if (marks.isNotEmpty()) {
                                        for (e in edits) marks = com.daffyderp.rhylotic.core.model.TextFind.shifted(marks, e.at, e.removed, e.inserted)
                                        carried = CarriedMarks(text, query, findOptions, marks)
                                    }
                                    if (longOn) longMarks.edited(edits, text)
                                },
                                onValueChange = {
                                    pastedLink = if (it.text != field.text) MarkdownEditing.pastedUrl(field.text, it.text) else pastedLink
                                    field = it; if (sentBodies.needsSending(it.text, state.body)) { sentBodies.sent(it.text); actions.onBody(it.text) }
                                },
                                // The whole width scrolls; the text keeps the reading column, centred (as Read's is).
                                modifier = Modifier.fillMaxSize().clipToBounds().testTag("editor").semantics { contentDescription = "Note text" },
                                hint = "Write in Markdown. Link notes with [[double brackets]], tag with #words.",
                                focusMode = focusOn,
                                typewriter = typewriterOn,
                                matches = if (longOn) longShown else matches,
                                currentMatch = if (longOn) longMarks.current else current,
                                historyKey = state.note?.takeIf { !state.isLocked }?.id,
                                loadHistory = undoStore::load,
                                saveHistory = undoStore::save,
                                onLinkTap = { target, wiki ->
                                    when {
                                        wiki -> actions.onWikiLink(target)
                                        // A file or recording kept with the note opens in the phone's own viewer or player.
                                        target.startsWith("att:") -> attachments?.open(target.removePrefix("att:"))
                                        else -> runCatching { uri.openUri(target) }
                                    }
                                },
                                onEscape = { if (insertShowing) { closeInsert(); true } else if (highlightOpen || formatSlip) { highlightOpen = false; formatSlip = false; true } else false },
                                onSelectionAction = { action, a, b ->
                                    val e = Edit(field.text, a.coerceIn(0, field.text.length), b.coerceIn(0, field.text.length))
                                    when (action) {
                                        com.daffyderp.rhylotic.feature.notes.editor.SelectionAction.FORMAT -> { formatSlip = true; insertOpen = false; highlightOpen = false }
                                        com.daffyderp.rhylotic.feature.notes.editor.SelectionAction.LINK -> applyEdit(MarkdownEditing.link(e))
                                        com.daffyderp.rhylotic.feature.notes.editor.SelectionAction.TASK -> applyEdit(MarkdownEditing.makeTasks(e))
                                        com.daffyderp.rhylotic.feature.notes.editor.SelectionAction.COPY_MARKDOWN ->
                                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(MarkdownEditing.markdownOf(e.text, e.start, e.end)))
                                        com.daffyderp.rhylotic.feature.notes.editor.SelectionAction.SEARCH ->
                                            e.text.substring(e.start, e.end).replace(Regex("\\s+"), " ").trim().take(100).takeIf { it.isNotEmpty() }?.let(actions.onSearchFor)
                                        com.daffyderp.rhylotic.feature.notes.editor.SelectionAction.LOOK_UP ->
                                            lookUpRange(e.text, e.start, e.end)?.let { r -> lookUp = e.text.substring(r) to r }
                                    }
                                },
                                // Room after the last line: with typewriter scrolling, enough (58% of what is visible,
                                // so it follows the keyboard opening and closing) for the line being written at the end
                                // of a note to sit where every other line does, 42% down, rather than low on the page.
                                padding = androidx.compose.foundation.layout.PaddingValues(
                                    start = readingMargin, end = readingMargin,
                                    bottom = if (typewriterOn) maxOf(s.xxxl * 2, visibleHeight * (1f - com.daffyderp.rhylotic.feature.notes.editor.LiveEditText.TYPEWRITER_LINE)) else s.xxxl * 2,
                                ),
                                header = { Column(Modifier.fillMaxWidth().padding(horizontal = readingMargin)) { header() } },
                                // On an image line, its size picker is attached under the line itself.
                                accessoryAt = imageHere?.first,
                                accessory = imageHere?.let { (a, b, img) ->
                                    {
                                        val sketchId = img.target.removePrefix("att:").takeIf { img.target.startsWith("att:") && attachments?.file(it + com.daffyderp.rhylotic.core.model.Sketch.STROKES) != null }
                                        ImageSizeSlip(img.width, Modifier.padding(horizontal = readingMargin), onEditSketch = sketchId?.let { id -> { editSketch(id) } }) { w ->
                                            com.daffyderp.rhylotic.core.model.ImageMarkup.withWidth(field.text.substring(a, b), w)?.let { line ->
                                                val t = field.text.replaceRange(a, b, line)
                                                applyEdit(Edit(t, a + line.length, a + line.length))
                                            }
                                        }
                                    }
                                },
                                title = state.title,
                                frontKeysShown = frontKeysShown,
                                onView = { liveView.value = it },
                                onHistoryState = { u, r -> canUndo = u; canRedo = r },
                                comments = anchors.map { (c, r) -> c.id to r } + listOfNotNull(
                                    // While a comment is being written, its words are marked in the text (as a comment's are).
                                    commentDraft?.let { (q, at) -> (DRAFT_COMMENT_ID to (at until at + q.length)).takeIf { at >= 0 && at + q.length <= field.text.length && q.isNotEmpty() } },
                                ),
                                onCommentTap = { id -> if (id != DRAFT_COMMENT_ID) { commentFocus = id; commentsOpen = true } },
                                onCommentRequest = if (canComment) ({ requestComment() }) else null,
                                imageFile = attachments?.let { r -> { target: String -> target.removePrefix("att:").takeIf { target.startsWith("att:") }?.let(r::file) } },
                                onShortcut = { key, shift ->
                                    when (key) {
                                        android.view.KeyEvent.KEYCODE_N -> { actions.onNewNote(); true }
                                        android.view.KeyEvent.KEYCODE_F -> { if (shift) actions.onSearchAll() else { if (!findOpen) replaceOpen = false; findOpen = true }; true }
                                        android.view.KeyEvent.KEYCODE_SLASH -> { shortcutsOpen = true; true }
                                        android.view.KeyEvent.KEYCODE_E -> { actions.onFormatted(true); true }
                                        android.view.KeyEvent.KEYCODE_O -> { outlineOpen = true; true }
                                        android.view.KeyEvent.KEYCODE_R -> { if (canResearch) researchOpen = !showResearch; canResearch }
                                    android.view.KeyEvent.KEYCODE_P -> { actions.onQuickSwitch(); true }
                                    android.view.KeyEvent.KEYCODE_D -> { actions.onToday(); true }
                                        android.view.KeyEvent.KEYCODE_M -> { if (canComment) requestComment(); canComment }
                                        else -> false
                                    }
                                },
                            )
                            DisposableEffect(Unit) { onDispose { liveView.value = null; canUndo = false; canRedo = false } }
                            // The table editor lies over the page in the same window; the note's editor
                            // stays alive under it, so writing the table back is one step Undo can take.
                            sketching?.let { target ->
                                androidx.compose.foundation.layout.Box(Modifier.matchParentSize().background(Rhy.palette.page)) {
                                    SketchEditor(
                                        initial = target.sketch,
                                        onCancel = { sketching = null },
                                        onDone = { sketch, png ->
                                            val store = actions.storeAttachment
                                            if (store != null) insertScope.launch {
                                                // A new picture each time (so no cached copy of the old one shows), its strokes beside it.
                                                val id = java.util.UUID.randomUUID().toString()
                                                store(id, "Sketch.png", "image/png", png)
                                                store(id + com.daffyderp.rhylotic.core.model.Sketch.STROKES, "Sketch.strokes", "text/plain", sketch.encode().toByteArray())
                                                val old = target.pictureId?.let { pictureLine(it) }
                                                if (old != null) {
                                                    val (a, b, img) = old
                                                    val line = field.text.substring(a, b).replace(img.target, "att:$id")
                                                    applyEdit(Edit(field.text.replaceRange(a, b, line), a + line.length))
                                                } else applyEdit(MarkdownEditing.insertBlock(editNow(), InsertMarkdown.picture(id)))
                                                sketching = null
                                            } else sketching = null
                                        },
                                    )
                                }
                            }
                            tableEditing?.let { (t, at) ->
                                androidx.compose.foundation.layout.Box(Modifier.matchParentSize().background(Rhy.palette.page)) {
                                    TableEditor(
                                        initial = t, isNew = at == null,
                                        onCancel = { tableEditing = null },
                                        onDone = { done ->
                                            val text = field.text
                                            val md = done.render()
                                            val edit = if (at != null) Edit(text.replaceRange(at.first, at.last, md), at.first + md.length, at.first + md.length)
                                            else {
                                                // A new table goes on its own lines at the cursor.
                                                val c = field.selection.start.coerceIn(0, text.length)
                                                val head = text.substring(0, c); val tail = text.substring(c)
                                                val before = when { c == 0 || head.endsWith("\n\n") -> ""; head.endsWith("\n") -> "\n"; else -> "\n\n" }
                                                val after = when { tail.isEmpty() || tail.startsWith("\n\n") -> ""; tail.startsWith("\n") -> "\n"; else -> "\n\n" }
                                                val ins = before + md + after
                                                Edit(text.substring(0, c) + ins + text.substring(c), c + before.length + md.length, c + before.length + md.length)
                                            }
                                            applyEdit(edit)
                                            tableEditing = null
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (showResearch && researchBeside) ResearchSidePane(
                research!!, researchChosen, onChoose = { researchChosen = it }, onOpen = actions.onOpenNote, onClose = { researchOpen = false },
                onWikiLink = actions.onWikiLink, modifier = Modifier.width(paneWidth),
            )
            }
        }
    }
    if (research != null && !researchBeside) ResearchSheet(
        visible = researchSheetUp, shelf = research, chosen = researchChosen, onChoose = { researchChosen = it }, onOpen = actions.onOpenNote,
        onClose = { researchOpen = false }, onWikiLink = actions.onWikiLink,
    )
    }

    if (shortcutsOpen) RhySheet(onDismissRequest = { shortcutsOpen = false }) { ShortcutsSheet() }
    if (commentsOpen) RhySheet(onDismissRequest = { commentsOpen = false }) {
        CommentsPanel(
            comments = comments, text = field.text, focus = commentFocus,
            onGoTo = { _, r -> commentsOpen = false; field = field.copy(selection = TextRange(r.first, r.last + 1)); revealAt = r.first },
            onEdit = { c -> commentsOpen = false; commentEditing = c },
            onResolve = { c, done -> actions.onResolveComment(c.id, done) },
            onDelete = { c -> actions.onDeleteComment(c.id) },
        )
    }
    if (outlineOpen) RhySheet(onDismissRequest = { outlineOpen = false }) {
        fun moved(m: com.daffyderp.rhylotic.core.model.Outline.Moved?) {
            m ?: return
            applyEdit(Edit(m.text, m.start, m.start), keepVersion = true)
            revealAt = m.start
        }
        OutlinePanel(
            text = field.text, cursor = field.selection.start,
            onJump = { h -> outlineOpen = false; field = field.copy(selection = TextRange(h.start)); revealAt = h.start },
            onMove = { i, before -> moved(com.daffyderp.rhylotic.core.model.Outline.move(field.text, i, before)) },
            onMoveUp = { i -> moved(com.daffyderp.rhylotic.core.model.Outline.moveUp(field.text, i)) },
            onMoveDown = { i -> moved(com.daffyderp.rhylotic.core.model.Outline.moveDown(field.text, i)) },
        )
    }
    if (infoOpen && state.note != null) RhySheet(onDismissRequest = { infoOpen = false }) {
        val note = state.note
        // Worked out off the main thread (a long note's counts and links), once per opening and text.
        val facts by androidx.compose.runtime.produceState<NoteFacts?>(null, field.text, note.tags) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { NoteFacts.of(field.text, note.tags) }
        }
        val where by androidx.compose.runtime.produceState<NoteWhereabouts?>(null, note.folderId, facts?.attachmentIds) {
            facts?.let { f -> value = actions.whereabouts(note.folderId, f.attachmentIds) }
        }
        facts?.let { f ->
            NoteInfoPanel(
                title = state.title, createdAt = note.createdAt, updatedAt = note.updatedAt, facts = f, whereabouts = where,
                backlinks = backlinks.map { it.id to it.displayTitle }, versions = versions.size,
                onOpenLink = { t -> infoOpen = false; actions.onWikiLink(t) },
                onOpenNote = { id -> infoOpen = false; actions.onOpenNote(id) },
                onOpenAttachment = { id -> attachments?.open(id) },
                onVersions = { infoOpen = false; historyOpen = true },
                onWritingTools = { infoOpen = false; toolsOpen = true },
            )
        } ?: androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(160.dp))
    }
    if (shareOpen) ShareNoteSheet(onPick = { f -> shareOpen = false; actions.onShare?.invoke(f) }, onDismiss = { shareOpen = false })
    if (toolsOpen && state.note != null) RhySheet(onDismissRequest = { toolsOpen = false }) {
        // Worked out off the main thread, once per opening (and again if the line changes nothing: it is the same text).
        val analysis by androidx.compose.runtime.produceState<com.daffyderp.rhylotic.core.model.WritingAnalysis.Result?>(null, field.text) {
            val text = field.text
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { com.daffyderp.rhylotic.core.model.WritingAnalysis.analyse(text) }
        }
        WritingToolsPanel(
            title = state.title, analysis = analysis, longOver = longOver, onLongOver = { longOver = it },
            onHighlightLong = {
                toolsOpen = false; findOpen = false; query = ""
                if (state.formatted) actions.onFormatted(false)
                longMarks.current = 0; longOn = true
            },
            onFindWord = { w ->
                toolsOpen = false
                if (state.formatted) actions.onFormatted(false)
                // Every place the word stands, whole words only, from the top.
                findOptions = com.daffyderp.rhylotic.core.model.TextFind.Options(wholeWord = true)
                replaceOpen = false; query = w; jumpFrom = 0; findOpen = true
            },
        )
    }
    lookUp?.let { (word, r) ->
        RhySheet(onDismissRequest = { lookUp = null }) {
            LookUpPanel(word, onReplace = { syn ->
                lookUp = null
                // The words are still where they were (nothing can be typed under the sheet): one edit, one Undo step.
                if (r.last < field.text.length && field.text.substring(r) == word) applyEdit(Edit(field.text.replaceRange(r, syn), r.first + syn.length, r.first + syn.length))
            })
        }
    }
    if (lockDialog) {
        val (setUp, open, _) = actions.vault()
        LockDialog(setUp, open, actions.onLock, onDismiss = { lockDialog = false })
    }
    if (historyOpen) {
        // Opens all the way: its button sits under the list, so a half-open sheet would hide it.
        RhySheet(onDismissRequest = { historyOpen = false }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            VersionHistoryPanel(
                versions = versions, current = field.text,
                // Either is one step Undo takes out again. Undo is the writing view's, so from Read the
                // note opens for writing first and the text is put back once the editor is there.
                onRestoreWhole = { v -> historyOpen = false; if (liveView.value != null) actions.onRestoreVersion(v) else { restoreLater = { actions.onRestoreVersion(v) }; actions.onFormatted(false) } },
                onRestoreParagraph = { r -> if (liveView.value != null) applyEdit(Edit(r.text, r.at, r.at)) else { historyOpen = false; restoreLater = { applyEdit(Edit(r.text, r.at, r.at)) }; actions.onFormatted(false) } },
                onName = if (state.isLocked) null else ({ v -> historyOpen = false; namingVersion = v; depthSlip = DepthSlip.SNAPSHOT }),
                onSnapshot = if (state.isLocked) null else ({ historyOpen = false; namingVersion = null; depthSlip = DepthSlip.SNAPSHOT }),
            )
        }
    }
}

@Composable
private fun TitleField(
    value: String, onChange: (String) -> Unit, readOnly: Boolean, onTapReadOnly: () -> Unit,
    focus: androidx.compose.ui.focus.FocusRequester? = null,
    /** Enter (the keyboard's key or a hardware one) at the title: go on into the text. */
    onEnter: () -> Unit = {},
) {
    val style = MaterialTheme.typography.displaySmall.copy(color = Rhy.palette.ink)
    if (readOnly) {
        Text(
            value.ifBlank { "Untitled" },
            style = style.copy(color = if (value.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else style.color),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Edit title", onClick = onTapReadOnly),
        )
        return
    }
    BasicTextField(
        value = value,
        onValueChange = { v ->
            // One Enter typed (not a pasted line break): the title stays as it was and the writer
            // moves on into the text. It used to become a space at the end of the title.
            val typedEnter = v.length == value.length + 1 && v.count { it == '\n' } == 1 + value.count { it == '\n' } &&
                v.replaceFirst("\n", "") == value
            if (typedEnter) onEnter() else onChange(v.replace("\n", " "))
        },
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { onEnter() }),
        modifier = Modifier.fillMaxWidth().let { if (focus != null) it.focusRequester(focus) else it }.semantics { contentDescription = "Title" },
        decorationBox = { inner ->
            Box {
                // The title field's only label, so inkSoft (4.5:1), not a faint mark.
                if (value.isEmpty()) Text("Title", style = style.copy(color = Rhy.palette.inkSoft))
                inner()
            }
        },
    )
}

/** The comment being written: its words are marked in the text under this id while the slip is open. */
private const val DRAFT_COMMENT_ID = -1L

/** The Write | Read switch's largest text scale (see the top bar). */
private const val VIEW_SWITCH_MAX_FONT_SCALE = 1.3f

/** No-break space: binds a number to its unit ("102\u00A0words") so a line never breaks between them. */
private const val NBSP = '\u00A0'

/** Between the meta line's parts: the dot binds to the part before it, the break comes after. */
internal const val MetaSeparator = "$NBSP$NBSP·  "

/**
 * The header's meta line: "Edited 2h ago · 102 words · 3 min read". Each part holds together (its
 * spaces are no-break), so it never breaks inside "102 words". As drawn ([MetaLine]) a line never
 * ends on a dangling dot: where it has to wrap, the separator is replaced by the line break.
 */
internal fun metaLine(updatedAt: Long?, body: String, saved: Boolean, now: Long = System.currentTimeMillis()): String =
    metaParts(updatedAt, body, saved, now).joinToString(MetaSeparator)

/**
 * The meta line's [parts] set in lines no wider than fit says (by [width], in the same units as
 * [max]): parts joined by [MetaSeparator] while they fit, and a line break in place of the separator
 * where they don't, so no line ends with a "·" and none starts with one. A part too wide for a line
 * alone still gets a line of its own.
 */
internal fun wrapMeta(parts: List<String>, max: Int, width: (String) -> Int): String {
    if (parts.isEmpty()) return ""
    val lines = mutableListOf(parts.first())
    for (part in parts.drop(1)) {
        val joined = lines.last() + MetaSeparator.replace(' ', NBSP) + part // as wide as the joined line, measured unbroken
        if (width(joined) <= max) lines[lines.lastIndex] = lines.last() + MetaSeparator + part else lines += part
    }
    return lines.joinToString("\n")
}

/** The meta line as drawn: [wrapMeta] at this width and style. */
@Composable
private fun MetaLine(parts: List<String>, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier, tag: String = "editor-meta") {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val max = constraints.maxWidth
        val text = remember(parts, max, style, measurer) {
            wrapMeta(parts, max) { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
        }
        Text(text, style = style, color = color, modifier = Modifier.testTag(tag))
    }
}

internal fun metaParts(updatedAt: Long?, body: String, saved: Boolean, now: Long = System.currentTimeMillis()): List<String> =
    metaParts(updatedAt, Markdown.wordCount(body), saved, now)

/** The meta line's parts for a note of [words] words (counted elsewhere, so not on every keystroke). */
internal fun metaParts(updatedAt: Long?, words: Int, saved: Boolean, now: Long = System.currentTimeMillis(), withWords: Boolean = true): List<String> {
    val parts = mutableListOf<String>()
    if (updatedAt != null) {
        val r = relativeTime(updatedAt, now)
        parts += when {
            r == "now" -> "Edited just now"
            r.length <= 4 -> "Edited $r ago" // short forms like "5m", "3h", "2d"
            else -> "Edited $r" // a full date
        }
    }
    if (withWords) parts += if (words == 1) "1 word" else "%,d words".format(words)
    com.daffyderp.rhylotic.core.model.TextFind.readingMinutes(words).takeIf { it >= 2 }?.let { parts += "$it min read" }
    if (!saved) parts += "Saving…"
    return parts.map { it.replace(' ', NBSP) }
}

/** Matches of [query] under [options] in [text] (the text they were found in, to tell when they are stale). */
/** Find highlights moved through edits made since the last result: the [text] and search they belong to. */
private data class CarriedMarks(val text: String, val query: String, val options: com.daffyderp.rhylotic.core.model.TextFind.Options, val ranges: List<IntRange>)

private data class FindResult(
    val text: String = "", val query: String = "", val options: com.daffyderp.rhylotic.core.model.TextFind.Options = com.daffyderp.rhylotic.core.model.TextFind.Options(),
    val found: com.daffyderp.rhylotic.core.model.TextFind.Found = com.daffyderp.rhylotic.core.model.TextFind.Found(emptyList()),
)

/** Find waits this long after the last keystroke before searching again. */
private const val FIND_DEBOUNCE_MS = 120L
/** How long typing must pause before comments whose words moved far are looked for through the whole note. */
private const val COMMENT_SEARCH_DELAY_MS = 400L
/** Replace all may work this long on a pattern before giving up ("Pattern too slow"). */
private const val REPLACE_BUDGET_MS = 2_000L
/** Replace (one match) runs on the main thread, so it gets find's budget: past it, "Pattern too slow". */
internal const val REPLACE_ONE_BUDGET_MS = 300L

/**
 * Find in note: the query on a row of its own (the field takes the width, Close at its end), then
 * where you are among the matches and the way through. On a wide window at ordinary text sizes it
 * is one row; elsewhere the count sits under the field, so it never squeezes or covers the query.
 */
@Composable
internal fun FindBar(
    query: String, matches: Int, current: Int, onQuery: (String) -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onClose: () -> Unit,
    options: com.daffyderp.rhylotic.core.model.TextFind.Options = com.daffyderp.rhylotic.core.model.TextFind.Options(),
    onOptions: ((com.daffyderp.rhylotic.core.model.TextFind.Options) -> Unit)? = null,
    replacement: String = "",
    onReplacement: ((String) -> Unit)? = null,
    onReplace: () -> Unit = {},
    onReplaceAll: () -> Unit = {},
    error: String? = null,
    initiallyExpanded: Boolean = false,
    /** A search is under way: the count shown is the last one, and "No matches" waits for the answer. */
    searching: Boolean = false,
    /** Replace all just changed this many: said in place of "No matches" until the text or the search changes. */
    replaced: Int? = null,
) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    // Find and replace chosen while find is already open: the replacement opens out.
    LaunchedEffect(initiallyExpanded) { if (initiallyExpanded) expanded = true }
    // A slip of paper under the bar: the word, the count in figures, and the way through; opened
    // further, the replacement and how to match.
    val pal = Rhy.palette
    val s = Rhy.spacing
    val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val fieldStyle = MaterialTheme.typography.bodyLarge.copy(color = pal.ink)
    // The placeholders are each field's only label: inkSoft, one line, an ellipsis before they would wrap.
    val hintStyle = Rhy.type.caption.copy(fontSize = 16.sp)
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.readingColumn().testTag("find-slip").padding(horizontal = s.md, vertical = s.xs)) {
        val oneRow = maxWidth >= FIND_ONE_ROW_WIDTH && fontScale <= FIND_INLINE_MAX_FONT_SCALE
        // Replace and All fit beside the replacement on any phone at ordinary sizes.
        val replaceInline = fontScale <= FIND_INLINE_MAX_FONT_SCALE
        val count: @Composable (Modifier) -> Unit = { m ->
            Text(
                when {
                    query.isBlank() -> ""; error != null -> "Pattern?"
                    // Until the search after it lands, the count is the old text's: say what was done instead.
                    replaced != null && (matches == 0 || searching) -> if (replaced == 1) "Replaced 1" else "Replaced $replaced"
                    matches == 0 -> if (searching) "" else "No matches"; else -> "${current + 1} of $matches"
                },
                style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = if (query.isNotBlank() && matches == 0 && !searching && replaced == null) pal.danger else pal.inkSoft,
                maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = m.testTag("find-count").semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
            )
        }
        val steps: @Composable () -> Unit = {
            IconButton(onClick = onPrevious, enabled = matches > 0) { androidx.compose.material3.Icon(RhyIcons.ChevronUp, contentDescription = "Previous match") }
            IconButton(onClick = onNext, enabled = matches > 0) { androidx.compose.material3.Icon(RhyIcons.ChevronDown, contentDescription = "Next match") }
            if (onOptions != null) IconButton(onClick = { expanded = !expanded }) {
                androidx.compose.material3.Icon(RhyIcons.More, contentDescription = if (expanded) "Hide replace and options" else "Replace and options")
            }
        }
        Column(
            Modifier.fillMaxWidth()
                .raisedSurface(pal, com.daffyderp.rhylotic.core.designsystem.RhyShapes.control)
                .clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = s.lg, end = s.xs), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(RhyIcons.Search, contentDescription = null, tint = pal.accent, modifier = Modifier.size(20.dp))
                BasicTextField(
                    query, onQuery, singleLine = true,
                    textStyle = fieldStyle,
                    cursorBrush = SolidColor(pal.accent),
                    keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onNext() }),
                    modifier = Modifier.weight(1f).widthIn(min = FIND_FIELD_MIN_WIDTH).padding(horizontal = s.sm).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically)
                        .focusRequester(focus).testTag("find-field").semantics { contentDescription = "Find in note" },
                    decorationBox = { inner -> Box { if (query.isEmpty()) Text("Find in note", style = hintStyle, color = pal.inkSoft, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis); inner() } },
                )
                if (oneRow) { count(Modifier.padding(end = s.xs)); steps() }
                IconButton(onClick = onClose, modifier = Modifier.testTag("find-close")) { androidx.compose.material3.Icon(RhyIcons.Close, contentDescription = "Close find") }
            }
            if (!oneRow) {
                // Under the field, its count lined up with the typed word; the steps at the end.
                Row(Modifier.fillMaxWidth().padding(start = s.lg + 20.dp + s.sm, end = s.xs), verticalAlignment = Alignment.CenterVertically) {
                    count(Modifier.weight(1f).padding(end = s.sm))
                    steps()
                }
            }
            if (expanded && onOptions != null) {
                com.daffyderp.rhylotic.core.designsystem.RhyRule()
                val replaceField: @Composable (Modifier) -> Unit = { m ->
                    BasicTextField(
                        replacement, { onReplacement?.invoke(it) }, singleLine = true,
                        textStyle = fieldStyle,
                        cursorBrush = SolidColor(pal.accent),
                        modifier = m.padding(horizontal = s.sm).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).testTag("find-replace-field").semantics { contentDescription = "Replace with" },
                        decorationBox = { inner ->
                            Box {
                                if (replacement.isEmpty()) Text(
                                    if (options.regex) "Replace with ($1 for a group)" else "Replace with", style = hintStyle, color = pal.inkSoft,
                                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                )
                                inner()
                            }
                        },
                    )
                }
                val buttons: @Composable () -> Unit = {
                    com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = onReplace, enabled = matches > 0) { Text("Replace", maxLines = 1, softWrap = false) }
                    com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = onReplaceAll, enabled = matches > 0) { Text("Replace all", maxLines = 1, softWrap = false) }
                }
                // Replace and Replace all sit beside the replacement when it keeps its 120 dp there;
                // otherwise (large text, a narrow phone) the replacement keeps the row and they come under it.
                val fieldStart = s.lg; val fieldEnd = s.sm
                androidx.compose.ui.layout.Layout(
                    contents = listOf(
                        {
                            Row(Modifier.padding(start = fieldStart, end = fieldEnd), verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.Icon(RhyIcons.Quill, contentDescription = null, tint = pal.inkSoft, modifier = Modifier.size(20.dp))
                                replaceField(Modifier.weight(1f).widthIn(min = FIND_FIELD_MIN_WIDTH))
                            }
                        },
                        { Row(Modifier.padding(end = s.sm), verticalAlignment = Alignment.CenterVertically) { buttons() } },
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("find-replace-row"),
                ) { (fieldM, buttonsM), c ->
                    val w = c.maxWidth
                    val loose = c.copy(minWidth = 0, minHeight = 0)
                    val b = buttonsM.single().measure(loose)
                    val fieldNeeds = (fieldStart + 20.dp + FIND_FIELD_MIN_WIDTH + fieldEnd).roundToPx()
                    val inline = replaceInline && w - b.width >= fieldNeeds
                    val f = fieldM.single().measure(androidx.compose.ui.unit.Constraints.fixedWidth(if (inline) w - b.width else w).copy(minHeight = 0, maxHeight = c.maxHeight))
                    if (inline) {
                        val h = maxOf(f.height, b.height)
                        layout(w, h) { f.place(0, (h - f.height) / 2); b.place(w - b.width, (h - b.height) / 2) }
                    } else layout(w, f.height + b.height) { f.place(0, 0); b.place(w - b.width, f.height) }
                }
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth().padding(start = s.lg, end = s.lg, bottom = s.sm),
                    horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs),
                ) {
                    com.daffyderp.rhylotic.core.designsystem.RhyChip(options.matchCase, { onOptions(options.copy(matchCase = !options.matchCase)) }, label = { Text("Match case", maxLines = 1, softWrap = false) })
                    com.daffyderp.rhylotic.core.designsystem.RhyChip(options.wholeWord, { onOptions(options.copy(wholeWord = !options.wholeWord)) }, label = { Text("Whole words", maxLines = 1, softWrap = false) })
                    com.daffyderp.rhylotic.core.designsystem.RhyChip(options.regex, { onOptions(options.copy(regex = !options.regex)) }, label = { Text("Regex", maxLines = 1, softWrap = false) })
                }
                if (error != null) Text(error, style = Rhy.type.caption, color = pal.danger, modifier = Modifier.padding(start = s.lg, end = s.lg, bottom = s.sm))
            }
        }
    }
}

/** The find slip is one row only this wide and up to this text scale; else the count goes under the field. */
private val FIND_ONE_ROW_WIDTH = 560.dp
private const val FIND_INLINE_MAX_FONT_SCALE = 1.3f
/** The query and replacement fields never shrink below this, whatever shares their row. */
private val FIND_FIELD_MIN_WIDTH = 120.dp

/** After pasting a bare address: offer to make it a Markdown link named after the page's address. */
@Composable
fun PasteLinkBar(label: String, onAccept: () -> Unit, onDismiss: () -> Unit) {
    com.daffyderp.rhylotic.core.designsystem.RhyNotice(
        text = "Link to $label", icon = RhyIcons.Link,
        actionLabel = "Make it a link", onAction = onAccept, onDismiss = onDismiss, dismissLabel = "Keep as plain address",
        modifier = Modifier.readingColumn().padding(horizontal = Rhy.spacing.md, vertical = Rhy.spacing.xs),
    )
}

/**
 * Where a cursor at [caret] in [before] belongs in [after], when one stretch of text changed: a
 * cursor past the change moves with the words after it, one before it stays.
 */
internal fun shiftedCaret(before: String, after: String, caret: Int): Int {
    var p = 0
    val n = minOf(before.length, after.length)
    while (p < n && before[p] == after[p]) p++
    if (caret <= p) return caret.coerceIn(0, after.length)
    var q = 0
    while (q < before.length - p && q < after.length - p && before[before.length - 1 - q] == after[after.length - 1 - q]) q++
    val oldEnd = before.length - q
    return if (caret >= oldEnd) (caret + after.length - before.length).coerceIn(0, after.length) else (p + (after.length - before.length).coerceAtLeast(0)).coerceIn(0, after.length)
}

/**
 * Setting the note's word goal: a slip under the bar, as a comment is written, labelled WORD GOAL in
 * small caps; the number in figures, then Remove goal (when there is one), Cancel and Set goal.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun GoalSlip(current: Int?, onCancel: () -> Unit, onSet: (Int?) -> Unit) {
    var text by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(current?.toString().orEmpty()) }
    val pal = Rhy.palette
    val s = Rhy.spacing
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val n = text.filter(Char::isDigit).toIntOrNull()?.takeIf { it > 0 }
    Column(
        Modifier.readingColumn().padding(horizontal = s.md, vertical = s.xs)
            .raisedSurface(pal, com.daffyderp.rhylotic.core.designsystem.RhyShapes.control)
            .clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control)
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("goal-slip"),
    ) {
        Text("Word goal", style = Rhy.type.meta, color = pal.inkSoft, modifier = Modifier.testTag("goal-slip-label"))
        com.daffyderp.rhylotic.core.designsystem.RhyTextField(
            value = text, onValueChange = { v -> text = v.filter { it.isDigit() || it == ',' }.take(9) },
            placeholder = { Text("Words, such as 3000", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (n != null) onSet(n) }),
            modifier = Modifier.fillMaxWidth().padding(top = s.sm, end = s.sm).focusRequester(focus).semantics { contentDescription = "Words to write" },
        )
        androidx.compose.foundation.layout.FlowRow(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.End) {
            if (current != null) RhyTextButton(onClick = { onSet(null) }, contentColor = pal.ink) { Text("Remove goal", maxLines = 1, softWrap = false) }
            RhyTextButton(onClick = onCancel, contentColor = pal.ink) { Text("Cancel", maxLines = 1, softWrap = false) }
            RhyTextButton(onClick = { onSet(n) }, enabled = n != null) { Text("Set goal", maxLines = 1, softWrap = false) }
        }
    }
}




/** Space between the shortcut card's rows. */
private val SHORTCUT_ROW_GAP = 8.dp

/** Ctrl+/ : the keyboard shortcuts, set like a reference card. */
@Composable
fun ShortcutsSheet() {
    val s = Rhy.spacing
    val rows = listOf(
        "Ctrl B" to "Bold", "Ctrl I" to "Italic", "Ctrl K" to "Link to a note",
        "Ctrl Z" to "Undo", "Ctrl Shift Z" to "Redo",
        "Ctrl F" to "Find in this note", "Ctrl Shift F" to "Search every note", "Ctrl O" to "Outline", "Ctrl R" to "Research notes", "Ctrl M" to "Comment on the selection", "Ctrl E" to "Read (formatted view)",
        "Ctrl N" to "New note", "Ctrl D" to "Today’s note", "Ctrl P" to "Go to a note, or a command", "Ctrl /" to "This list",
    )
    // It scrolls: at large text the card is taller than the screen, and rows must keep their 48 dp.
    Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = s.gutter).padding(bottom = s.xl), verticalArrangement = Arrangement.spacedBy(SHORTCUT_ROW_GAP)) {
        Text("Keyboard shortcuts", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = s.md - SHORTCUT_ROW_GAP).semantics { heading() })
        rows.forEach { (keys, what) ->
            // Each row at least 48 dp, centred in it; the name takes the width and may wrap, and the
            // keys sit on its first line's baseline (not floating between two lines).
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("shortcut-row"), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.fillMaxWidth()) {
                    Text(what, style = Rhy.type.reading.copy(fontSize = 16.sp), color = Rhy.palette.ink, modifier = Modifier.weight(1f).alignByBaseline().testTag("shortcut-name"))
                    Text(keys, style = Rhy.type.meta, color = Rhy.palette.inkSoft, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = s.md).alignByBaseline().testTag("shortcut-keys"))
                }
            }
        }
    }
}


/**
 * With the cursor on an image line: how wide the picture is on the page, as one segmented control
 * attached under the line (Small, Medium, Large, Full): one lifted track, the chosen size in the
 * accent wash. The four share one row whenever their names fit (any phone at ordinary sizes); at
 * large text they go two and two, never three and one alone.
 */
@Composable
internal fun ImageSizeSlip(width: Int?, modifier: Modifier = Modifier, onEditSketch: (() -> Unit)? = null, onWidth: (Int?) -> Unit) {
    val s = Rhy.spacing
    val pal = Rhy.palette
    val sizes = listOf(33 to "Small", 50 to "Medium", 75 to "Large", null to "Full")
    val label = MaterialTheme.typography.labelLarge
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    // The track is a step brighter than the page on the dark themes (the sunken well read as a hole there).
    val track = if (pal.dark) androidx.compose.ui.graphics.lerp(pal.raised, pal.ink, 0.07f) else pal.sunken
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().padding(vertical = s.xs).testTag("image-size").semantics { contentDescription = "Picture size" }) {
        val widest = with(androidx.compose.ui.platform.LocalDensity.current) { sizes.maxOf { measurer.measure(it.second, label, maxLines = 1, softWrap = false).size.width }.toDp() }
        val perRow = if ((widest + SIZE_SEGMENT_PAD * 2) * sizes.size + SIZE_TRACK_PAD * 2 <= maxWidth) sizes.size else 2
        Column(verticalArrangement = Arrangement.spacedBy(s.xs)) {
            // A sketch opens again for drawing from its line.
            if (onEditSketch != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = onEditSketch, contentColor = pal.ink, modifier = Modifier.testTag("edit-sketch")) {
                    Icon(RhyIcons.Sketch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Edit sketch")
                }
            }
            for (line in sizes.chunked(perRow)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 2.dp).background(track, com.daffyderp.rhylotic.core.designsystem.RhyShapes.pill)
                        .padding(SIZE_TRACK_PAD).selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for ((w, name) in line) {
                        val on = width == w
                        Box(
                            Modifier.weight(1f).heightIn(min = 40.dp)
                                .background(if (on) pal.accentWash else androidx.compose.ui.graphics.Color.Transparent, com.daffyderp.rhylotic.core.designsystem.RhyShapes.pill)
                                .clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.pill)
                                .selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { onWidth(w) }
                                .padding(horizontal = SIZE_SEGMENT_PAD).testTag("image-size-$name"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(name, style = label.copy(fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.SemiBold else label.fontWeight), color = if (on) pal.accentDeep else pal.ink, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

/** The picture size control's inner padding: round the four segments, and either side of a name. */
private val SIZE_TRACK_PAD = 3.dp
private val SIZE_SEGMENT_PAD = 10.dp

/**
 * Items in one row when they fit; otherwise in as few rows as they need with the same number in
 * each (the last row may hold fewer, never one alone while another holds three), each row centred
 * on the start edge as a chip row is.
 */
@Composable
internal fun BalancedRow(gap: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content, modifier) { measurables, c ->
        val gapPx = gap.roundToPx()
        val items = measurables.map { it.measure(c.copy(minWidth = 0, minHeight = 0)) }
        if (items.isEmpty()) return@Layout layout(c.minWidth, c.minHeight) {}
        val max = c.maxWidth
        fun fits(perRow: Int) = items.chunked(perRow).all { row -> row.sumOf { it.width } + gapPx * (row.size - 1) <= max }
        // The most per row that fit, then spread evenly over the rows that takes.
        var perRow = items.size
        while (perRow > 1 && !fits(perRow)) perRow--
        val rows = (items.size + perRow - 1) / perRow
        perRow = (items.size + rows - 1) / rows
        val lines = items.chunked(perRow)
        val heights = lines.map { row -> row.maxOf { it.height } }
        val height = heights.sum() + gapPx / 2 * (lines.size - 1)
        layout(c.constrainWidth(if (c.hasBoundedWidth) max else lines.maxOf { r -> r.sumOf { it.width } + gapPx * (r.size - 1) }), c.constrainHeight(height)) {
            var y = 0
            lines.forEachIndexed { i, row ->
                var x = 0
                for (p in row) { p.place(x, y + (heights[i] - p.height) / 2); x += p.width + gapPx }
                y += heights[i] + gapPx / 2
            }
        }
    }
}


/** "Mentioned in": notes that name this one without linking it, each sentence with a Link button. */
@Composable
internal fun UnlinkedMentions(
    mentions: List<com.daffyderp.rhylotic.core.data.NotesRepository.Mention>,
    onOpen: (String) -> Unit,
    onLink: (String, IntRange) -> Unit,
) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    Column(Modifier.fillMaxWidth().padding(top = s.xl)) {
        RhyRule()
        com.daffyderp.rhylotic.core.designsystem.RhySectionLabel("Mentioned in · ${mentions.sumOf { it.ranges.size }}", Modifier.padding(top = s.lg))
        Text("These notes name this one without linking it.", style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(bottom = s.sm))
        mentions.forEach { m ->
            Text(
                m.noteTitle, style = MaterialTheme.typography.titleMedium.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic), color = pal.ink,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable { onOpen(m.noteId) }.padding(top = s.sm),
            )
            m.ranges.zip(m.contexts).take(3).forEach { (r, ctx) ->
                Row(Modifier.fillMaxWidth().testTag("mention-${m.noteId}-${r.first}"), verticalAlignment = Alignment.CenterVertically) {
                    Text(ctx, style = Rhy.type.reading.copy(fontSize = 15.sp), color = pal.inkSoft, modifier = Modifier.weight(1f).padding(end = s.sm))
                    com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = { onLink(m.noteId, r) }) { Text("Link") }
                }
            }
        }
    }
}
