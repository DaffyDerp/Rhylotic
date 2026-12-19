package com.daffyderp.rhylotic.feature.notes

import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SuggestionChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.text.SpanStyle
import com.daffyderp.rhylotic.core.database.TagCount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.NoteSummary
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.compose.material.icons.outlined.ErrorOutline
import com.daffyderp.rhylotic.core.model.NoteSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

/** Everything the notes list can ask for. Kept separate so screenshots and tests can render it without a database. */
data class NotesListActions(
    val onQuery: (String) -> Unit = {},
    val onOpenFolder: (String?) -> Unit = {},
    val onSort: (NoteSort) -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    val onCreateNote: () -> Unit = {},
    val onNewFromTemplate: () -> Unit = {},
    val onOpenCollection: (String) -> Unit = {},
    val onMakeCollection: (String) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onOpenTrash: () -> Unit = {},
    val onOpenWeb: () -> Unit = {},
    val onOpenTasks: () -> Unit = {},
    val onQuickCapture: () -> Unit = {},
    /** Opening a search result: the note and the word to find in it. Null opens it plainly. */
    val onOpenSearchResult: ((id: String, find: String) -> Unit)? = null,
    /** Null when the Garden is hidden (Settings → Garden). */
    val onOpenGarden: (() -> Unit)? = null,
    val onPin: (NoteSummary) -> Unit = {},
    val onDuplicate: (NoteSummary) -> Unit = {},
    val onTrash: (NoteSummary) -> Unit = {},
    val onMove: (NoteSummary, String?) -> Unit = { _, _ -> },
    // Selection mode: the same, for several notes at once.
    val onPinMany: (List<String>, Boolean) -> Unit = { _, _ -> },
    val onMoveMany: (List<String>, String?) -> Unit = { _, _ -> },
    val onTagMany: (List<String>, String) -> Unit = { _, _ -> },
    val onTrashMany: (List<String>) -> Unit = {},
    /** Renames a tag everywhere (merging into an existing one of that name). */
    val onRenameTag: (old: String, new: String) -> Unit = { _, _ -> },
    val onCreateFolder: (String) -> Unit = {},
    val onRenameFolder: (String, String) -> Unit = { _, _ -> },
    val onDeleteFolder: (String) -> Unit = {},
    val onFilterTag: (String?) -> Unit = {},
    val onSearchHere: (Boolean) -> Unit = {},
    /** Called when a search was useful (a result opened, or Search pressed): it joins the recent list. */
    val onRememberSearch: () -> Unit = {},
    val onClearRecentSearches: () -> Unit = {},
)

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun NotesListScreen(
    onOpenNote: (String) -> Unit,
    onCreateNote: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenWeb: () -> Unit = {},
    onOpenTasks: () -> Unit = {},
    onQuickCapture: () -> Unit = {},
    /** A note made from a template: open it with the cursor where the template asked. */
    onOpenNewNoteAt: (id: String, cursor: Int?) -> Unit = { id, _ -> onOpenNote(id) },
    onOpenCollection: (String) -> Unit = {},
    onOpenGarden: () -> Unit = {},
    onOpenSearchResult: (id: String, find: String) -> Unit = { id, _ -> onOpenNote(id) },
    banner: @Composable (notes: Int) -> Unit = {},
) {
    val data = dataContainer()
    val gardenShown by remember { data.settings.settings }.collectAsState(initial = null)
    val vm: NotesListViewModel = viewModel { NotesListViewModel(data.notes, data.settings) }
    val state by vm.state.collectAsStateWithLifecycle()
    val notes = vm.pagedNotes.collectAsLazyPagingItems()
    // Main.immediate: work that suspends on the database must resume on the main thread before it navigates or touches UI state.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val snackbar = remember { SnackbarHostState() }
    var makingCollection by rememberSaveable { mutableStateOf<String?>(null) }
    val templates = rememberTemplateFlow(folderId = { vm.state.value.folderId }, onOpenNote = onOpenNewNoteAt, onEditTemplate = onOpenNote)
    val actions = remember(vm) {
        NotesListActions(
            onQuery = vm::setQuery,
            onOpenFolder = vm::openFolder,
            onSort = { vm.setSort(it) },
            onOpenNote = onOpenNote,
            onCreateNote = { scope.launch { onCreateNote(vm.newNote()) } },
            onNewFromTemplate = { templates.show() },
            onOpenCollection = onOpenCollection,
            onMakeCollection = { makingCollection = it },
            onOpenSettings = onOpenSettings,
            onOpenTrash = onOpenTrash,
            onOpenWeb = onOpenWeb,
            onOpenTasks = onOpenTasks,
            onQuickCapture = onQuickCapture,
            onOpenGarden = onOpenGarden,
            onOpenSearchResult = onOpenSearchResult,
            onPin = { vm.togglePin(it) },
            onDuplicate = { vm.duplicate(it) },
            onTrash = { note ->
                vm.trash(note)
                scope.launch {
                    val r = snackbar.showSnackbar("Moved “${note.displayTitle}” to trash", actionLabel = "Undo", withDismissAction = true)
                    if (r == SnackbarResult.ActionPerformed) vm.restore(note)
                }
            },
            onMove = { n, f -> vm.move(n, f) },
            onPinMany = { ids, pin -> vm.pinMany(ids, pin) },
            onRenameTag = { old, new ->
                scope.launch {
                    val r = vm.renameTag(old, new)
                    val clean = new.trim().removePrefix("#")
                    snackbar.showSnackbar(
                        (if (r.changed == 1) "Renamed #$old to #$clean in 1 note" else "Renamed #$old to #$clean in ${r.changed} notes") +
                            if (r.skippedLocked > 0) "; ${r.skippedLocked} locked ${if (r.skippedLocked == 1) "note keeps" else "notes keep"} the old name" else "",
                        withDismissAction = true,
                    )
                }
            },
            onMoveMany = { ids, f -> vm.moveMany(ids, f) },
            onTagMany = { ids, t -> vm.tagMany(ids, t) },
            onTrashMany = { ids ->
                vm.trashMany(ids)
                scope.launch {
                    val r = snackbar.showSnackbar(if (ids.size == 1) "Moved 1 note to trash" else "Moved ${ids.size} notes to trash", actionLabel = "Undo", withDismissAction = true)
                    if (r == SnackbarResult.ActionPerformed) vm.restoreMany(ids)
                }
            },
            onCreateFolder = { vm.createFolder(it) },
            onRenameFolder = { id, name -> vm.renameFolder(id, name) },
            onDeleteFolder = { vm.deleteFolder(it) },
            onFilterTag = vm::filterByTag,
            onSearchHere = vm::setSearchHere,
            onRememberSearch = { vm.rememberSearch() },
            onClearRecentSearches = { vm.clearRecentSearches() },
        )
    }
    val folderCollection by remember(state.folderId) { state.folderId?.let { data.collections.collectionOf(it) } ?: kotlinx.coroutines.flow.flowOf(null) }.collectAsState(initial = null)
    val shown = if (gardenShown?.gardenShown == true) actions else actions.copy(onOpenGarden = null)
    NotesListContent(state, notes, shown, snackbar, folderCollection = folderCollection, banner = banner)
    makingCollection?.let { fid ->
        androidx.compose.material3.ModalBottomSheet(onDismissRequest = { makingCollection = null }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            CollectionStarterContent(state.folders.firstOrNull { it.id == fid }?.name ?: "this folder") { starter ->
                makingCollection = null
                scope.launch { data.collections.makeCollection(fid, starter); onOpenCollection(fid) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesListContent(
    state: NotesListState,
    notes: LazyPagingItems<NoteSummary>,
    actions: NotesListActions,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    initialSearchOpen: Boolean = false,
    initialTagSheetOpen: Boolean = false,
    /** The open folder's collection, if it is one. */
    folderCollection: com.daffyderp.rhylotic.core.model.NoteCollection? = null,
    /** A reminder line at the top of All notes (the app's backup nudge). */
    banner: @Composable (notes: Int) -> Unit = {},
    /** For previews and tests: start in selection mode with these notes chosen. */
    initialSelection: List<String> = emptyList(),
) {
    var tagSheet by rememberSaveable { mutableStateOf(initialTagSheetOpen) }
    var selection by rememberSaveable { mutableStateOf(initialSelection) }
    var taggingMany by remember { mutableStateOf(false) }
    var renamingTag by rememberSaveable { mutableStateOf<String?>(null) }
    val selecting = selection.isNotEmpty()
    val toggle: (String) -> Unit = { id -> selection = if (id in selection) selection - id else selection + id }
    androidx.activity.compose.BackHandler(enabled = selecting) { selection = emptyList() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var searchOpen by rememberSaveable { mutableStateOf(initialSearchOpen || state.searching) }
    var newFolderDialog by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (selecting) SelectionBar(
                count = selection.size,
                allPinned = notes.itemSnapshotList.items.filter { it.id in selection }.let { s -> s.isNotEmpty() && s.all { it.pinned } },
                folders = state.folders,
                onClose = { selection = emptyList() },
                onPin = { pin -> actions.onPinMany(selection, pin); selection = emptyList() },
                onMove = { f -> actions.onMoveMany(selection, f); selection = emptyList() },
                onTag = { taggingMany = true },
                onTrash = { actions.onTrashMany(selection); selection = emptyList() },
            ) else LargeTopAppBar(
                title = {
                    Text(
                        state.tagFilter?.let { "#$it" } ?: state.currentFolder?.name ?: "Rhylotic",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (state.tagFilter != null) {
                        IconButton(onClick = { actions.onFilterTag(null) }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Show all notes")
                        }
                    } else if (state.folderId != null) {
                        IconButton(onClick = { actions.onOpenFolder(state.currentFolder?.parentId) }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Up one folder")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) actions.onQuery("") }) {
                        Icon(if (searchOpen) Icons.Outlined.Close else Icons.Outlined.Search, contentDescription = if (searchOpen) "Close search" else "Search notes")
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }) { Icon(Icons.Outlined.Sort, contentDescription = "Sort, tags and more") }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            NoteSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text(sort.label + if (sort == state.sort) "  ✓" else "") },
                                    onClick = { actions.onSort(sort); sortMenu = false },
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(text = { Text("Tags") }, onClick = { sortMenu = false; tagSheet = true })
                            DropdownMenuItem(text = { Text("Trash") }, onClick = { sortMenu = false; actions.onOpenTrash() })
                            actions.onOpenGarden?.let { open -> DropdownMenuItem(text = { Text("Garden") }, onClick = { sortMenu = false; open() }) }
                        }
                    }
                    IconButton(onClick = actions.onOpenTasks) { Icon(Icons.Outlined.TaskAlt, contentDescription = "Tasks") }
                    IconButton(onClick = actions.onOpenWeb) { Icon(Icons.Outlined.Hub, contentDescription = "Web of linked notes") }
                    IconButton(onClick = actions.onOpenSettings) { Icon(Icons.Outlined.Settings, contentDescription = "Settings") }
                },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
            )
        },
        floatingActionButton = {
            // Choosing notes isn't the moment to make new ones.
            if (!selecting) Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(Rhy.spacing.md)) {
            SmallFloatingActionButton(
                onClick = actions.onQuickCapture,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) { Icon(Icons.Outlined.Mic, contentDescription = "Quick capture: photo, voice or text") }
            SmallFloatingActionButton(
                onClick = actions.onNewFromTemplate,
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) { Icon(Icons.Outlined.Description, contentDescription = "New from a template") }
            ExtendedFloatingActionButton(
                onClick = actions.onCreateNote,
                icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                text = { Text("New note", Modifier.clearAndSetSemantics { }) },
                // Said once, whether the label is showing or the button has shrunk to its icon.
                modifier = Modifier.semantics { contentDescription = "New note" },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            AnimatedVisibility(searchOpen) {
                Column {
                    SearchField(state.query, actions.onQuery, onSubmit = actions.onRememberSearch)
                    SearchExtras(state, actions)
                }
            }
            if (!searchOpen && state.folderId == null && state.tagFilter == null && !state.loading) banner(state.totalNotes)
            val refreshing = notes.loadState.refresh is LoadState.Loading && notes.itemCount == 0
            when {
                state.loading || refreshing -> LoadingState()
                notes.loadState.refresh is LoadState.Error && notes.itemCount == 0 -> MessageState(
                    Icons.Outlined.ErrorOutline, "Couldn't load notes",
                    "Something went wrong reading your notes. They are still saved.",
                    actionLabel = "Try again", onAction = notes::retry,
                )
                state.tagFilter != null && notes.itemCount == 0 -> MessageState(
                    Icons.Outlined.Tag, "No notes with #${state.tagFilter}",
                    "Add the tag in a note's tag row, or write #${state.tagFilter} in its text.",
                    actionLabel = "Show all notes", onAction = { actions.onFilterTag(null) },
                )
                state.searching && notes.itemCount == 0 -> MessageState(
                    Icons.Outlined.SearchOff, "Nothing found",
                    "No notes contain “${state.query.trim()}”. Try fewer or shorter words.",
                )
                state.totalNotes == 0 && state.folders.isEmpty() -> MessageState(
                    Icons.Outlined.AutoStories, "A blank page",
                    "Your notes will gather here. Start with a thought, a list or a line you want to keep.",
                    actionLabel = "Write the first note",
                    onAction = actions.onCreateNote,
                )
                else -> NoteList(
                    state = state,
                    notes = notes,
                    onOpenNote = actions.onOpenNote,
                    onOpenSearchResult = actions.onOpenSearchResult,
                    onOpenFolder = actions.onOpenFolder,
                    onNewFolder = { newFolderDialog = true },
                    onOpenTags = { tagSheet = true },
                    folderExtra = {
                        val fid = state.folderId ?: return@NoteList
                        if (folderCollection != null) {
                            AssistChip(
                                onClick = { actions.onOpenCollection(fid) },
                                label = { Text("Open as ${folderCollection.items}") },
                                leadingIcon = { Icon(Icons.Outlined.CollectionsBookmark, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        } else {
                            AssistChip(
                                onClick = { actions.onMakeCollection(fid) },
                                label = { Text("Make a collection") },
                                leadingIcon = { Icon(Icons.Outlined.CollectionsBookmark, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    },
                    onClearTag = { actions.onFilterTag(null) },
                    onPin = actions.onPin,
                    onDuplicate = actions.onDuplicate,
                    onTrash = actions.onTrash,
                    onMove = actions.onMove,
                    onRenameFolder = actions.onRenameFolder,
                    onDeleteFolder = actions.onDeleteFolder,
                    onRememberSearch = actions.onRememberSearch,
                    selection = selection,
                    onToggleSelect = toggle,
                )
            }
        }
    }

    if (taggingMany && selecting) TagManyDialog(selection.size, onTag = { t -> actions.onTagMany(selection, t); taggingMany = false; selection = emptyList() }, onDismiss = { taggingMany = false })
    if (tagSheet) {
        TagSheet(
            tags = state.tags,
            selected = state.tagFilter,
            onPick = { actions.onFilterTag(it); tagSheet = false },
            onDismiss = { tagSheet = false },
            onRename = { renamingTag = it; tagSheet = false },
        )
    }
    renamingTag?.let { old ->
        NameDialog(
            title = "Rename #$old", initial = old, confirm = "Rename",
            onDismiss = { renamingTag = null },
            onConfirm = { new -> actions.onRenameTag(old, new); renamingTag = null },
        )
    }

    if (newFolderDialog) {
        NameDialog(
            title = "New folder",
            initial = "",
            confirm = "Create",
            onDismiss = { newFolderDialog = false },
            onConfirm = { actions.onCreateFolder(it); newFolderDialog = false },
        )
    }
}

/** Under the search field: recent searches when it's empty, and where to look once typing. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchExtras(state: NotesListState, actions: NotesListActions) {
    val s = Rhy.spacing
    when {
        state.query.isBlank() && state.recentSearches.isNotEmpty() -> Column(Modifier.padding(horizontal = s.gutter)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                TextButton(onClick = actions.onClearRecentSearches, modifier = Modifier.heightIn(min = 48.dp)) { Text("Clear") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                state.recentSearches.forEach { q ->
                    SuggestionChip(onClick = { actions.onQuery(q) }, label = { Text(q, maxLines = 1, overflow = TextOverflow.Ellipsis) }, modifier = Modifier.heightIn(min = 48.dp))
                }
            }
        }
        state.query.isNotBlank() && state.scopeLabel != null -> Row(
            horizontalArrangement = Arrangement.spacedBy(s.sm),
            modifier = Modifier.padding(horizontal = s.gutter),
        ) {
            FilterChip(selected = !state.searchHere, onClick = { actions.onSearchHere(false) }, label = { Text("Everywhere") }, colors = com.daffyderp.rhylotic.core.designsystem.rhyFilterChipColors(), modifier = Modifier.heightIn(min = 48.dp))
            FilterChip(
                selected = state.searchHere, onClick = { actions.onSearchHere(true) },
                label = { Text(if (state.tagFilter != null) "Only ${state.scopeLabel}" else "In ${state.scopeLabel}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = com.daffyderp.rhylotic.core.designsystem.rhyFilterChipColors(),
                modifier = Modifier.heightIn(min = 48.dp).widthIn(max = 220.dp),
            )
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, onSubmit: () -> Unit = {}) {
    val s = Rhy.spacing
    TextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text("Search every note") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSubmit() }),
        shape = MaterialTheme.shapes.extraLarge,
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.sm),
    )
}

@Composable
private fun NoteList(
    state: NotesListState,
    notes: LazyPagingItems<NoteSummary>,
    onOpenNote: (String) -> Unit,
    onOpenFolder: (String?) -> Unit,
    onNewFolder: () -> Unit,
    onOpenTags: () -> Unit,
    folderExtra: @Composable () -> Unit = {},
    onClearTag: () -> Unit,
    onPin: (NoteSummary) -> Unit,
    onDuplicate: (NoteSummary) -> Unit,
    onTrash: (NoteSummary) -> Unit,
    onMove: (NoteSummary, String?) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onRememberSearch: () -> Unit = {},
    onOpenSearchResult: ((String, String) -> Unit)? = null,
    selection: List<String> = emptyList(),
    onToggleSelect: (String) -> Unit = {},
) {
    val s = Rhy.spacing
    var renaming by remember { mutableStateOf<Folder?>(null) }
    LazyColumn(
        contentPadding = PaddingValues(bottom = 96.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.tagFilter != null && !state.searching) {
            item(key = "tag-filter") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.xs),
                ) {
                    Text(
                        "Notes tagged #${state.tagFilter}, from every folder",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClearTag, modifier = Modifier.heightIn(min = 48.dp)) { Text("Clear") }
                }
            }
        }
        if (!state.searching && state.tagFilter == null) {
            item(key = "folders") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = s.gutter, vertical = s.sm),
                    horizontalArrangement = Arrangement.spacedBy(s.sm),
                ) {
                    if (state.tags.isNotEmpty() && state.folderId == null) {
                        item(key = "tags-chip") {
                            AssistChip(
                                onClick = onOpenTags,
                                label = { Text("Tags") },
                                leadingIcon = { Icon(Icons.Outlined.Tag, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    if (state.folderId != null) item(key = "collection-chip") { folderExtra() }
                    items(state.childFolders, key = { it.id }) { folder ->
                        FolderChip(
                            folder = folder,
                            onOpen = { onOpenFolder(folder.id) },
                            onRename = { renaming = folder },
                            onDelete = { onDeleteFolder(folder.id) },
                        )
                    }
                    item(key = "new-folder") {
                        AssistChip(
                            onClick = onNewFolder,
                            label = { Text("New folder") },
                            leadingIcon = { Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
            if (notes.itemCount == 0) {
                item(key = "empty-folder") {
                    Text(
                        "No notes in this folder yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = s.gutter, vertical = s.xl),
                    )
                }
            }
        }
        items(count = notes.itemCount, key = notes.itemKey { it.id }) { index ->
            val note = notes[index] ?: return@items
            NoteRow(
                note = note,
                folders = state.folders,
                terms = if (state.searching) state.searchTerms else emptyList(),
                onOpen = {
                    if (state.searching) onRememberSearch()
                    // From a search, the note opens with the most specific searched word found and highlighted.
                    val word = if (state.searching) state.searchTerms.maxByOrNull { it.length } else null
                    val open = onOpenSearchResult
                    if (word != null && open != null) open(note.id, word) else onOpenNote(note.id)
                },
                onPin = { onPin(note) },
                onDuplicate = { onDuplicate(note) },
                onTrash = { onTrash(note) },
                onMove = { onMove(note, it) },
                selecting = selection.isNotEmpty(),
                selected = note.id in selection,
                onSelect = { onToggleSelect(note.id) },
                modifier = Modifier.animateItem(),
            )
        }
    }
    renaming?.let { folder ->
        NameDialog(
            title = "Rename folder",
            initial = folder.name,
            confirm = "Rename",
            onDismiss = { renaming = null },
            onConfirm = { onRenameFolder(folder.id, it); renaming = null },
        )
    }
}

/**
 * One 48dp target: tap opens the folder, long-press shows Rename / Delete.
 * TalkBack users get the same options as custom actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(folder: Folder, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val s = Rhy.spacing
    Box {
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .heightIn(min = 48.dp)
                .clip(MaterialTheme.shapes.small)
                .combinedClickable(
                    onClick = onOpen,
                    onClickLabel = "Open folder",
                    onLongClick = { menu = true },
                    onLongClickLabel = "Folder options",
                )
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Rename folder") { onRename(); true },
                        CustomAccessibilityAction("Delete folder") { onDelete(); true },
                    )
                },
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(s.sm),
                modifier = Modifier.padding(horizontal = s.md, vertical = s.md),
            ) {
                Icon(Icons.Outlined.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Text(
                    folder.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 180.dp),
                )
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
            DropdownMenuItem(text = { Text("Delete folder (keeps its notes)") }, onClick = { menu = false; onDelete() })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteRow(
    note: NoteSummary,
    folders: List<Folder>,
    terms: List<String> = emptyList(),
    onOpen: () -> Unit,
    onPin: () -> Unit,
    onDuplicate: () -> Unit,
    onTrash: () -> Unit,
    onMove: (String?) -> Unit,
    selecting: Boolean = false,
    selected: Boolean = false,
    onSelect: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val s = Rhy.spacing
    var menu by remember { mutableStateOf(false) }
    var moveMenu by remember { mutableStateOf(false) }
    // Search results: snippet markers (from FTS) or the typed words are highlighted, like a pencil underline.
    val mark = SpanStyle(background = MaterialTheme.colorScheme.tertiaryContainer, color = MaterialTheme.colorScheme.onTertiaryContainer)
    val title = remember(note.displayTitle, terms) { Highlight.annotate(note.displayTitle, Highlight.termRanges(note.displayTitle, terms), mark) }
    val preview = remember(note.preview, terms) {
        val (clean, ranges) = Highlight.markers(note.preview)
        Highlight.annotate(clean, ranges.ifEmpty { Highlight.termRanges(clean, terms) }, mark)
    }
    // Swipe right to pin or unpin (the row springs back), left to trash (Undo is in the snackbar).
    val pinNow by androidx.compose.runtime.rememberUpdatedState(onPin)
    val trashNow by androidx.compose.runtime.rememberUpdatedState(onTrash)
    val swipe = androidx.compose.material3.rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd -> { pinNow(); false }
                androidx.compose.material3.SwipeToDismissBoxValue.EndToStart -> { trashNow(); true }
                else -> false
            }
        },
        positionalThreshold = { it * 0.4f },
    )
    androidx.compose.runtime.LaunchedEffect(swipe.currentValue) {
        // Once the list has let go of a trashed row, put the swipe back: if Undo brings the note
        // back into this same row, it must not reappear swiped away.
        if (swipe.currentValue == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart) { kotlinx.coroutines.delay(700); swipe.snapTo(androidx.compose.material3.SwipeToDismissBoxValue.Settled) }
    }
    androidx.compose.material3.SwipeToDismissBox(
        state = swipe, modifier = modifier,
        // In selection mode taps choose notes; swipes would act on one note, so they're off.
        enableDismissFromStartToEnd = !selecting, enableDismissFromEndToStart = !selecting,
        backgroundContent = { SwipeBackground(swipe.dismissDirection, swipe.targetValue != androidx.compose.material3.SwipeToDismissBoxValue.Settled, note.pinned) },
    ) {
    Box(Modifier.background(if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.background)) {
        Column(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = if (selecting) onSelect else onOpen,
                    onLongClick = if (selecting) onSelect else ({ menu = true }),
                    onClickLabel = if (selecting) (if (selected) "Unselect" else "Select") else null,
                    onLongClickLabel = if (selecting) null else "Note options",
                )
                .semantics {
                    if (selecting) stateDescription = if (selected) "Selected" else "Not selected"
                    customActions = listOf(
                        CustomAccessibilityAction(if (selected) "Unselect" else "Select") { onSelect(); true },
                        CustomAccessibilityAction(if (note.pinned) "Unpin" else "Pin") { onPin(); true },
                        CustomAccessibilityAction("Duplicate") { onDuplicate(); true },
                        CustomAccessibilityAction("Move to trash") { onTrash(); true },
                    )
                }
                .padding(horizontal = s.gutter, vertical = s.md),
            verticalArrangement = Arrangement.spacedBy(s.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (selecting) {
                    Icon(
                        if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(s.sm))
                }
                if (note.pinned) {
                    Icon(Icons.Outlined.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(s.xs))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    relativeTime(note.updatedAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (preview.isNotEmpty()) {
                Text(
                    preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (note.tags.isNotEmpty()) {
                Text(
                    note.tags.take(4).joinToString("  ") { "#$it" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = s.gutter).align(Alignment.BottomCenter),
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("Select") }, onClick = { menu = false; onSelect() })
            DropdownMenuItem(text = { Text(if (note.pinned) "Unpin" else "Pin to top") }, onClick = { menu = false; onPin() })
            DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; onDuplicate() })
            DropdownMenuItem(text = { Text("Move to folder…") }, onClick = { menu = false; moveMenu = true })
            DropdownMenuItem(text = { Text("Move to trash") }, onClick = { menu = false; onTrash() })
        }
        DropdownMenu(expanded = moveMenu, onDismissRequest = { moveMenu = false }) {
            DropdownMenuItem(text = { Text("No folder") }, onClick = { moveMenu = false; onMove(null) })
            folders.forEach { f ->
                DropdownMenuItem(text = { Text(folderPath(f, folders)) }, onClick = { moveMenu = false; onMove(f.id) })
            }
        }
    }
    }
}

internal fun folderPath(folder: Folder, all: List<Folder>): String {
    val byId = all.associateBy { it.id }
    val parts = mutableListOf(folder.name)
    var parent = folder.parentId?.let(byId::get)
    var guard = 0
    while (parent != null && guard++ < 32) {
        parts.add(0, parent.name)
        parent = parent.parentId?.let(byId::get)
    }
    return parts.joinToString(" / ")
}

@Composable
internal fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("Name") })
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

internal fun relativeTime(at: Long, now: Long = System.currentTimeMillis()): String {
    val diff = now - at
    return when {
        diff < TimeUnit.MINUTES.toMillis(1) -> "now"
        diff < TimeUnit.HOURS.toMillis(1) -> "${TimeUnit.MILLISECONDS.toMinutes(diff)}m"
        diff < TimeUnit.DAYS.toMillis(1) -> "${TimeUnit.MILLISECONDS.toHours(diff)}h"
        diff < TimeUnit.DAYS.toMillis(7) -> "${TimeUnit.MILLISECONDS.toDays(diff)}d"
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(at))
    }
}


/** Every tag with how many notes carry it; picking one filters the list across all folders. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TagSheet(tags: List<TagCount>, selected: String?, onPick: (String) -> Unit, onDismiss: () -> Unit, onRename: ((String) -> Unit)? = null) {
    val s = Rhy.spacing
    ModalBottomSheet(onDismissRequest = onDismiss) {
        TagSheetContent(tags, selected, onPick, onRename)
        Spacer(Modifier.size(s.xl))
    }
}

@Composable
fun TagSheetContent(tags: List<TagCount>, selected: String?, onPick: (String) -> Unit, onRename: ((String) -> Unit)? = null) {
    val s = Rhy.spacing
    Column(Modifier.padding(horizontal = s.gutter)) {
        Text("Tags", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = s.sm))
        if (tags.isEmpty()) {
            Text(
                "No tags yet. Add one from a note's tag row, or write #word in a note.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.heightIn(max = 480.dp)) {
            items(tags, key = { it.tag.lowercase() }) { t ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .clickable(onClickLabel = "Show notes tagged ${t.tag}") { onPick(t.tag) },
                ) {
                    Text(
                        "#${t.tag}",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (t.tag.equals(selected, ignoreCase = true)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${t.count}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (onRename != null) IconButton(onClick = { onRename(t.tag) }) { Icon(Icons.Outlined.Edit, contentDescription = "Rename #${t.tag}", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

/** What shows under a note row as it's swiped: pin on the left, trash on the right. */
@Composable
fun SwipeBackground(direction: androidx.compose.material3.SwipeToDismissBoxValue, armed: Boolean, pinned: Boolean) {
    val pin = direction == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd
    val trash = direction == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart
    val scheme = MaterialTheme.colorScheme
    val bg by androidx.compose.animation.animateColorAsState(
        when { pin && armed -> scheme.primaryContainer; trash && armed -> scheme.errorContainer; else -> scheme.surfaceContainerHigh }, label = "swipe",
    )
    val fg = when { pin -> scheme.onPrimaryContainer; trash -> scheme.onErrorContainer; else -> scheme.onSurfaceVariant }
    Row(
        Modifier.fillMaxSize().background(bg).padding(horizontal = Rhy.spacing.gutter),
        horizontalArrangement = if (trash) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (pin) { Icon(Icons.Outlined.PushPin, null, tint = fg); Spacer(Modifier.width(Rhy.spacing.sm)); Text(if (pinned) "Unpin" else "Pin", color = fg, style = MaterialTheme.typography.labelLarge) }
        if (trash) { Text("Trash", color = fg, style = MaterialTheme.typography.labelLarge); Spacer(Modifier.width(Rhy.spacing.sm)); Icon(Icons.Outlined.Delete, null, tint = fg) }
    }
}

/** The top bar while notes are selected: how many, and what to do with them all. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(count: Int, allPinned: Boolean, folders: List<Folder>, onClose: () -> Unit, onPin: (Boolean) -> Unit, onMove: (String?) -> Unit, onTag: () -> Unit, onTrash: () -> Unit) {
    var moveMenu by remember { mutableStateOf(false) }
    androidx.compose.material3.TopAppBar(
        expandedHeight = com.daffyderp.rhylotic.core.designsystem.rhyBarHeight(),
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = "Leave selection") } },
        title = {
            // At large text the four actions leave room only for the number; TalkBack still hears "3 selected".
            Text(if (com.daffyderp.rhylotic.core.designsystem.largeText()) "$count" else "$count selected", maxLines = 1,
                modifier = Modifier.semantics { contentDescription = "$count selected"; liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite })
        },
        actions = {
            IconButton(onClick = { onPin(!allPinned) }) { Icon(Icons.Outlined.PushPin, contentDescription = if (allPinned) "Unpin selected" else "Pin selected") }
            Box {
                IconButton(onClick = { moveMenu = true }) { Icon(Icons.Outlined.DriveFileMove, contentDescription = "Move selected to a folder") }
                DropdownMenu(expanded = moveMenu, onDismissRequest = { moveMenu = false }) {
                    DropdownMenuItem(text = { Text("No folder") }, onClick = { moveMenu = false; onMove(null) })
                    for (f in folders.sortedBy { folderPath(it, folders).lowercase() }) DropdownMenuItem(text = { Text(folderPath(f, folders)) }, onClick = { moveMenu = false; onMove(f.id) })
                }
            }
            IconButton(onClick = onTag) { Icon(Icons.Outlined.Tag, contentDescription = "Tag selected") }
            IconButton(onClick = onTrash) { Icon(Icons.Outlined.Delete, contentDescription = "Move selected to trash") }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    )
}

/** Adding one tag to every selected note. Shown at screen level: a dialog inside the top-bar slot loops its layout. */
@Composable
private fun TagManyDialog(count: Int, onTag: (String) -> Unit, onDismiss: () -> Unit) {
    var tag by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "Tag 1 note" else "Tag $count notes") },
        text = { androidx.compose.material3.OutlinedTextField(tag, { tag = it.replace(" ", "-") }, singleLine = true, label = { Text("Tag") }, prefix = { Text("#") }, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { androidx.compose.material3.TextButton(enabled = tag.isNotBlank(), onClick = { onTag(tag) }) { Text("Add tag") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
