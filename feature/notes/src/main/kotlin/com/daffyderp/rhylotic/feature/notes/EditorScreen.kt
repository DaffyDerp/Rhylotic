package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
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
import androidx.compose.material3.DropdownMenuItem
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
import com.daffyderp.rhylotic.core.designsystem.sharedElement
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.Note
import com.daffyderp.rhylotic.core.model.NoteVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

class EditorActions(
    val onBack: () -> Unit = {},
    val onTitle: (String) -> Unit = {},
    val onBody: (String) -> Unit = {},
    val onFormatted: (Boolean) -> Unit = {},
    val onUndo: () -> Unit = {},
    val onRedo: () -> Unit = {},
    val onTogglePin: () -> Unit = {},
    val onTrash: () -> Unit = {},
    val onWikiLink: (String) -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    val onRestoreVersion: (NoteVersion) -> Unit = {},
    val onAddTag: (String) -> Unit = {},
    val onRemoveTag: (String) -> Unit = {},
    val onPickCover: () -> Unit = {},
    val onShowInWeb: () -> Unit = {},
    val onSaveAsTemplate: () -> Unit = {},
    val onPrint: () -> Unit = {},
    val onUnlock: (CharArray) -> Unit = {},
    val onFingerprint: () -> Unit = {},
    val onLock: (Boolean, CharArray?, (String?) -> Unit) -> Unit = { _, _, _ -> },
    val onRemoveLock: () -> Unit = {},
    /** Vault set up, vault open, fingerprint available. */
    val vault: () -> Triple<Boolean, Boolean, Boolean> = { Triple(false, false, false) },
    val onPickFieldPicture: (com.daffyderp.rhylotic.core.model.CollectionField) -> Unit = {},
    val onRemoveCover: () -> Unit = {},
    /** Titles for `[[` autocomplete. */
    val suggestTitles: suspend (String) -> List<String> = { emptyList() },
)

