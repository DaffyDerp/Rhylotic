package com.daffyderp.rhylotic.feature.notes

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
    EditorContent(
        state = state,
        backlinks = backlinks,
        versions = versions,
        knownTags = knownTags.map { it.tag },
        initialCursor = startCursor,
        collection = collection,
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

    renamePrompt?.let { p ->
        AlertDialog(
            onDismissRequest = { renamePrompt = null },
            title = { Text("Update links?") },
            text = {
                Text(
                    (if (p.count == 1) "1 note links" else "${p.count} notes link") +
                        " to “${p.oldTitle}”. Point those links at “${p.newTitle}”?",
                )
            },
            confirmButton = {
                TextButton(onClick = { scope.launch { vm.applyRename(p); renamePrompt = null; onBack() } }) { Text("Update links") }
            },
            dismissButton = {
                TextButton(onClick = { vm.keepOldLinks(); renamePrompt = null; onBack() }) { Text("Keep old links") }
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
) {
    var menu by remember { mutableStateOf(false) }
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
    val currentEdit = Edit(field.text, field.selection.min, field.selection.max)
    val linkQuery = if (state.formatted) null else MarkdownEditing.linkQuery(currentEdit)
    val suggestions by produceState(emptyList<String>(), linkQuery) { value = linkQuery?.let { actions.suggestTitles(it) } ?: emptyList() }
    var historyOpen by remember { mutableStateOf(false) }
    val s = Rhy.spacing

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to notes") }
                },
                actions = {
                    // No note yet (loading) or no note at all (missing): nothing to edit, so no edit controls.
                    if (state.note == null) return@TopAppBar
                    // A closed locked note has nothing to edit or act on until it's unlocked.
                    if (state.lockedClosed) return@TopAppBar
                    if (!state.formatted) {
                        IconButton(onClick = actions.onUndo, enabled = state.canUndo) { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo") }
                        IconButton(onClick = actions.onRedo, enabled = state.canRedo) { Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo") }
                    }
                    IconButton(onClick = { actions.onFormatted(!state.formatted) }) {
                        Icon(
                            if (state.formatted) Icons.Outlined.Edit else Icons.Outlined.Visibility,
                            contentDescription = if (state.formatted) "Edit Markdown" else "Show formatted",
                        )
                    }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More options") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(if (state.note?.pinned == true) "Unpin" else "Pin to top") },
                                onClick = { menu = false; actions.onTogglePin() },
                            )
                            val hasCover = Markdown.coverOf(state.body) != null
                            DropdownMenuItem(text = { Text(if (hasCover) "Change cover picture" else "Add cover picture") }, onClick = { menu = false; actions.onPickCover() })
                            if (hasCover) DropdownMenuItem(text = { Text("Remove cover picture") }, onClick = { menu = false; actions.onRemoveCover() })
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
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (state.note != null && !state.formatted) {
                Column(Modifier.navigationBarsPadding().imePadding()) {
                    if (state.note.folderId == com.daffyderp.rhylotic.core.data.TemplatesRepository.FOLDER_ID) {
                        TemplateBar(onInsert = { p -> applyEdit(MarkdownEditing.insert(currentEdit, p.text, p.caretFromEnd)) })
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
                Icons.Outlined.ErrorOutline, "This note is gone",
                "It may have been deleted. Your other notes are safe.",
                modifier = Modifier.padding(padding),
                actionLabel = "Back to notes", onAction = actions.onBack,
            )
            state.lockedClosed -> LockedGate(
                title = state.title, error = state.lockError, fingerprint = actions.vault().third,
                onUnlock = actions.onUnlock, onFingerprint = actions.onFingerprint, modifier = Modifier.padding(padding),
            )
            else -> Box(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = s.readingWidth)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = s.gutter),
                ) {
                    Markdown.coverOf(state.body)?.let { CoverImage(it, Modifier.padding(top = s.xs, bottom = s.lg)) }
                    TitleField(state.title, actions.onTitle, readOnly = state.formatted, onTapReadOnly = { actions.onFormatted(false) })
                    Text(
                        metaLine(state.note?.updatedAt, state.body, state.saved),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = s.xs, bottom = s.sm),
                    )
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
                    if (state.formatted) {
                        if (state.body.isBlank()) {
                            Text(
                                "Nothing written yet. Tap the pencil to start.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.heightIn(min = 48.dp).clickable { actions.onFormatted(false) },
                            )
                        } else {
                            MarkdownView(
                                md = state.body,
                                onWikiLink = actions.onWikiLink,
                                onToggleTask = { line -> actions.onBody(toggleTaskAtLine(state.body, line)) },
                            )
                        }
                        if (backlinks.isNotEmpty()) {
                            Spacer(Modifier.height(s.xxl))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                "Linked from",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = s.lg, bottom = s.sm),
                            )
                            backlinks.forEach { n ->
                                Text(
                                    n.displayTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { actions.onOpenNote(n.id) }.padding(vertical = s.md),
                                )
                            }
                        }
                    } else {
                        BodyField(field, onChange = { field = it; if (it.text != state.body) actions.onBody(it.text) })
                    }
                    Spacer(Modifier.height(s.xxxl * 2))
                }
            }
        }
    }

    if (lockDialog) {
        val (setUp, open, _) = actions.vault()
        LockDialog(setUp, open, actions.onLock, onDismiss = { lockDialog = false })
    }
    if (historyOpen) {
        ModalBottomSheet(onDismissRequest = { historyOpen = false }) {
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
                                TextButton(onClick = { actions.onRestoreVersion(v); historyOpen = false }) { Text("Restore this version") }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TitleField(value: String, onChange: (String) -> Unit, readOnly: Boolean, onTapReadOnly: () -> Unit) {
    val style = MaterialTheme.typography.headlineLarge.copy(color = MaterialTheme.colorScheme.onSurface)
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
                if (value.isEmpty()) Text("Title", style = style.copy(color = MaterialTheme.colorScheme.outline))
                inner()
            }
        },
    )
}

@Composable
private fun BodyField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit) {
    val style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp).semantics { contentDescription = "Note text" },
        decorationBox = { inner ->
            Box {
                if (value.text.isEmpty()) {
                    Text(
                        "Write in Markdown. Link notes with [[double brackets]], tag with #words.",
                        style = style.copy(color = MaterialTheme.colorScheme.outline),
                    )
                }
                inner()
            }
        },
    )
}

private fun metaLine(updatedAt: Long?, body: String, saved: Boolean): String {
    val words = Markdown.wordCount(body)
    val parts = mutableListOf<String>()
    if (updatedAt != null) {
        val r = relativeTime(updatedAt)
        parts += when {
            r == "now" -> "Edited just now"
            r.length <= 4 -> "Edited $r ago" // short forms like "5m", "3h", "2d"
            else -> "Edited $r" // a full date
        }
    }
    parts += if (words == 1) "1 word" else "$words words"
    if (!saved) parts += "Saving…"
    return parts.joinToString("  ·  ")
}