@Composable
fun EditorScreen(
    noteId: String,
    isNew: Boolean,
    onBack: () -> Unit,
    onOpenNote: (String) -> Unit,
    onShowInWeb: () -> Unit = {},
    /** Where the cursor starts in a note just made from a template. */
    startCursor: Int? = null,
    /** A word to find and highlight as the note opens (from a search result). */
    find: String? = null,
) {
    val data = dataContainer()
    val vm: EditorViewModel = viewModel(key = "editor-$noteId") { EditorViewModel(noteId, isNew, data.notes, data.appScope, data.locks) }
    val state by vm.state.collectAsStateWithLifecycle()
    val backlinks by vm.backlinks.collectAsState(initial = emptyList())
    val versions by vm.versions.collectAsState(initial = emptyList())
    val knownTags by data.notes.tagCounts.collectAsState(initial = emptyList())
    // Main.immediate: work that suspends on the database must resume on the main thread before it navigates or touches UI state.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    var renamePrompt by remember { mutableStateOf<RenamePrompt?>(null) }

    DisposableEffect(Unit) { onDispose { vm.flush() } }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.saveNow() }
    // Back from the background after the vault re-locked: hide the text again.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (vm.state.value.isLocked && !data.locks.isOpen) vm.reloadLocked() }
    val leave: () -> Unit = {
        scope.launch {
            val prompt = vm.renamePrompt()
            if (prompt == null) onBack() else renamePrompt = prompt
        }
    }
    BackHandler { leave() }

    val context = androidx.compose.ui.platform.LocalContext.current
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
    val lookup = remember(data) {
        // A locked note embeds as a locked card: its text stays sealed even when shown inside another note.
        NoteLookup { title -> data.notes.idForTitle(title)?.let { data.notes.getNote(it) }?.let { EmbeddedNoteText(it.title, if (it.locked) "🔒 This note is locked." else it.body) } }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalAttachments provides resolver, LocalNoteLookup provides lookup) {
    // The page the tapped note card grows into (DESIGN.md §7).
    androidx.compose.foundation.layout.Box(Modifier.sharedElement(com.daffyderp.rhylotic.core.designsystem.SharedKeys.note(noteId))) {
        EditorContent(
            state = state,
            backlinks = backlinks,
            versions = versions,
            knownTags = knownTags.map { it.tag },
            initialCursor = startCursor,
            collection = collection,
            initialFind = find,
            actions = EditorActions(
                onPickFieldPicture = { f -> pictureFor = f; pickCover.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onBack = leave,
                onTitle = vm::setTitle,
                onBody = vm::setBody,
                onFormatted = vm::setFormatted,
                onUndo = vm::undo,
                onRedo = vm::redo,
                onTogglePin = { scope.launch { vm.togglePin() } },
                onTrash = { scope.launch { vm.trash(); onBack() } },
                onWikiLink = { title -> scope.launch { onOpenNote(vm.resolveLink(title)) } },
                onOpenNote = onOpenNote,
                onRestoreVersion = vm::restoreVersion,
                onAddTag = vm::addTag,
                onRemoveTag = vm::removeTag,
                suggestTitles = { q -> data.notes.titlesMatching(q, excludeId = noteId) },
                onShowInWeb = onShowInWeb,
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
            ),
        )
    }
    }

    renamePrompt?.let { p ->
        RhyAlertDialog(
            onDismissRequest = { renamePrompt = null },
            title = { Text("Update links?") },
            text = {
                Text(
                    (if (p.count == 1) "1 note links" else "${p.count} notes link") +
                        " to “${p.oldTitle}”. Point those links at “${p.newTitle}”?",
                )
            },
            confirmButton = {
                RhyTextButton(onClick = { scope.launch { vm.applyRename(p); renamePrompt = null; onBack() } }) { Text("Update links") }
            },
            dismissButton = {
                RhyTextButton(onClick = { vm.keepOldLinks(); renamePrompt = null; onBack() }) { Text("Keep old links") }
            },
)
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
) {
    val reading = rememberReadingPrefs()
    var menu by remember { mutableStateOf(false) }
    var findOpen by remember { mutableStateOf(initialFind != null) }
    var query by remember { mutableStateOf(initialFind.orEmpty()) }
    var current by remember { mutableStateOf(0) }
    var scrollTo by remember { mutableStateOf<IntRange?>(null) }
    /** A bare web address just pasted, offered as a Markdown link until the next edit. */
    var pastedLink by remember { mutableStateOf<IntRange?>(null) }
    var goalDialog by remember { mutableStateOf(false) }
    var lockDialog by remember { mutableStateOf(false) }
    // The raw editor keeps its own selection; the ViewModel only needs the text.
    var field by remember { mutableStateOf(TextFieldValue(state.body, TextRange(initialCursor ?: state.body.length))) }
    LaunchedEffect(state.body) {
        // Undo, redo, restoring a version or ticking a box changes the text from outside.
        if (state.body != field.text) {
            // First load puts the cursor at the end; later outside changes keep it where it was.
            val at = if (field.text.isEmpty()) (initialCursor ?: state.body.length).coerceIn(0, state.body.length) else minOf(field.selection.start, state.body.length)
            field = TextFieldValue(state.body, TextRange(at))
        }
    }
    fun applyEdit(e: Edit) {
        field = TextFieldValue(e.text, TextRange(e.start, e.end))
        actions.onBody(e.text)
    }
    val matches = remember(field.text, query, findOpen) { if (findOpen) com.daffyderp.rhylotic.core.model.TextFind.matches(field.text, query) else emptyList() }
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
    val suggestions by produceState(emptyList<String>(), linkQuery) { value = linkQuery?.let { actions.suggestTitles(it) } ?: emptyList() }
    var historyOpen by remember { mutableStateOf(false) }
    val s = Rhy.spacing

    RhyScaffold(
        topBar = {
          Column {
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
                        IconButton(onClick = actions.onUndo, enabled = state.canUndo) { Icon(RhyIcons.Undo, contentDescription = "Undo") }
                        IconButton(onClick = actions.onRedo, enabled = state.canRedo) { Icon(RhyIcons.Redo, contentDescription = "Redo") }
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
                            DropdownMenuItem(
                                text = { Text(if (state.note?.pinned == true) "Unpin" else "Pin to top") },
                                onClick = { menu = false; actions.onTogglePin() },
                            )
                            val hasCover = Markdown.coverOf(state.body) != null
                            DropdownMenuItem(text = { Text(if (hasCover) "Change cover picture" else "Add cover picture") }, onClick = { menu = false; actions.onPickCover() })
                            if (hasCover) DropdownMenuItem(text = { Text("Remove cover picture") }, onClick = { menu = false; actions.onRemoveCover() })
                            DropdownMenuItem(text = { Text("Find in note") }, onClick = { menu = false; if (state.formatted) actions.onFormatted(false); findOpen = true })
                            if (state.formatted) DropdownMenuItem(
                                text = { Text("Drop cap") }, leadingIcon = { com.daffyderp.rhylotic.core.designsystem.RhyCheckbox(reading.dropCap, null) },
                                onClick = { menu = false; reading.chooseDropCap(!reading.dropCap) },
                            ) else {
                                DropdownMenuItem(
                                    text = { Text("Focus mode") }, leadingIcon = { com.daffyderp.rhylotic.core.designsystem.RhyCheckbox(reading.focus, null) },
                                    onClick = { menu = false; reading.chooseFocus(!reading.focus) },
                                )
                                DropdownMenuItem(
                                    text = { Text("Typewriter scrolling") }, leadingIcon = { com.daffyderp.rhylotic.core.designsystem.RhyCheckbox(reading.typewriter, null) },
                                    onClick = { menu = false; reading.chooseTypewriter(!reading.typewriter) },
                                )
                            }
                            if (!state.isLocked) DropdownMenuItem(text = { Text("Word goal…") }, onClick = { menu = false; goalDialog = true })
                            DropdownMenuItem(text = { Text("Show in Web") }, onClick = { menu = false; actions.onShowInWeb() })
                            DropdownMenuItem(text = { Text("Print or save as PDF") }, onClick = { menu = false; actions.onPrint() })
                            if (state.isLocked) DropdownMenuItem(text = { Text("Remove lock") }, onClick = { menu = false; actions.onRemoveLock() })
                            else if (!state.lockedClosed) DropdownMenuItem(text = { Text("Lock note…") }, onClick = { menu = false; lockDialog = true })
                            // Not for locked notes: a template is an ordinary note, so it would expose the text.
                            if (state.note?.folderId != com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID && !state.isLocked) {
                                DropdownMenuItem(text = { Text("Save as template") }, onClick = { menu = false; actions.onSaveAsTemplate() })
                            }
                            DropdownMenuItem(text = { Text("Version history") }, onClick = { menu = false; historyOpen = true })
                            DropdownMenuItem(text = { Text("Move to trash") }, onClick = { menu = false; actions.onTrash() })
                        }
                    }
                },
)
            if (findOpen && state.note != null && !state.lockedClosed) FindBar(
                query = query, matches = matches.size, current = current,
                onQuery = { q -> query = q; val m = com.daffyderp.rhylotic.core.model.TextFind.matches(field.text, q); current = com.daffyderp.rhylotic.core.model.TextFind.nearest(m, field.selection.start); scrollTo = m.getOrNull(current) },
                onPrevious = { showMatch(current - 1) }, onNext = { showMatch(current + 1) },
                onClose = { findOpen = false; query = "" },
            )
          }
        },
        bottomBar = {
            if (state.note != null && !state.formatted) {
                Column(Modifier.navigationBarsPadding().imePadding()) {
                    if (state.note.folderId == com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID) {
                        TemplateBar(onInsert = { p -> applyEdit(MarkdownEditing.insert(currentEdit, p.text, p.caretFromEnd)) })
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
                        onAction = { a -> applyEdit(a.apply(currentEdit)) },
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
            else -> androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
                val pageScroll = rememberScrollState()
                // The real margin beside the text: the gutter, plus half of what the reading column
                // leaves on a wide screen. An opening quote may hang into it.
                val readingMargin = s.gutter + ((maxWidth - s.readingWidth) / 2).coerceAtLeast(0.dp)
                Column(
                    Modifier
                        .widthIn(max = s.readingWidth)
                        .fillMaxSize()
                        .verticalScroll(pageScroll)
                        .padding(horizontal = s.gutter),
                ) {
                    Markdown.coverOf(state.body)?.let { CoverImage(it, Modifier.padding(top = s.xs, bottom = s.lg)) }
                    TitleField(state.title, actions.onTitle, readOnly = state.formatted, onTapReadOnly = { actions.onFormatted(false) })
                    MetaLine(
                        metaParts(state.note?.updatedAt, state.body, state.saved),
                        style = Rhy.type.meta,
                        color = Rhy.palette.inkSoft,
                        modifier = Modifier.padding(top = s.sm, bottom = s.md),
                    )
                    remember(field.text) { com.daffyderp.rhylotic.core.model.WordGoal.progress(field.text) }?.let { GoalLine(it, onEdit = { goalDialog = true }) }
                    TagRow(
                        explicit = state.tags,
                        inline = remember(state.body) { Markdown.inlineTags(state.body) },
                        known = knownTags,
                        onAdd = actions.onAddTag,
                        onRemove = actions.onRemoveTag,
                        modifier = Modifier.padding(bottom = s.lg),
                    )
                    if (collection != null) {
                        PropertiesPanel(
                            collection, field.text,
                            onBody = { b -> applyEdit(Edit(b, minOf(field.selection.start, b.length), minOf(field.selection.start, b.length))) },
                            onPickPicture = actions.onPickFieldPicture,
                            modifier = Modifier.padding(bottom = s.lg),
                        )
                    }
                    // Raw and formatted cross over with a soft spring, not a cut.
                    androidx.compose.animation.AnimatedContent(
                        targetState = state.formatted,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, delayMillis = 60)) +
                                androidx.compose.animation.scaleIn(com.daffyderp.rhylotic.core.designsystem.RhyMotion.gentle(), initialScale = 0.985f)) togetherWith
                                androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) using
                                androidx.compose.animation.SizeTransform(clip = false)
                        },
                        label = "morph",
                    ) { formatted ->
                    // AnimatedContent stacks its children; the branch is a column like the page around it.
                    Column(Modifier.fillMaxWidth()) {
                    if (formatted) {
                        if (state.body.isBlank()) {
                            Text(
                                "Nothing written yet. Tap the pencil to start.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.heightIn(min = 48.dp).clickable { actions.onFormatted(false) },
                            )
                        } else {
                            androidx.compose.runtime.CompositionLocalProvider(LocalReadingMargin provides readingMargin) {
                                MarkdownView(
                                    md = state.body,
                                    onWikiLink = actions.onWikiLink,
                                    onToggleTask = { line -> actions.onBody(toggleTaskAtLine(state.body, line)) },
                                    dropCap = reading.dropCap,
                                    title = state.title,
                                )
                            }
                        }
                        if (backlinks.isNotEmpty()) {
                            Spacer(Modifier.height(s.xxl))
                            RhyRule()
                            Text(
                                "Linked from",
                                style = Rhy.type.overline,
                                color = Rhy.palette.inkSoft,
                                modifier = Modifier.padding(top = s.lg, bottom = s.sm),
                            )
                            backlinks.forEach { n ->
                                Text(
                                    n.displayTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontStyle = androidx.compose.ui.text.font.FontStyle.Italic),
                                    color = Rhy.palette.accent,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { actions.onOpenNote(n.id) }.padding(vertical = s.md),
                                )
                            }
                        }
                    } else {
                        BodyField(
                            field, onChange = {
                                pastedLink = if (it.text != field.text) MarkdownEditing.pastedUrl(field.text, it.text) else pastedLink
                                field = it; if (it.text != state.body) actions.onBody(it.text)
                            },
                            highlights = matches, current = current, scrollTo = scrollTo,
                            focusMode = reading.focus, typewriter = reading.typewriter, pageScroll = pageScroll,
                        )
                    }
                    }
                    }
                    Spacer(Modifier.height(s.xxxl * 2))
                }
            }
        }
    }

    if (goalDialog) {
        val current = com.daffyderp.rhylotic.core.model.WordGoal.goal(field.text)
        NameDialog(
            title = "Word goal", initial = current?.toString().orEmpty(), confirm = "Set goal",
            onDismiss = { goalDialog = false },
            onConfirm = { t ->
                val n = t.filter(Char::isDigit).toIntOrNull()
                val b = com.daffyderp.rhylotic.core.model.WordGoal.set(field.text, n)
                applyEdit(Edit(b, minOf(field.selection.start, b.length)))
                goalDialog = false
            },
        )
    }
    if (lockDialog) {
        val (setUp, open, _) = actions.vault()
        LockDialog(setUp, open, actions.onLock, onDismiss = { lockDialog = false })
    }
    if (historyOpen) {
        RhySheet(onDismissRequest = { historyOpen = false }) {
            Column(Modifier.padding(horizontal = s.gutter).padding(bottom = s.xl), verticalArrangement = Arrangement.spacedBy(s.sm)) {
                Text("Version history", style = MaterialTheme.typography.headlineSmall)
                if (versions.isEmpty()) {
                    Text(
                        "Earlier versions appear here as you edit. One is kept every ten minutes of writing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 480.dp)) {
                        items(versions, key = { it.id }) { v ->
                            Column(Modifier.fillMaxWidth().padding(vertical = s.sm)) {
                                Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(v.savedAt)), style = MaterialTheme.typography.titleSmall)
                                Text(Markdown.preview(v.body, 120).ifEmpty { "(empty)" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                RhyTextButton(onClick = { actions.onRestoreVersion(v); historyOpen = false }) { Text("Restore this version") }
                            }
                            RhyRule()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleField(value: String, onChange: (String) -> Unit, readOnly: Boolean, onTapReadOnly: () -> Unit) {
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
        onValueChange = { onChange(it.replace("\n", " ")) },
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Title" },
        decorationBox = { inner ->
            Box {
                // The title field's only label, so inkSoft (4.5:1), not a faint mark.
                if (value.isEmpty()) Text("Title", style = style.copy(color = Rhy.palette.inkSoft))
                inner()
            }
        },
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun BodyField(
    value: TextFieldValue, onChange: (TextFieldValue) -> Unit, highlights: List<IntRange> = emptyList(), current: Int = 0, scrollTo: IntRange? = null,
    focusMode: Boolean = false, typewriter: Boolean = false, pageScroll: androidx.compose.foundation.ScrollState? = null,
) {
    val style = Rhy.type.reading.copy(color = Rhy.palette.ink, fontFeatureSettings = "kern, liga")
    val faded = SpanStyle(color = Rhy.palette.inkFaint.copy(alpha = 0.55f)) // faint-ok: focus-mode fade
    // Focus mode: everything but the paragraph being written fades back.
    val focusRange = if (focusMode) paragraphAround(value.text, value.selection.start) else null
    val all = SpanStyle(background = MaterialTheme.colorScheme.tertiaryContainer, color = MaterialTheme.colorScheme.onTertiaryContainer)
    val here = SpanStyle(background = MaterialTheme.colorScheme.tertiary, color = MaterialTheme.colorScheme.onTertiary)
    // Find matches are painted over the text without changing it (offsets map one to one).
    val syntax = SpanStyle(color = Rhy.palette.inkFaint) // faint-ok: Markdown syntax ghost
    val marks = remember(highlights, current, all, here, focusRange, faded, syntax) {
        androidx.compose.ui.text.input.VisualTransformation { t ->
            val b = androidx.compose.ui.text.AnnotatedString.Builder(t)
            // Markdown's punctuation recedes, so the words lead.
            for (r in markdownSyntax(t.text)) b.addStyle(syntax, r.first, r.last + 1)
            if (focusRange != null) {
                if (focusRange.first > 0) b.addStyle(faded, 0, focusRange.first.coerceAtMost(t.length))
                if (focusRange.last + 1 < t.length) b.addStyle(faded, focusRange.last + 1, t.length)
            }
            highlights.forEachIndexed { i, r -> if (r.last < t.length) b.addStyle(if (i == current) here else all, r.first, r.last + 1) }
            androidx.compose.ui.text.input.TransformedText(b.toAnnotatedString(), androidx.compose.ui.text.input.OffsetMapping.Identity)
        }
    }
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val bring = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    LaunchedEffect(scrollTo) {
        val r = scrollTo ?: return@LaunchedEffect
        val l = layout ?: return@LaunchedEffect
        if (r.first >= l.layoutInput.text.length) return@LaunchedEffect
        val box = l.getBoundingBox(r.first)
        bring.bringIntoView(androidx.compose.ui.geometry.Rect(box.left, box.top - 120f, box.right, box.bottom + 240f))
    }
    // Typewriter scrolling: the line being written stays a little above the middle of the screen.
    var fieldTop by remember { mutableStateOf(0f) }
    LaunchedEffect(value.selection.start, value.text.length, typewriter) {
        if (!typewriter || pageScroll == null) return@LaunchedEffect
        val l = layout ?: return@LaunchedEffect
        val at = value.selection.start.coerceIn(0, l.layoutInput.text.length)
        val line = l.getCursorRect(at)
        val target = (fieldTop + line.top - pageScroll.viewportSize * 0.42f).toInt().coerceIn(0, pageScroll.maxValue)
        pageScroll.animateScrollTo(target, com.daffyderp.rhylotic.core.designsystem.RhyMotion.settle())
    }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        visualTransformation = marks,
        onTextLayout = { layout = it },
        textStyle = style,
        cursorBrush = SolidColor(Rhy.palette.accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp).bringIntoViewRequester(bring)
            .onGloballyPositioned { fieldTop = it.positionInParent().y }
            .semantics { contentDescription = "Note text" },
        decorationBox = { inner ->
            Box {
                if (value.text.isEmpty()) {
                    Text(
                        "Write in Markdown. Link notes with [[double brackets]], tag with #words.",
                        style = style.copy(color = Rhy.palette.inkSoft),
                    )
                }
                inner()
            }
        },
    )
}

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
private fun MetaLine(parts: List<String>, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val max = constraints.maxWidth
        val text = remember(parts, max, style, measurer) {
            wrapMeta(parts, max) { measurer.measure(it, style, softWrap = false, maxLines = 1).size.width }
        }
        Text(text, style = style, color = color, modifier = Modifier.testTag("editor-meta"))
    }
}

internal fun metaParts(updatedAt: Long?, body: String, saved: Boolean, now: Long = System.currentTimeMillis()): List<String> {
    val words = Markdown.wordCount(body)
    val parts = mutableListOf<String>()
    if (updatedAt != null) {
        val r = relativeTime(updatedAt, now)
        parts += when {
            r == "now" -> "Edited just now"
            r.length <= 4 -> "Edited $r ago" // short forms like "5m", "3h", "2d"
            else -> "Edited $r" // a full date
        }
    }
    parts += if (words == 1) "1 word" else "%,d words".format(words)
    com.daffyderp.rhylotic.core.model.TextFind.readingMinutes(words).takeIf { it >= 2 }?.let { parts += "$it min read" }
    if (!saved) parts += "Saving…"
    return parts.map { it.replace(' ', NBSP) }
}

/** Find in note: the query, where you are among the matches, previous, next and close. */
@Composable
internal fun FindBar(query: String, matches: Int, current: Int, onQuery: (String) -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onClose: () -> Unit) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // A slip of paper under the bar: the word, the count in figures, and the way through.
    val pal = Rhy.palette
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Rhy.spacing.md, vertical = Rhy.spacing.xs)
            .raisedSurface(pal, com.daffyderp.rhylotic.core.designsystem.RhyShapes.control)
            .clip(com.daffyderp.rhylotic.core.designsystem.RhyShapes.control)
            .padding(start = Rhy.spacing.lg, end = Rhy.spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(RhyIcons.Search, contentDescription = null, tint = pal.accent, modifier = Modifier.size(20.dp))
        BasicTextField(
            query, onQuery, singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = pal.ink),
            cursorBrush = SolidColor(pal.accent),
            keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onNext() }),
            modifier = Modifier.weight(1f).padding(horizontal = Rhy.spacing.sm).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).focusRequester(focus).semantics { contentDescription = "Find in note" },
            decorationBox = { inner -> Box { if (query.isEmpty()) Text("Find in note", style = Rhy.type.caption.copy(fontSize = 16.sp), color = pal.inkSoft); inner() } }, // the field's only label: inkSoft
        )
        Text(
            when { query.isBlank() -> ""; matches == 0 -> "No matches"; else -> "${current + 1} of $matches" },
            style = Rhy.type.meta.copy(fontFeatureSettings = "smcp, c2sc, lnum, tnum"), color = if (query.isNotBlank() && matches == 0) pal.danger else pal.inkSoft,
            modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
        )
        IconButton(onClick = onPrevious, enabled = matches > 0) { androidx.compose.material3.Icon(RhyIcons.ChevronUp, contentDescription = "Previous match") }
        IconButton(onClick = onNext, enabled = matches > 0) { androidx.compose.material3.Icon(RhyIcons.ChevronDown, contentDescription = "Next match") }
        IconButton(onClick = onClose) { androidx.compose.material3.Icon(RhyIcons.Close, contentDescription = "Close find") }
    }
}

/** After pasting a bare address: offer to make it a Markdown link named after the page's address. */
@Composable
fun PasteLinkBar(label: String, onAccept: () -> Unit, onDismiss: () -> Unit) {
    com.daffyderp.rhylotic.core.designsystem.RhyNotice(
        text = "Link to $label", icon = RhyIcons.Link,
        actionLabel = "Make it a link", onAction = onAccept, onDismiss = onDismiss, dismissLabel = "Keep as plain address",
        modifier = Modifier.padding(horizontal = Rhy.spacing.md, vertical = Rhy.spacing.xs),
    )
}

/** The word goal under the title: a hairline of progress and "620 of 1,000 words"; tap to change it. */
@Composable
internal fun GoalLine(p: com.daffyderp.rhylotic.core.model.WordGoal.Progress, onEdit: () -> Unit) {
    val color = if (p.reached) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val shown by androidx.compose.animation.core.animateFloatAsState(p.fraction, label = "goal")
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Change word goal", onClick = onEdit).padding(bottom = Rhy.spacing.sm).semantics(mergeDescendants = true) {}) {
        com.daffyderp.rhylotic.core.designsystem.RhyProgressBar(shown, Modifier.fillMaxWidth())
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.reached) { androidx.compose.material3.Icon(RhyIcons.Tasks, null, tint = color, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)) }
            Text(p.text, style = MaterialTheme.typography.labelMedium, color = if (p.reached) color else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}


private val syntaxRes = listOf(
    Regex("""(?m)^#{1,6}(?= )"""),
    Regex("""(?m)^\s*(?:[-*+]|\d+[.)])(?: \[[ xX]])?(?= )"""),
    Regex("""(?m)^>"""),
    Regex("""\*\*|__|(?<![\w*])\*(?=\S)|(?<=\S)\*(?![\w*])|~~"""),
    Regex("""\[\[|]]|\|"""),
    Regex("""(?m)^```.*$"""),
    Regex("""`"""),
)

/** Where the Markdown punctuation is in [text], so raw mode can set it in a faint tone. */
internal fun markdownSyntax(text: String): List<IntRange> =
    if (text.length > 60_000) emptyList() else syntaxRes.flatMap { re -> re.findAll(text).map { it.range }.filter { !it.isEmpty() } }
