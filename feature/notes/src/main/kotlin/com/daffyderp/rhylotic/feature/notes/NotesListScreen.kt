package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.TopAppBarDefaults
import com.daffyderp.rhylotic.core.designsystem.RhyActionChip
import com.daffyderp.rhylotic.core.designsystem.RhyAlertDialog
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyLargeTopBar
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySheet
import com.daffyderp.rhylotic.core.designsystem.RhySnackbarHost
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.background
import androidx.compose.runtime.collectAsState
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
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.text.SpanStyle
import com.daffyderp.rhylotic.core.database.TagCount
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.sharedElement
import com.daffyderp.rhylotic.core.designsystem.FirstTimeHint
import com.daffyderp.rhylotic.core.designsystem.staggered
import com.daffyderp.rhylotic.core.designsystem.pressScale
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.RhyMotion
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.NoteSummary
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.daffyderp.rhylotic.core.model.NoteSort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

/** Everything the notes list can ask for. Kept separate so screenshots and tests can render it without a database. */
data class NotesListActions(
    /** Ctrl+P, or Go to… in the menu: the quick switcher. */
    val onQuickSwitch: () -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onOpenFolder: (String?) -> Unit = {},
    val onSort: (NoteSort) -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    val onCreateNote: () -> Unit = {},
    val onNewFromTemplate: () -> Unit = {},
    val onOpenCollection: (String) -> Unit = {},
    val onMakeCollection: (String) -> Unit = {},
    val onOpenManuscript: (String) -> Unit = {},
    val onMakeManuscript: (String) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onOpenTrash: () -> Unit = {},
    val onOpenWeb: () -> Unit = {},
    val onOpenTasks: () -> Unit = {},
    val onQuickCapture: () -> Unit = {},
    /** Straight into a voice recording, or the camera. Null falls back to [onQuickCapture], which offers both. */
    val onVoiceNote: (() -> Unit)? = null,
    val onPhotoNote: (() -> Unit)? = null,
    /** Opening a search result: the note and the word to find in it. Null opens it plainly. */
    val onOpenSearchResult: ((id: String, find: String) -> Unit)? = null,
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
    /** Moves a folder into another (null: the top level). */
    val onMoveFolder: (id: String, parent: String?) -> Unit = { _, _ -> },
    /** Sets how this place lays out its notes (remembered per folder). */
    val onView: (com.daffyderp.rhylotic.core.model.NoteView) -> Unit = {},
    /** Every note at this place of the list (Select all), handed to the callback. */
    val onSelectAll: ((List<String>) -> Unit) -> Unit = {},
    val onDuplicateMany: (List<String>) -> Unit = {},
    /** The chosen notes as Markdown files in a zip, through the share sheet. */
    val onExportMany: (List<String>) -> Unit = {},
    /** Locks the chosen notes (asking for the lock password if it is needed). */
    val onLockMany: (List<String>) -> Unit = {},
    val onFilterTag: (String?) -> Unit = {},
    val onSearchHere: (Boolean) -> Unit = {},
    /** Called when a search was useful (a result opened, or Search pressed): it joins the recent list. */
    val onRememberSearch: () -> Unit = {},
    val onClearRecentSearches: () -> Unit = {},
    val onSaveSearch: () -> Unit = {},
    val onRemoveSavedSearch: (String) -> Unit = {},
    val onRemoveOperator: (Int) -> Unit = {},
    /** Opens a day's note, making it if needed. */
    val onOpenDay: (java.time.LocalDate) -> Unit = {},
    /** Opens today's note (the menu's Today's note). */
    val onToday: () -> Unit = {},
    /** The menu's Statistics. */
    val onOpenStatistics: () -> Unit = {},
    /** The blank page's Try a sample note: a short note that shows what Rhylotic does, opened at once. */
    val onTrySample: () -> Unit = {},
    /** Depth: star or archive a note from its card; a folder's icon and colour (0: none). */
    val onFavorite: (NoteSummary, Boolean) -> Unit = { _, _ -> },
    val onArchive: (NoteSummary) -> Unit = {},
    /** The chosen notes into or out of Favourites, into or out of the Archive (each with Undo). */
    val onFavoriteMany: (List<String>, Boolean) -> Unit = { _, _ -> },
    val onArchiveMany: (List<String>) -> Unit = {},
    val onUnarchiveMany: (List<String>) -> Unit = {},
    /** Makes a folder of that name at the top level and moves the notes into it (Move's picker). */
    val onMoveToNewFolder: (List<String>, String) -> Unit = { _, _ -> },
    val onFolderLook: (String, String?, Int) -> Unit = { _, _, _ -> },
    /** Favourites, the Archive or a smart folder (its id); and making a new smart folder. */
    val onOpenPlace: (PlaceKind, String?) -> Unit = { _, _ -> },
    val onNewSmartFolder: () -> Unit = {},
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
    /** Capture opened straight into recording, or the camera; null opens plain quick capture. */
    onVoiceNote: (() -> Unit)? = null,
    onPhotoNote: (() -> Unit)? = null,
    /** A note made from a template: open it with the cursor where the template asked. */
    onOpenNewNoteAt: (id: String, cursor: Int?) -> Unit = { id, _ -> onOpenNote(id) },
    onOpenCollection: (String) -> Unit = {},
    /** Opens a folder laid out as a manuscript. */
    onOpenManuscript: (String) -> Unit = {},
    onOpenSearchResult: (id: String, find: String) -> Unit = { id, _ -> onOpenNote(id) },
    banner: @Composable (notes: Int) -> Unit = {},
    /** Bumped from elsewhere (Ctrl+Shift+F in a note) to open search here. */
    searchRequest: Int = 0,
    /** What to search for when [searchRequest] is bumped (a saved search from the quick switcher); null keeps the field as it is. */
    searchPreset: String? = null,
    onQuickSwitch: () -> Unit = {},
    /** False on wide screens, where the window's own dock runs under both panes. */
    showDock: Boolean = true,
    /** Bumped from another place's From template: open the template picker here. */
    templateRequest: Int = 0,
    /** Whether notes are being chosen: on wide screens the window's dock gives way while they are. */
    onSelectingChanged: (Boolean) -> Unit = {},
    onOpenStatistics: () -> Unit = {},
    /** Favourites, the Archive or a smart folder; and New smart folder (Notes → More → Places…). */
    onOpenPlace: (PlaceKind, String?) -> Unit = { _, _ -> },
    onNewSmartFolder: () -> Unit = {},
    /** The home at the library's top, given the list's actions (the app passes HomeDashboard). */
    home: @Composable (NotesListActions) -> Unit = {},
) {
    val data = dataContainer()
    val vm: NotesListViewModel = viewModel { NotesListViewModel(data.notes, data.settings, data.folderViews, data.manuscripts) }
    val dailyDays by data.notes.dailyNotes.collectAsState(initial = emptyMap())
    val state by vm.state.collectAsStateWithLifecycle()
    val notes = vm.pagedNotes.collectAsLazyPagingItems()
    // Main.immediate: work that suspends on the database must resume on the main thread before it navigates or touches UI state.
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val snackbar = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    var lockingMany by remember { mutableStateOf<List<String>?>(null) }
    var makingCollection by rememberSaveable { mutableStateOf<String?>(null) }
    // A note trashed from its own page: the list offers it back.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        ListUndo.offers.collect { offer ->
            if (offer == null) return@collect
            ListUndo.offers.value = null
            launch { snackbar.offerUndo("Moved “${offer.title}” to trash") { scope.launch { offer.ids.forEach { data.notes.restore(it) } } } }
        }
    }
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
            onOpenManuscript = onOpenManuscript,
            onMakeManuscript = { fid -> scope.launch { if (data.manuscripts.make(fid)) onOpenManuscript(fid) } },
            onMakeCollection = { makingCollection = it },
            onOpenSettings = onOpenSettings,
            onOpenTrash = onOpenTrash,
            onOpenWeb = onOpenWeb,
            onOpenTasks = onOpenTasks,
            onQuickCapture = onQuickCapture,
            onVoiceNote = onVoiceNote,
            onPhotoNote = onPhotoNote,
            onOpenSearchResult = onOpenSearchResult,
            onQuickSwitch = onQuickSwitch,
            onPin = { vm.togglePin(it) },
            onDuplicate = { vm.duplicate(it) },
            onTrash = { note ->
                vm.trash(note)
                scope.launch { snackbar.offerUndo("Moved “${note.displayTitle}” to trash") { vm.restore(note) } }
            },
            onMove = { n, f ->
                scope.launch {
                    val before = vm.moveUndoable(listOf(n.id), f)
                    snackbar.offerUndo("Moved “${n.displayTitle}” to ${folderLabel(f, vm.state.value.folders)}") { vm.moveBack(before) }
                }
            },
            onPinMany = { ids, pin ->
                scope.launch {
                    val before = vm.pinUndoable(ids, pin)
                    snackbar.offerUndo((if (pin) "Pinned " else "Unpinned ") + notesCount(ids.size)) { vm.pinBack(before) }
                }
            },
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
            onMoveMany = { ids, f ->
                scope.launch {
                    val before = vm.moveUndoable(ids, f)
                    snackbar.offerUndo("Moved ${notesCount(ids.size)} to ${folderLabel(f, vm.state.value.folders)}") { vm.moveBack(before) }
                }
            },
            onTagMany = { ids, t ->
                scope.launch {
                    val tag = t.trim().removePrefix("#")
                    val changed = vm.tagUndoable(ids, tag)
                    if (changed.isEmpty()) snackbar.tell(if (ids.size == 1) "That note already has #$tag" else "Those notes already have #$tag")
                    else snackbar.offerUndo("Tagged ${notesCount(changed.size)} #$tag") { vm.untag(changed, tag) }
                }
            },
            onTrashMany = { ids ->
                vm.trashMany(ids)
                scope.launch { snackbar.offerUndo("Moved ${notesCount(ids.size)} to trash") { vm.restoreMany(ids) } }
            },
            onCreateFolder = { vm.createFolder(it) },
            onRenameFolder = { id, name -> vm.renameFolder(id, name) },
            onDeleteFolder = { id ->
                scope.launch {
                    val d = vm.deleteFolderUndoable(id) ?: return@launch
                    snackbar.offerUndo("Deleted folder “${d.folder.name}”; what it held moved up") { vm.undoFolderDeletion(d) }
                }
            },
            onMoveFolder = { id, parent ->
                scope.launch {
                    val name = vm.state.value.folders.firstOrNull { it.id == id }?.name ?: return@launch
                    val (moved, old) = vm.moveFolder(id, parent)
                    if (!moved) snackbar.tell("A manuscript can't go inside a manuscript")
                    else snackbar.offerUndo("Moved “$name” to ${folderLabel(parent, vm.state.value.folders)}") { vm.moveFolderBack(id, old) }
                }
            },
            onView = { vm.setView(it) },
            onSelectAll = { take -> scope.launch { take(vm.allIds()) } },
            onDuplicateMany = { ids -> scope.launch { val n = vm.duplicateMany(ids); snackbar.tell("Made a copy of ${notesCount(n)}") } },
            onExportMany = { ids -> scope.launch { exportNotes(context, data, ids, snackbar) } },
            onLockMany = { ids -> lockingMany = ids },
            onFilterTag = vm::filterByTag,
            onSearchHere = vm::setSearchHere,
            onRememberSearch = { vm.rememberSearch() },
            onClearRecentSearches = {
                val before = vm.state.value.recentSearches
                vm.clearRecentSearches()
                scope.launch { snackbar.offerUndo("Cleared recent searches") { scope.launch { before.asReversed().forEach { data.settings.addRecentSearch(it) } } } }
            },
            onSaveSearch = { vm.saveSearch() },
            onRemoveSavedSearch = { q ->
                vm.removeSavedSearch(q)
                scope.launch { snackbar.offerUndo("Removed saved search “$q”") { vm.saveSearch(q) } }
            },
            onRemoveOperator = { vm.removeOperator(it) },
            onOpenDay = { d -> scope.launch { onOpenNote(data.notes.dailyNote(d)) } },
            onToday = { scope.launch { onOpenNote(data.notes.dailyNote(java.time.LocalDate.now())) } },
            onOpenStatistics = onOpenStatistics,
            onTrySample = { scope.launch { val id = data.notes.createNote(title = SampleNote.TITLE, body = SampleNote.body(java.time.LocalDate.now())); onOpenNote(id) } },
            onFavorite = { n, on -> scope.launch { data.notes.setFavorite(n.id, on) } },
            onArchive = { n -> scope.launch { archiveWithUndo(data.notes, listOf(n.id), "Archived “${n.displayTitle}”", snackbar) } },
            onFavoriteMany = { ids, on ->
                scope.launch {
                    // Only the notes that change go back with Undo.
                    val changed = ids.filter { data.notes.getNote(it)?.let { n -> n.favorite != on } == true }
                    changed.forEach { data.notes.setFavorite(it, on) }
                    snackbar.offerUndo(if (on) "Added ${notesCount(ids.size)} to Favourites" else "Removed ${notesCount(ids.size)} from Favourites") { scope.launch { changed.forEach { data.notes.setFavorite(it, !on) } } }
                }
            },
            onArchiveMany = { ids -> scope.launch { archiveWithUndo(data.notes, ids, if (ids.size == 1) "Archived 1 note" else "Archived ${ids.size} notes", snackbar) } },
            onUnarchiveMany = { ids ->
                scope.launch {
                    data.notes.unarchive(ids)
                    snackbar.offerUndo("${notesCount(ids.size).replaceFirstChar { it.uppercase() }} back in your notes") { scope.launch { data.notes.archive(ids) } }
                }
            },
            onMoveToNewFolder = { ids, name ->
                scope.launch {
                    val folder = data.notes.createFolder(name.trim(), null)
                    val before = vm.moveUndoable(ids, folder)
                    snackbar.offerUndo("Moved ${notesCount(ids.size)} to a new folder, “${name.trim()}”") { vm.moveBack(before) }
                }
            },
            onFolderLook = { id, icon, color -> scope.launch { data.notes.setFolderLook(id, icon, color) } },
            onOpenPlace = onOpenPlace,
            onNewSmartFolder = onNewSmartFolder,
        )
    }
    // An Undo from a screen that has gone (a note archived from inside it) is offered here.
    DepthUndoHost(snackbar)
    val manuscripts by data.manuscripts.manuscripts.collectAsState(initial = emptyList())
    val folderCollection by remember(state.folderId) { state.folderId?.let { data.collections.collectionOf(it) } ?: kotlinx.coroutines.flow.flowOf(null) }.collectAsState(initial = null)
    val trashCount by remember { data.notes.trashedNotes.map { it.size } }.collectAsState(initial = null)
    val filedCount by data.notes.filedCount.collectAsState(initial = 0)
    // More → Places…: the places stay reachable when the home is hidden or its Places is folded.
    val favouriteCount by data.notes.favoriteCount.collectAsState(initial = 0)
    val archivedCount by data.notes.archivedCount.collectAsState(initial = 0)
    val smartFolders by data.smartFolders.folders.collectAsState()
    val places = PlacesSummary(favouriteCount, archivedCount, smartFolders)
    androidx.compose.runtime.LaunchedEffect(templateRequest) { if (templateRequest > 0) actions.onNewFromTemplate() }
    val statuses by data.notes.statusCounts.collectAsState(initial = emptyList())
    val homeLayout = HomeLayout.of(androidx.compose.ui.platform.LocalContext.current)
    // Pictures for the cards view, read only while it shows.
    val covers by remember(state.view) {
        if (state.view == com.daffyderp.rhylotic.core.model.NoteView.CARDS) data.notes.attachmentRefs else kotlinx.coroutines.flow.flowOf(emptyMap())
    }.collectAsState(initial = emptyMap())
    val loadPicture: suspend (String, Int) -> android.graphics.Bitmap? = remember(data) {
        { id, px -> data.attachments.get(id)?.takeIf { it.isImage }?.let { data.attachments.file(id) }?.let { com.daffyderp.rhylotic.feature.notes.editor.Pictures.load("card:$id", it, px) } }
    }
    NoteRemindersProvider { NotesListContent(state, notes, actions, snackbar, covers = covers, loadPicture = loadPicture, statuses = statuses, home = { home(actions) }, homeShown = !homeLayout.hidden, onToggleHome = { homeLayout.hide(!homeLayout.hidden) }, folderCollection = folderCollection, folderIsManuscript = state.folderId != null && manuscripts.any { it.id == state.folderId }, folderManuscript = manuscriptAround(state.folderId, state.folders, manuscripts.map { it.id }.toSet()), banner = banner, trashCount = trashCount, notesInFolders = filedCount, places = places, searchRequest = searchRequest, searchPreset = searchPreset, showDock = showDock, onSelectingChanged = onSelectingChanged, dailyNotes = dailyDays) }
    lockingMany?.let { ids ->
        LockManyDialog(ids, snackbar, scope, onDone = { lockingMany = null })
    }
    makingCollection?.let { fid ->
        RhySheet(onDismissRequest = { makingCollection = null }, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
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
    /** Opens the search tips at first (screenshots). */
    initialTipsOpen: Boolean = false,
    initialTagSheetOpen: Boolean = false,
    /** The open folder's collection, if it is one. */
    folderCollection: com.daffyderp.rhylotic.core.model.NoteCollection? = null,
    /** The open folder is laid out as a manuscript. */
    folderIsManuscript: Boolean = false,
    /** The manuscript the open folder belongs to (as a chapter or its research), if any: no book inside a book. */
    folderManuscript: String? = null,
    /** A reminder line at the top of All notes (the app's backup nudge). */
    banner: @Composable (notes: Int) -> Unit = {},
    /** For previews and tests: start in selection mode with these notes chosen. */
    initialSelection: List<String> = emptyList(),
    /** For previews and tests: start with the New note fan open. */
    initialFanOpen: Boolean = false,
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    /** How many notes are in the trash, when known: shown beside Trash, and as a link when the list is empty. */
    trashCount: Int? = null,
    /** Live notes inside folders: an empty library top says they are in the folders above. */
    notesInFolders: Int = 0,
    /** Favourites, the Archive and smart folders for More → Places… (null: no such row, as in screenshots). */
    places: PlacesSummary? = null,
    /** Bumped to open search from outside (Ctrl+Shift+F in a note). */
    searchRequest: Int = 0,
    /** Typed into search when [searchRequest] is bumped; null leaves it alone. */
    searchPreset: String? = null,
    /** Days with a daily note: in the Daily folder they show as a calendar strip above the notes. */
    dailyNotes: Map<java.time.LocalDate, String> = emptyMap(),
    /** Today, for the strip (screenshots fix it). */
    today: java.time.LocalDate = java.time.LocalDate.now(),
    /** False when the window draws the dock itself (wide screens). */
    showDock: Boolean = true,
    /** Called with true when choosing notes starts and false when it ends (or the list goes away). */
    onSelectingChanged: (Boolean) -> Unit = {},
    /** The cards view's pictures: note id to attachment id, and a loader (null: no pictures, as in previews). */
    covers: Map<String, String> = emptyMap(),
    loadPicture: (suspend (String, Int) -> android.graphics.Bitmap?)? = null,
    /** Status labels in use, for More → Filter by status… */
    statuses: List<TagCount> = emptyList(),
    /** The home at the library's top (pinned, recent, today, tasks, writing, places); nothing in a folder. */
    home: @Composable () -> Unit = {},
    /** Whether the home shows (null: no Show/Hide the home in More, as in screenshots), and the switch. */
    homeShown: Boolean? = null,
    onToggleHome: () -> Unit = {},
) {
    var statusSheet by rememberSaveable { mutableStateOf(false) }
    var placesSheet by rememberSaveable { mutableStateOf(false) }
    var tagSheet by rememberSaveable { mutableStateOf(initialTagSheetOpen) }
    var selection by rememberSaveable { mutableStateOf(initialSelection) }
    var taggingMany by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(selection.isEmpty()) { if (selection.isEmpty()) taggingMany = false }
    var renamingTag by rememberSaveable { mutableStateOf<String?>(null) }
    val selecting = selection.isNotEmpty()
    // What the chosen notes have in common, so the bars offer the way that changes them:
    // Unpin, Remove from favourites, Unarchive; and no Lock… when they are all locked already.
    val chosen = if (selecting) notes.itemSnapshotList.items.filter { it.id in selection } else emptyList()
    val known = chosen.isNotEmpty() && chosen.size == selection.size
    val allPinned = known && chosen.all { it.pinned }
    val allFavourite = known && chosen.all { it.favorite }
    val allArchived = known && chosen.all { it.archived }
    val allLocked = known && chosen.all { it.preview == com.daffyderp.rhylotic.core.data.LOCKED_PREVIEW }
    val toggle: (String) -> Unit = { id -> selection = if (id in selection) selection - id else selection + id }
    androidx.activity.compose.BackHandler(enabled = selecting) { selection = emptyList() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var searchOpen by rememberSaveable { mutableStateOf(initialSearchOpen || state.searching) }
    var newFolderDialog by rememberSaveable { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(searchRequest) { if (searchRequest > 0) { searchOpen = true; searchPreset?.let(actions.onQuery) } }
    var shortcutsOpen by rememberSaveable { mutableStateOf(false) }
    // A hardware keyboard: Ctrl+N a new note, Ctrl+F or Ctrl+Shift+F search, Ctrl+/ the shortcuts card.
    val keys = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { keys.requestFocus() } }
    val scope = rememberCoroutineScope()
    // The large title follows the list even when it moves without a finger (restored position, a
    // jump to the end): past the first row it is collapsed, so a scrolled list never sits under a
    // half-open title.
    androidx.compose.runtime.LaunchedEffect(listState, scroll) {
        androidx.compose.runtime.snapshotFlow { listState.firstVisibleItemIndex > 0 }.collect { past ->
            val limit = scroll.state.heightOffsetLimit
            if (past && limit > -100_000f && scroll.state.heightOffset > limit) scroll.state.heightOffset = limit
        }
    }
    // At the largest text sizes the screen starts with the title settled into the small bar: the
    // list (or the first-run page) gets the room, and pulling down still opens the large title.
    val large = com.daffyderp.rhylotic.core.designsystem.largeText()
    androidx.compose.runtime.LaunchedEffect(large, scroll) {
        if (!large) return@LaunchedEffect
        val limit = androidx.compose.runtime.snapshotFlow { scroll.state.heightOffsetLimit }.first { it > -100_000f && it < 0f }
        scroll.state.heightOffset = limit
    }
    // Opening search settles the large title into the small bar, so results start near the top
    // instead of under a display-size wordmark.
    androidx.compose.runtime.LaunchedEffect(searchOpen, scroll) {
        if (!searchOpen) return@LaunchedEffect
        val limit = androidx.compose.runtime.snapshotFlow { scroll.state.heightOffsetLimit }.first { it > -100_000f && it < 0f }
        scroll.state.heightOffset = limit
    }
    val newNote = remember(actions) {
        newNoteDockPrimary(
            onNew = actions.onCreateNote,
            onVoice = actions.onVoiceNote ?: actions.onQuickCapture,
            onPhoto = actions.onPhotoNote ?: actions.onQuickCapture,
            onTemplate = actions.onNewFromTemplate,
            onCapture = actions.onQuickCapture,
        )
    }
    // Tells the window whether notes are being chosen, so on wide screens its dock gives way to
    // the selection's actions (one bottom bar at a time, as on a phone).
    val reportSelecting by androidx.compose.runtime.rememberUpdatedState(onSelectingChanged)
    androidx.compose.runtime.LaunchedEffect(selecting) { reportSelecting(selecting) }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { reportSelecting(false) } }

    if (shortcutsOpen) com.daffyderp.rhylotic.core.designsystem.RhySheet(onDismissRequest = { shortcutsOpen = false }) { ShortcutsSheet() }
    RhyScaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection)
            .focusRequester(keys).focusable()
            .onPreviewKeyEvent { e ->
                if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown || !e.isCtrlPressed) return@onPreviewKeyEvent false
                when (e.key) {
                    androidx.compose.ui.input.key.Key.N -> { actions.onCreateNote(); true }
                    androidx.compose.ui.input.key.Key.F -> { searchOpen = true; true }
                    androidx.compose.ui.input.key.Key.Slash -> { shortcutsOpen = true; true }
                    androidx.compose.ui.input.key.Key.P -> { actions.onQuickSwitch(); true }
                    androidx.compose.ui.input.key.Key.D -> { actions.onToday(); true }
                    else -> false
                }
            },
        snackbarHost = { RhySnackbarHost(snackbar) },
        bottomBar = {
            // Above the keyboard while a tag is typed: the slip was hidden under it.
            if (selecting) Column(Modifier.imePadding()) {
                // Tagging asks in a slip above the dock, in this window (no dialog over the list).
                if (taggingMany) TagSlip(
                    count = selection.size, known = state.tags.map { it.tag },
                    onCancel = { taggingMany = false },
                    onTag = { t -> actions.onTagMany(selection, t); taggingMany = false; selection = emptyList() },
                )
                NotesSelectionDock(
                    allPinned = allPinned,
                    folders = state.folders,
                    // Where they all are now, when that is one place (marked in the picker).
                    current = chosen.map { it.folderId }.distinct().let { w -> if (known && w.size == 1) w[0] else NO_CURRENT },
                    count = selection.size,
                    onPin = { pin -> actions.onPinMany(selection, pin); selection = emptyList() },
                    onMove = { f -> actions.onMoveMany(selection, f); selection = emptyList() },
                    onMoveToNew = { name -> actions.onMoveToNewFolder(selection, name); selection = emptyList() },
                    onTag = { taggingMany = !taggingMany },
                    onTrash = { actions.onTrashMany(selection); selection = emptyList() },
                )
            } else if (showDock) PlacesDock(
                current = Place.Notes,
                onPlace = { place ->
                    when (place) {
                        // Notes is here already: it brings the list back to all notes, then to the top.
                        Place.Notes -> when {
                            state.tagFilter != null -> actions.onFilterTag(null)
                            state.folderId != null -> actions.onOpenFolder(null)
                            else -> scope.launch { listState.animateScrollToItem(0); scroll.state.heightOffset = 0f }
                        }
                        Place.Tasks -> actions.onOpenTasks()
                        Place.Web -> actions.onOpenWeb()
                        Place.Settings -> actions.onOpenSettings()
                    }
                },
                primary = newNote,
                initialFanOpen = initialFanOpen,
            )
        },
        topBar = {
            if (selecting) SelectionTopBar(
                count = selection.size, onClose = { selection = emptyList() },
                onSelectAll = { actions.onSelectAll { all -> selection = (selection + all).distinct() } },
                onDuplicate = { actions.onDuplicateMany(selection); selection = emptyList() },
                onExport = { actions.onExportMany(selection); selection = emptyList() },
                onLock = if (allLocked) null else ({ actions.onLockMany(selection); selection = emptyList() }),
                allPinned = allPinned, onPin = { pin -> actions.onPinMany(selection, pin); selection = emptyList() },
                allFavourite = allFavourite,
                onFavorite = { on -> actions.onFavoriteMany(selection, on); selection = emptyList() },
                allArchived = allArchived,
                onArchive = { actions.onArchiveMany(selection); selection = emptyList() },
                onUnarchive = { actions.onUnarchiveMany(selection); selection = emptyList() },
            )
            else RhyLargeTopBar(
                title = {
                    val heading = state.tagFilter?.let { "#$it" } ?: state.currentFolder?.name
                    if (heading == null) com.daffyderp.rhylotic.core.designsystem.RhyWordmark()
                    else Text(heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    if (state.tagFilter != null) {
                        IconButton(onClick = { actions.onFilterTag(null) }) {
                            Icon(RhyIcons.Back, contentDescription = "Show all notes")
                        }
                    } else if (state.folderId != null) {
                        IconButton(onClick = { actions.onOpenFolder(state.currentFolder?.parentId) }) {
                            Icon(RhyIcons.Back, contentDescription = "Up one folder")
                        }
                    }
                },
                // Search, and More: tags and the trash, reachable from every state of the list.
                actions = {
                    IconButton(onClick = { searchOpen = !searchOpen; if (!searchOpen) actions.onQuery("") }) {
                        Icon(if (searchOpen) RhyIcons.Close else RhyIcons.Search, contentDescription = if (searchOpen) "Close search" else "Search notes")
                    }
                    NotesMoreMenu(
                        showTags = state.tags.isNotEmpty(),
                        trashCount = trashCount,
                        onTags = { tagSheet = true },
                        onTrash = actions.onOpenTrash,
                        onGoTo = actions.onQuickSwitch,
                        onToday = actions.onToday,
                        onStatistics = actions.onOpenStatistics,
                        onStatuses = { statusSheet = true },
                        homeShown = homeShown, onToggleHome = onToggleHome,
                        onPlaces = if (places != null) ({ placesSheet = true }) else null,
                    )
                },
                scrollBehavior = scroll,
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            AnimatedVisibility(searchOpen) {
                Column {
                    SearchField(state.query, actions.onQuery, onSubmit = actions.onRememberSearch)
                    SearchExtras(state, actions, initialTipsOpen)
                }
            }
            if (!searchOpen && state.folderId == null && state.tagFilter == null && !state.loading) banner(state.totalNotes)
            val refreshing = notes.loadState.refresh is LoadState.Loading && notes.itemCount == 0
            when {
                state.loading || refreshing -> LoadingState()
                notes.loadState.refresh is LoadState.Error && notes.itemCount == 0 -> MessageState(
                    RhyIcons.Error, "Couldn't load notes",
                    "Something went wrong reading your notes. They are still saved.",
                    actionLabel = "Try again", onAction = notes::retry,
                )
                state.tagFilter != null && notes.itemCount == 0 -> MessageState(
                    RhyIcons.Tag, "No notes with #${state.tagFilter}",
                    "Add the tag under a note's title, or write #${state.tagFilter} in its text.",
                    actionLabel = "Show all notes", onAction = { actions.onFilterTag(null) },
                )
                state.searching && notes.itemCount == 0 -> MessageState(
                    RhyIcons.SearchOff, "Nothing found",
                    "No notes contain “${state.query.trim()}”. Try fewer or shorter words.",
                    tip = "Words match the start of words: “ferr” finds ferry. Search tips, under the field, narrow by tag, folder or date.",
                )
                state.totalNotes == 0 && state.folders.isEmpty() -> BlankPage(trashCount = trashCount, onOpenTrash = actions.onOpenTrash, onNewFolder = { newFolderDialog = true }, onTrySample = actions.onTrySample)
                else -> Box(Modifier.fillMaxSize()) {
                    NoteList(
                        listState = listState,
                        state = state,
                        notes = notes,
                        onOpenNote = actions.onOpenNote,
                        onOpenSearchResult = actions.onOpenSearchResult,
                        onOpenFolder = actions.onOpenFolder,
                        onNewFolder = { newFolderDialog = true },
                        onSort = actions.onSort,
                        folderExtraFirst = folderIsManuscript || folderManuscript != null || folderCollection != null,
                        folderExtra = {
                            val fid = state.folderId ?: return@NoteList
                            Row(horizontalArrangement = Arrangement.spacedBy(Rhy.spacing.sm)) {
                            // A folder of chapters is a manuscript: open it as one, or make it one. A
                            // manuscript's own chapter or research folder offers its manuscript instead.
                            RhyActionChip(
                                onClick = { when { folderIsManuscript -> actions.onOpenManuscript(fid); folderManuscript != null -> actions.onOpenManuscript(folderManuscript); else -> actions.onMakeManuscript(fid) } },
                                label = { Text(when { folderIsManuscript -> "Open as manuscript"; folderManuscript != null -> "Open the manuscript"; else -> "Make a manuscript" }) },
                                leadingIcon = { Icon(RhyIcons.Book, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                                enabled = !selecting,
                            )
                            if (folderCollection != null) {
                                RhyActionChip(
                                    onClick = { actions.onOpenCollection(fid) },
                                    label = { Text("Open as ${folderCollection.items}") },
                                    leadingIcon = { Icon(RhyIcons.Collections, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    enabled = !selecting,
                                )
                            } else {
                                RhyActionChip(
                                    onClick = { actions.onMakeCollection(fid) },
                                    label = { Text("Make a collection") },
                                    leadingIcon = { Icon(RhyIcons.Collections, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                    enabled = !selecting,
                                )
                            }
                            }
                        },
                        folderHeader = if (state.currentFolder?.let { it.parentId == null && it.name.equals(com.daffyderp.rhylotic.core.model.DailyNotes.FOLDER, ignoreCase = true) } == true) {
                            { DailyStrip(today = today, selected = null, withNotes = dailyNotes.keys, onDay = actions.onOpenDay) }
                        } else null,
                        onClearTag = { actions.onFilterTag(null) },
                        onPin = actions.onPin,
                        onDuplicate = actions.onDuplicate,
                        onTrash = actions.onTrash,
                        onMove = actions.onMove,
                        onRenameFolder = actions.onRenameFolder,
                        onDeleteFolder = actions.onDeleteFolder,
                        onMoveFolder = actions.onMoveFolder,
                        onRememberSearch = actions.onRememberSearch,
                        depth = actions,
                        selection = selection,
                        onToggleSelect = toggle,
                        // The first time there are notes to swipe: what swiping does (as chosen in Settings → Customise).
                        hint = if (!state.searching && !selecting && com.daffyderp.rhylotic.core.designsystem.LocalHints.current.shows(com.daffyderp.rhylotic.core.designsystem.HintIds.NOTE_SWIPES)) {
                            { FirstTimeHint(com.daffyderp.rhylotic.core.designsystem.HintIds.NOTE_SWIPES, swipeHint(LocalSwipeActions.current)) }
                        } else null,
                        onView = actions.onView,
                        covers = covers,
                        loadPicture = loadPicture,
                        home = home,
                        homeShown = homeShown == true,
                        notesInFolders = notesInFolders,
                    )
                    // Cards scrolled up under the title soften into the canvas instead of being sliced.
                    val p = Rhy.palette
                    if (listState.canScrollBackward) Box(
                        Modifier.fillMaxWidth().height(14.dp).align(Alignment.TopCenter)
                            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(p.canvas, p.canvas.copy(alpha = 0f)))),
                    )
                }
            }
        }
    }

    if (placesSheet && places != null) PlacesSheet(
        places,
        onOpenPlace = { k, id -> placesSheet = false; actions.onOpenPlace(k, id) },
        onNewSmartFolder = { placesSheet = false; actions.onNewSmartFolder() },
        onDismiss = { placesSheet = false },
    )
    if (statusSheet) StatusSheet(statuses, onPick = { st -> statusSheet = false; searchOpen = true; actions.onQuery(statusQuery(st)) }, onDismiss = { statusSheet = false })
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

/**
 * The top bar's More: the list's quieter destinations, by name. Tags (filtering by one) and the
 * Trash, with how many notes it holds when that's known. It is in the top bar, so it is there in
 * every state: empty, in a folder, filtered by a tag, while searching.
 */
@Composable
private fun NotesMoreMenu(showTags: Boolean, trashCount: Int?, onTags: () -> Unit, onTrash: () -> Unit, onGoTo: () -> Unit = {}, onToday: () -> Unit = {}, onStatistics: () -> Unit = {}, onStatuses: () -> Unit = {}, homeShown: Boolean? = null, onToggleHome: () -> Unit = {}, onPlaces: (() -> Unit)? = null) {
    val p = Rhy.palette
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(RhyIcons.More, contentDescription = "More") }
        RhyDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            RhyMenuItem(
                "Go to a note…", onClick = { open = false; onGoTo() }, trailing = "Ctrl P",
                leading = { Icon(RhyIcons.Forward, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) },
            )
            RhyMenuItem(
                "Today’s note", onClick = { open = false; onToday() }, trailing = "Ctrl D",
                leading = { Icon(RhyIcons.Calendar, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) },
            )
            if (onPlaces != null) RhyMenuItem(
                "Places…", onClick = { open = false; onPlaces() },
                leading = { Icon(RhyIcons.SmartFolder, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) },
            )
            if (showTags) RhyMenuItem(
                "Filter by tag…", onClick = { open = false; onTags() },
                leading = { Icon(RhyIcons.Tag, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) },
            )
            if (homeShown != null) RhyMenuItem(
                if (homeShown) "Hide the home" else "Show the home", onClick = { open = false; onToggleHome() },
                leading = { Icon(RhyIcons.Home, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) },
            )
            RhyMenuItem(
                "Filter by status…", onClick = { open = false; onStatuses() },
                leading = { Icon(RhyIcons.Flag, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) },
            )
            RhyMenuItem(
                "Statistics", onClick = { open = false; onStatistics() },
                leading = { Icon(RhyIcons.Chart, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) },
            )
            RhyMenuItem(
                "Trash", onClick = { open = false; onTrash() }, trailing = trashCount?.takeIf { it > 0 }?.toString(),
                leading = { Icon(RhyIcons.Delete, contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(20.dp)) },
            )
        }
    }
}

/**
 * Notes → More → Places…: Favourites, the Archive, each smart folder and New smart folder, as the
 * home's Places lists them, so they are a tap away when the home is hidden or Places is folded.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlacesSheet(places: PlacesSummary, onOpenPlace: (PlaceKind, String?) -> Unit, onNewSmartFolder: () -> Unit, onDismiss: () -> Unit) {
    val s = Rhy.spacing
    RhySheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        PlacesSheetContent(places, onOpenPlace, onNewSmartFolder)
    }
}

@Composable
fun PlacesSheetContent(places: PlacesSummary, onOpenPlace: (PlaceKind, String?) -> Unit, onNewSmartFolder: () -> Unit) {
    val s = Rhy.spacing
    Column(Modifier.padding(horizontal = s.gutter).padding(bottom = s.xl).testTag("places-sheet"), verticalArrangement = Arrangement.spacedBy(s.sm)) {
        Text("Places", style = MaterialTheme.typography.headlineSmall, color = Rhy.palette.ink, modifier = Modifier.semantics { heading() })
        Text("They gather notes from every folder: the ones you starred, the ones you archived, and searches kept as smart folders.", style = Rhy.type.caption, color = Rhy.palette.inkSoft)
        PlacesCard(places, onOpenPlace, onNewSmartFolder)
    }
}

/**
 * The first run, or a library emptied into the trash: an engraved open book, a line, and one
 * sentence that points at the dock's New note (the screen's one primary action) instead of
 * offering a second button. It scrolls, so it fits at any text size.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlankPage(trashCount: Int?, onOpenTrash: () -> Unit, onNewFolder: () -> Unit = {}, onTrySample: () -> Unit = {}) {
    val s = Rhy.spacing
    val p = Rhy.palette
    val large = com.daffyderp.rhylotic.core.designsystem.largeText()
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("blank-page"), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(s.md),
            modifier = Modifier.widthIn(max = 360.dp).padding(horizontal = s.xl, vertical = s.lg),
        ) {
            com.daffyderp.rhylotic.core.designsystem.EngravingArt(com.daffyderp.rhylotic.core.designsystem.Engraving.OpenBook, Modifier.size(if (large) 72.dp else 160.dp))
            Text(
                "A blank page",
                style = MaterialTheme.typography.headlineSmall,
                color = p.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "Tap New note below to write the first. Hold it to begin with your voice, a photo or a template.",
                style = Rhy.type.caption.copy(fontSize = 15.sp, lineHeight = 22.sp),
                color = p.inkSoft,
                textAlign = TextAlign.Center,
            )
            // A library can start with its folders: the list's "New folder" chip isn't here yet. Or
            // with a sample: a short note that shows headings, a list, tasks, a link and a tag.
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                RhyActionChip(
                    onClick = onTrySample,
                    label = { Text("Try a sample note") },
                    leadingIcon = { Icon(RhyIcons.Lightbulb, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("try-sample"),
                )
                RhyActionChip(
                    onClick = onNewFolder,
                    label = { Text("New folder") },
                    leadingIcon = { Icon(RhyIcons.NewFolder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
            com.daffyderp.rhylotic.core.designsystem.RhyTip("Settings → Help has a short guide to everything, each with a way to try it.")
            if (trashCount != null && trashCount > 0) {
                RhyTextButton(onClick = onOpenTrash, contentColor = p.inkSoft) {
                    Icon(RhyIcons.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(if (trashCount == 1) "1 note in the trash" else "$trashCount notes in the trash")
                }
            }
        }
    }
}

/**
 * Under the search field. Empty: saved searches, then recent ones, then a way to learn the
 * operators. Typing: what the operators narrow it to (each removable), Save, and where to look.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchExtras(state: NotesListState, actions: NotesListActions, initialTipsOpen: Boolean = false) {
    val s = Rhy.spacing
    var tipsOpen by rememberSaveable { mutableStateOf(initialTipsOpen) }
    if (state.query.isBlank()) Column(Modifier.padding(horizontal = s.gutter)) {
        FirstTimeHint(
            com.daffyderp.rhylotic.core.designsystem.HintIds.SEARCH_OPERATORS,
            "Narrow a search with a few words: #tag, in:Folder, title:word, -word to leave one out. Search tips below lists them all.",
            Modifier.padding(top = s.xs, bottom = s.xs),
        )
        if (state.savedSearches.isNotEmpty()) {
            Text("SAVED", style = Rhy.type.overline, color = Rhy.palette.inkSoft, modifier = Modifier.padding(top = s.sm, bottom = s.xs))
            state.savedSearches.forEach { q ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClickLabel = "Search for $q") { actions.onQuery(q) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(RhyIcons.Star, contentDescription = null, tint = Rhy.palette.gilt, modifier = Modifier.size(18.dp))
                        Text(q, style = Rhy.type.reading.copy(fontSize = 16.sp, lineHeight = 22.sp), color = Rhy.palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = s.md))
                    }
                    IconButton(onClick = { actions.onRemoveSavedSearch(q) }) {
                        Icon(RhyIcons.Close, contentDescription = "Remove saved search $q", tint = Rhy.palette.inkSoft, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        if (state.recentSearches.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("RECENT", style = Rhy.type.overline, color = Rhy.palette.inkSoft, modifier = Modifier.weight(1f))
                RhyTextButton(onClick = actions.onClearRecentSearches, modifier = Modifier.heightIn(min = 48.dp)) { Text("Clear") }
            }
            // Recent searches as quiet rows: a faint clock-hand glyph and the words in italic.
            Column {
                state.recentSearches.forEach { q ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Search again for $q") { actions.onQuery(q) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(RhyIcons.History, contentDescription = null, tint = Rhy.palette.inkFaint, modifier = Modifier.size(18.dp)) // faint-ok: decorative glyph beside readable text
                        Text(q, style = Rhy.type.caption.copy(fontSize = 16.sp, lineHeight = 22.sp), color = Rhy.palette.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = s.md))
                    }
                }
            }
        }
        SearchTips(open = tipsOpen, onToggle = { tipsOpen = !tipsOpen }, onUse = { actions.onQuery(it) })
    } else Column(Modifier.padding(horizontal = s.gutter), verticalArrangement = Arrangement.spacedBy(s.xs)) {
        val parsed = state.parsedSearch
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
            parsed.operators.forEachIndexed { i, op ->
                RhyChip(
                    selected = true, onClick = { actions.onRemoveOperator(i) },
                    label = { Text(op.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = { Icon(RhyIcons.Close, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).widthIn(max = 240.dp).semantics { onClick(label = "Remove ${op.label}") { actions.onRemoveOperator(i); true } },
                )
            }
            if (state.scopeLabel != null) {
                RhyChip(selected = !state.searchHere, onClick = { actions.onSearchHere(false) }, label = { Text("Everywhere") }, modifier = Modifier.heightIn(min = 48.dp))
                RhyChip(
                    selected = state.searchHere, onClick = { actions.onSearchHere(true) },
                    label = { Text(if (state.tagFilter != null) "Only ${state.scopeLabel}" else "In ${state.scopeLabel}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.heightIn(min = 48.dp).widthIn(max = 220.dp),
                )
            }
            RhyTextButton(
                onClick = { if (state.searchSaved) actions.onRemoveSavedSearch(state.query.trim()) else actions.onSaveSearch() },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(if (state.searchSaved) RhyIcons.StarFilled else RhyIcons.Star, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(if (state.searchSaved) "Saved" else "Save search", modifier = Modifier.padding(start = s.xs))
            }
        }
    }
}

/** What can be typed in search, each line tappable to start with it. Opens in place, no dialog. */
@Composable
private fun SearchTips(open: Boolean, onToggle: () -> Unit, onUse: (String) -> Unit) {
    val s = Rhy.spacing
    // Pulled left by the button's own inner padding so its words start on the tip rows' edge.
    RhyTextButton(onClick = onToggle, modifier = Modifier.heightIn(min = 48.dp).offset(x = -TEXT_BUTTON_INSET).testTag("search-tips-toggle")) {
        Text(if (open) "Hide search tips" else "Search tips")
    }
    if (open) Column(Modifier.padding(bottom = s.md)) {
        // Examples in one fixed column so the meanings line up; at large text sizes the two stack.
        val stacked = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
        SEARCH_TIPS.forEach { (example, meaning) ->
            val row = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClickLabel = "Search with $example") { onUse(example) }.padding(vertical = if (stacked) s.sm else s.xs)
            val exampleText = @Composable { m: Modifier -> Text(example, style = Rhy.type.mono.copy(fontSize = 14.sp), color = Rhy.palette.ink, maxLines = 1, modifier = m) }
            val meaningText = @Composable { m: Modifier -> Text(meaning, style = Rhy.type.caption.copy(fontSize = 14.sp, lineHeight = 19.sp), color = Rhy.palette.inkSoft, modifier = m) }
            if (stacked) Column(row, verticalArrangement = Arrangement.Center) { exampleText(Modifier); meaningText(Modifier) }
            else Row(row, verticalAlignment = Alignment.CenterVertically) {
                exampleText(Modifier.width(TIP_EXAMPLE_WIDTH).padding(end = s.md))
                meaningText(Modifier.weight(1f))
            }
        }
    }
}

/** RhyTextButton's horizontal inner padding: a text button aligned to text is pulled left by this. */
private val TEXT_BUTTON_INSET = 14.dp

/** Fits the longest example (16 characters of 14 sp Plex Mono) plus the gap before the meaning. */
private val TIP_EXAMPLE_WIDTH = 156.dp

/** Example and meaning; the examples are real searches (tapping one runs it), at most 16 characters. */
internal val SEARCH_TIPS = listOf(
    "#novel" to "Notes with the tag, or one under it",
    "in:Letters" to "In that folder or one inside it (quote names with spaces)",
    "title:chapter" to "The word is in the title",
    "ferry -storm" to "Ferry, but not storm",
    "\"night ferry\"" to "The words together, in that order",
    "has:task" to "Notes with open tasks (also done, image, link, comment)",
    "no:tags" to "Notes without tags (or no:links, tied to no other note)",
    "is:pinned" to "Pinned notes (also locked)",
    "after:2026-12-01" to "Edited since a day (also before:, on:, today, yesterday)",
)

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit, onSubmit: () -> Unit = {}) {
    val s = Rhy.spacing
    // Opening search is asking to type: the cursor is in the field and the keyboard up. Coming back to
    // a search under way leaves the results in full view instead.
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { if (query.isEmpty()) runCatching { focus.requestFocus() } }
    RhyTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text("Search every note") },
        leadingIcon = { Icon(RhyIcons.Search, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { onSubmit() }),
        modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.sm).focusRequester(focus),
    )
}

@Composable
private fun NoteList(
    listState: androidx.compose.foundation.lazy.LazyListState = androidx.compose.foundation.lazy.rememberLazyListState(),
    state: NotesListState,
    notes: LazyPagingItems<NoteSummary>,
    onOpenNote: (String) -> Unit,
    onOpenFolder: (String?) -> Unit,
    onNewFolder: () -> Unit,
    onSort: (NoteSort) -> Unit = {},
    folderExtra: @Composable () -> Unit = {},
    folderExtraFirst: Boolean = false,
    /** Above the notes in a folder, under its chips (the Daily folder's calendar strip). */
    folderHeader: (@Composable () -> Unit)? = null,
    onClearTag: () -> Unit,
    onPin: (NoteSummary) -> Unit,
    onDuplicate: (NoteSummary) -> Unit,
    onTrash: (NoteSummary) -> Unit,
    onMove: (NoteSummary, String?) -> Unit,
    onRenameFolder: (String, String) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onMoveFolder: (String, String?) -> Unit = { _, _ -> },
    onRememberSearch: () -> Unit = {},
    onOpenSearchResult: ((String, String) -> Unit)? = null,
    selection: List<String> = emptyList(),
    onToggleSelect: (String) -> Unit = {},
    /** A first-time hint shown among the notes (after the first two). */
    hint: (@Composable () -> Unit)? = null,
    onView: (com.daffyderp.rhylotic.core.model.NoteView) -> Unit = {},
    /** For the cards view: each note's picture (an attachment id), and how to load one at a width in pixels. */
    covers: Map<String, String> = emptyMap(),
    loadPicture: (suspend (String, Int) -> android.graphics.Bitmap?)? = null,
    /** Depth's actions (favourite, archive, a folder's looks). */
    depth: NotesListActions = NotesListActions(),
    /** The home, above the notes at the library's top. */
    home: @Composable () -> Unit = {},
    /** The home is drawn above: a "Notes" head then marks where the list itself starts. */
    homeShown: Boolean = false,
    notesInFolders: Int = 0,
) {
    val s = Rhy.spacing
    val jumpScope = rememberCoroutineScope()
    // While notes are chosen, the folder chips and Sort/View rest: a tap there would leave or
    // rearrange the list under the choice (the bars act on the chosen notes only).
    val choosing = selection.isNotEmpty()
    // Brings the item with [key] (the Notes head) to the top of the list.
    fun jumpTo(key: String) {
        jumpScope.launch {
            val at = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.index ?: return@launch
            listState.animateScrollToItem(at)
        }
    }
    var renaming by remember { mutableStateOf<Folder?>(null) }
    var lookingFolder by remember { mutableStateOf<Folder?>(null) }
    val stagger = com.daffyderp.rhylotic.core.designsystem.rememberStagger()
    // The cards view's columns follow the list's own width (beside a note on a tablet it is narrower than the screen).
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWidth = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    var widthDp by remember { mutableStateOf(screenWidth) }
    val columns = tileColumns(widthDp)
    LazyColumn(
        state = listState,
        // The list ends at the dock (the Scaffold's padding); nothing floats over it, so the end needs only breathing room.
        contentPadding = PaddingValues(top = s.xs, bottom = s.lg),
        modifier = Modifier.fillMaxSize().testTag("notes").onSizeChanged { widthDp = with(density) { it.width.toDp().value.toInt() } },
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
                    RhyTextButton(onClick = onClearTag, modifier = Modifier.heightIn(min = 48.dp)) { Text("Clear") }
                }
            }
        }
        if (!state.searching && state.tagFilter == null) {
            item(key = "folders") {
                val newFolderChip: @Composable () -> Unit = {
                    RhyActionChip(
                        onClick = onNewFolder,
                        label = { Text("New folder") },
                        leadingIcon = { Icon(RhyIcons.NewFolder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                        enabled = !choosing,
                    )
                }
                val folderChip: @Composable (Folder) -> Unit = { folder ->
                    FolderChip(
                        folder = folder,
                        onOpen = { onOpenFolder(folder.id) },
                        onRename = { renaming = folder },
                        onDelete = { onDeleteFolder(folder.id) },
                        moveTargets = folderMoveTargets(folder, state.folders),
                        onMove = { onMoveFolder(folder.id, it) },
                        onLooks = { lookingFolder = folder },
                        enabled = !choosing,
                    )
                }
                // One scrolling row at every text size (wrapping them at large text pushed the notes
                // off the first screen); each name is whole, and the edge fades when more follow.
                val row = androidx.compose.foundation.lazy.rememberLazyListState()
                val p = Rhy.palette
                LazyRow(
                    state = row,
                    contentPadding = PaddingValues(horizontal = s.gutter, vertical = s.sm),
                    horizontalArrangement = Arrangement.spacedBy(s.sm),
                    modifier = Modifier
                        .testTag("folder-chips")
                        // More chips past the edge fade out there, so the row reads as one that scrolls
                        // rather than a chip cut off (or, beside the editor on a tablet, slid under it).
                        .drawWithContent {
                            drawContent()
                            if (row.canScrollForward) {
                                // The same fade as Collections' rows: 40dp, mostly paper by halfway.
                                val w = 40.dp.toPx()
                                drawRect(
                                    androidx.compose.ui.graphics.Brush.horizontalGradient(0f to p.canvas.copy(alpha = 0f), 0.55f to p.canvas.copy(alpha = 0.8f), 1f to p.canvas, startX = size.width - w, endX = size.width),
                                    topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f),
                                    size = androidx.compose.ui.geometry.Size(w, size.height),
                                )
                            }
                        },
                ) {
                    // What this folder is (a manuscript, a collection) leads; an offer to make it one comes last,
                    // so it never pushes the folders inside, or New folder, past the edge.
                    if (state.folderId != null && folderExtraFirst) item(key = "collection-chip") { folderExtra() }
                    items(state.childFolders, key = { it.id }) { folder -> folderChip(folder) }
                    item(key = "new-folder") { newFolderChip() }
                    if (state.folderId != null && !folderExtraFirst) item(key = "collection-chip") { folderExtra() }
                }
            }
            if (state.folderId == null) item(key = "home") { home() }
            // Where the home ends and the notes begin (on its own only when there are no notes here;
            // otherwise it leads the Sort and View row).
            if (state.folderId == null && homeShown && (notes.itemCount == 0 || state.searching)) item(key = "notes-head") {
                NotesHead(onJump = { jumpTo("notes-head") })
            }
            if (!state.searching && state.tagFilter == null && folderHeader != null) item(key = "folder-header") {
                Box(Modifier.padding(horizontal = s.gutter)) { folderHeader() }
            }
            // An empty library top with notes in its folders says where they are; with no notes
            // at all it stays quiet (the blank page, or the folders' own chips, say the rest).
            if (notes.itemCount == 0 && state.folderId == null && notesInFolders > 0) item(key = "empty-top") {
                Text(
                    "Notes not in a folder appear here. " + if (notesInFolders == 1) "Your 1 note is in a folder above." else "Your $notesInFolders notes are in the folders above.",
                    style = MaterialTheme.typography.bodyMedium, color = Rhy.palette.inkSoft,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.lg).testTag("empty-top"),
                )
            }
            if (notes.itemCount == 0 && state.folderId != null) {
                item(key = "empty-folder") {
                    // Teaches the two ways in: write here, or bring a note over.
                    Column(Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = s.xl).testTag("empty-folder"), verticalArrangement = Arrangement.spacedBy(s.sm)) {
                        Text("No notes in this folder yet", style = MaterialTheme.typography.titleMedium, color = Rhy.palette.ink, modifier = Modifier.semantics { heading() })
                        Text("Tap New note while you're here and it's written in this folder.", style = MaterialTheme.typography.bodyMedium, color = Rhy.palette.inkSoft)
                        com.daffyderp.rhylotic.core.designsystem.RhyTip("To bring a note in, hold it in its folder to choose it, then tap Move.")
                    }
                }
            }
        }
        if (!state.searching && notes.itemCount > 0) {
            item(key = "sort") {
                // Under the home, the row is also the notes' head: NOTES, then Sort and View.
                ArrangeRow(
                    state.sort, state.sorts, state.view, onSort, onView, enabled = !choosing,
                    lead = if (state.folderId == null && homeShown && state.tagFilter == null) ({ NotesHead(onJump = { jumpTo("sort") }, compact = true) }) else null,
                )
            }
        }
        val gestures = { note: NoteSummary ->
            NoteGestures(
                selecting = selection.isNotEmpty(), selected = note.id in selection,
                onOpen = {
                    if (state.searching) onRememberSearch()
                    val word = if (state.searching) state.searchTerms.maxByOrNull { it.length } else null
                    val open = onOpenSearchResult
                    if (word != null && open != null) open(note.id, word) else onOpenNote(note.id)
                },
                onSelect = { onToggleSelect(note.id) }, onPin = { onPin(note) }, onDuplicate = { onDuplicate(note) }, onTrash = { onTrash(note) },
            )
        }
        // Compact rows and the cards' grid; the list view is the full cards below.
        if (state.view == com.daffyderp.rhylotic.core.model.NoteView.COMPACT) items(count = notes.itemCount, key = notes.itemKey { it.id }) { index ->
            val note = notes[index] ?: return@items
            val terms = if (state.searching) state.searchTerms else emptyList()
            val mark = SpanStyle(background = MaterialTheme.colorScheme.tertiaryContainer, color = MaterialTheme.colorScheme.onTertiaryContainer)
            val shown = com.daffyderp.rhylotic.core.model.DailyNotes.dateOf(note.title)?.let { com.daffyderp.rhylotic.core.model.DailyNotes.heading(it) } ?: note.displayTitle
            CompactNoteRow(
                note, Highlight.annotate(shown, Highlight.termRanges(shown, terms), mark),
                folderName = if (state.folderId == null && note.folderId != null) state.folders.firstOrNull { it.id == note.folderId }?.name else null,
                g = gestures(note), modifier = Modifier.animateItem(placementSpec = RhyMotion.placement),
            )
        } else if (state.view == com.daffyderp.rhylotic.core.model.NoteView.CARDS) {
            items(count = (notes.itemCount + columns - 1) / columns, key = { row -> notes.peek(row * columns)?.id?.let { "tiles-$it" } ?: "tiles-$row" }) { row ->
                Row(Modifier.padding(horizontal = s.gutter, vertical = s.cardGap / 2), horizontalArrangement = Arrangement.spacedBy(s.cardGap)) {
                    for (c in 0 until columns) {
                        val index = row * columns + c
                        val note = if (index < notes.itemCount) notes[index] else null
                        if (note == null) { Spacer(Modifier.weight(1f)); continue }
                        val terms = if (state.searching) state.searchTerms else emptyList()
                        val mark = SpanStyle(background = MaterialTheme.colorScheme.tertiaryContainer, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        val shown = com.daffyderp.rhylotic.core.model.DailyNotes.dateOf(note.title)?.let { com.daffyderp.rhylotic.core.model.DailyNotes.heading(it) } ?: note.displayTitle
                        val (clean, ranges) = Highlight.markers(note.preview)
                        NoteTile(
                            note, Highlight.annotate(shown, Highlight.termRanges(shown, terms), mark), Highlight.annotate(clean, ranges.ifEmpty { Highlight.termRanges(clean, terms) }, mark),
                            picture = covers[note.id], loadPicture = loadPicture, g = gestures(note), modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        } else {
        val key = notes.itemKey { it.id }
        // The first-time swipe hint sits after the first two notes: near the cards it's about, never
        // pushing the first ones down (on a small phone they stay in view).
        val head = if (hint != null) minOf(2, notes.itemCount) else notes.itemCount
        val row: @Composable androidx.compose.foundation.lazy.LazyItemScope.(Int) -> Unit = row@{ index ->
            val note = notes[index] ?: return@row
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
                onFavorite = { depth.onFavorite(note, !note.favorite) },
                onArchive = { depth.onArchive(note) },
                selecting = selection.isNotEmpty(),
                selected = note.id in selection,
                onSelect = { onToggleSelect(note.id) },
                modifier = Modifier.animateItem(placementSpec = RhyMotion.placement).staggered(stagger, index),
            )
        }
        items(count = head, key = key) { index -> row(index) }
        if (hint != null && notes.itemCount > 0) item(key = "first-time-hint") { Box(Modifier.padding(horizontal = s.gutter, vertical = s.xs)) { hint() } }
        items(count = notes.itemCount - head, key = { i -> key(i + head) }) { i -> row(i + head) }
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
    lookingFolder?.let { f -> FolderLooksSheet(f, onDismiss = { lookingFolder = null }) { icon, color -> depth.onFolderLook(f.id, icon, color); lookingFolder = null } }
}

/**
 * The head of the notes under the home, in the home's own small capitals: "NOTES  Not in a folder".
 * Tapping it scrolls the list so the notes start at the top of the screen.
 */
@Composable
private fun NotesHead(onJump: () -> Unit, compact: Boolean = false) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Row(
        (if (compact) Modifier else Modifier.fillMaxWidth()).heightIn(min = 48.dp)
            .clickable(onClickLabel = "Bring the notes to the top", onClick = onJump)
            .semantics(mergeDescendants = true) { heading() }
            .padding(horizontal = if (compact) 14.dp else s.gutter)
            .testTag("notes-head"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("NOTES", style = Rhy.type.overline, color = p.inkSoft)
        if (!compact) {
            Text("Not in a folder", style = Rhy.type.meta, color = p.inkSoft, maxLines = 2, modifier = Modifier.padding(horizontal = s.sm).weight(1f))
            Icon(RhyIcons.ChevronDown, contentDescription = null, tint = p.inkFaint, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * One 48dp target: tap opens the folder, long-press shows Rename / Delete.
 * TalkBack users get the same options as custom actions.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderChip(folder: Folder, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit, moveTargets: List<Pair<String?, String>> = emptyList(), onMove: (String?) -> Unit = {}, onLooks: () -> Unit = {}, enabled: Boolean = true) {
    var menu by remember { mutableStateOf(false) }
    var moveMenu by remember { mutableStateOf(false) }
    val s = Rhy.spacing
    // As tall to the eye as New folder beside it, and 48 dp to the finger.
    Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        val p = Rhy.palette
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(s.sm),
            modifier = Modifier
                .heightIn(min = 36.dp)
                .raisedSurface(p, RhyShapes.control, color = p.page)
                .clip(RhyShapes.control)
                .combinedClickable(
                    enabled = enabled,
                    onClick = onOpen,
                    onClickLabel = "Open folder",
                    onLongClick = { menu = true },
                    onLongClickLabel = "Folder options",
                )
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Rename folder") { onRename(); true },
                        CustomAccessibilityAction("Move folder") { moveMenu = true; true },
                        CustomAccessibilityAction("Delete folder") { onDelete(); true },
                        CustomAccessibilityAction("Icon and colour") { onLooks(); true },
                    )
                }
                .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
        ) {
            // Resting while notes are chosen: the same chip, faded.
            Box(Modifier.then(if (enabled) Modifier else Modifier.graphicsLayer { alpha = 0.45f })) {
                com.daffyderp.rhylotic.core.designsystem.LookMark(folder.icon, com.daffyderp.rhylotic.core.model.NoteTint.ofIndex(folder.color)?.key, fallback = RhyIcons.Folder)
            }
            // The whole name: on one line in the scrolling row, wrapping inside the chip only when
            // it is longer than the row is wide.
            Text(
                folder.name,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) p.ink else p.inkSoft,
                modifier = Modifier.widthIn(max = 280.dp),
            )
        }
        RhyDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            RhyMenuItem("Rename", onClick = { menu = false; onRename() })
            if (moveTargets.isNotEmpty()) RhyMenuItem("Move to folder…", onClick = { menu = false; moveMenu = true })
            RhyMenuItem("Icon and colour…", onClick = { menu = false; onLooks() })
            RhyMenuItem("Delete folder (keeps its notes)", onClick = { menu = false; onDelete() })
        }
        // Where it can go: the top level and every folder that isn't itself or inside it, in the
        // same filterable picker as a note's Move.
        if (moveMenu) FolderPickerSheet(
            title = "Move the folder “${folder.name}” into", targets = moveTargets,
            onPick = { id -> moveMenu = false; onMove(id) }, onDismiss = { moveMenu = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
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
    onFavorite: () -> Unit = {},
    onArchive: () -> Unit = {},
    selecting: Boolean = false,
    selected: Boolean = false,
    onSelect: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val s = Rhy.spacing
    var moveMenu by remember { mutableStateOf(false) }
    // Search results: snippet markers (from FTS) or the typed words are highlighted, like a pencil underline.
    val mark = SpanStyle(background = MaterialTheme.colorScheme.tertiaryContainer, color = MaterialTheme.colorScheme.onTertiaryContainer)
    // A daily note's card names its day in words ("Saturday 19 December 2026"), not its ISO title.
    val shown = remember(note.title) { com.daffyderp.rhylotic.core.model.DailyNotes.dateOf(note.title)?.let { com.daffyderp.rhylotic.core.model.DailyNotes.heading(it) } ?: note.displayTitle }
    val title = remember(shown, terms) { Highlight.annotate(shown, Highlight.termRanges(shown, terms), mark) }
    val preview = remember(note.preview, terms) {
        val (clean, ranges) = Highlight.markers(note.preview)
        Highlight.annotate(clean, ranges.ifEmpty { Highlight.termRanges(clean, terms) }, mark)
    }
    // Swipes do what the person chose (Settings → Customise; by default right pins or unpins and
    // springs back, left trashes with Undo in the snackbar). Move opens this card's folder menu.
    val swipes = LocalSwipeActions.current
    val pinNow by androidx.compose.runtime.rememberUpdatedState(onPin)
    val trashNow by androidx.compose.runtime.rememberUpdatedState(onTrash)
    val act: (com.daffyderp.rhylotic.core.model.SwipeAction) -> Boolean = { a ->
        when (a) {
            com.daffyderp.rhylotic.core.model.SwipeAction.PIN -> { pinNow(); false }
            com.daffyderp.rhylotic.core.model.SwipeAction.TRASH -> { trashNow(); true }
            com.daffyderp.rhylotic.core.model.SwipeAction.MOVE -> { moveMenu = true; false }
            com.daffyderp.rhylotic.core.model.SwipeAction.NONE -> false
        }
    }
    val actNow by androidx.compose.runtime.rememberUpdatedState(act)
    val swipesNow by androidx.compose.runtime.rememberUpdatedState(swipes)
    val swipe = androidx.compose.material3.rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd -> actNow(swipesNow.right)
                androidx.compose.material3.SwipeToDismissBoxValue.EndToStart -> actNow(swipesNow.left)
                else -> false
            }
        },
        positionalThreshold = { it * 0.4f },
    )
    androidx.compose.runtime.LaunchedEffect(swipe.currentValue) {
        // Once the list has let go of a trashed row, put the swipe back: if Undo brings the note
        // back into this same row, it must not reappear swiped away.
        if (swipe.currentValue != androidx.compose.material3.SwipeToDismissBoxValue.Settled) { kotlinx.coroutines.delay(700); swipe.snapTo(androidx.compose.material3.SwipeToDismissBoxValue.Settled) }
    }
    androidx.compose.material3.SwipeToDismissBox(
        state = swipe, modifier = modifier,
        // In selection mode taps choose notes; swipes would act on one note, so they're off.
        enableDismissFromStartToEnd = !selecting && swipes.right != com.daffyderp.rhylotic.core.model.SwipeAction.NONE,
        enableDismissFromEndToStart = !selecting && swipes.left != com.daffyderp.rhylotic.core.model.SwipeAction.NONE,
        backgroundContent = { SwipeBackground(swipe.dismissDirection, swipe.targetValue != androidx.compose.material3.SwipeToDismissBoxValue.Settled, note.pinned, right = swipes.right, left = swipes.left) },
    ) {
    val p = Rhy.palette
    val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val folderName = remember(note.folderId, folders) { note.folderId?.let { id -> folders.firstOrNull { it.id == id }?.name } }
    Box(Modifier.padding(horizontal = s.gutter, vertical = s.cardGap / 2)) {
        Column(
            Modifier
                .fillMaxWidth()
                .sharedElement(com.daffyderp.rhylotic.core.designsystem.SharedKeys.note(note.id))
                .pressScale(press, 0.985f)
                .raisedSurface(p, RhyShapes.card, color = if (selected) p.accentWash else p.raised)
                .clip(RhyShapes.card)
                .combinedClickable(
                    interactionSource = press,
                    indication = null,
                    onClick = if (selecting) onSelect else onOpen,
                    // A long press starts choosing notes, this one chosen; the chosen notes' actions are in the bars.
                    onLongClick = onSelect,
                    onClickLabel = if (selecting) (if (selected) "Unselect" else "Select") else null,
                    onLongClickLabel = if (selecting) null else "Select",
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
                .padding(start = 20.dp, end = if (note.pinned) 34.dp else 20.dp, top = 16.dp, bottom = 15.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                if (selecting) {
                    Icon(
                        if (selected) RhyIcons.CheckCircle else RhyIcons.Circle, contentDescription = null,
                        tint = if (selected) p.accent else p.inkSoft, modifier = Modifier.padding(top = 1.dp, end = s.sm).size(22.dp),
                    )
                }
                // The note's own mark (its icon in its colour), as a folder's chip carries one.
                com.daffyderp.rhylotic.core.designsystem.LookMark(note.icon, note.color, size = 20.dp, modifier = Modifier.padding(top = 2.dp, end = s.sm))
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = p.ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (preview.isNotEmpty()) {
                Text(
                    preview,
                    style = MaterialTheme.typography.bodyMedium,
                    color = p.inkSoft,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // The colophon: when, where, and its tags, in small capitals.
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(s.sm),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                if (note.favorite) Icon(RhyIcons.StarFilled, contentDescription = "Favourite", tint = p.gilt, modifier = Modifier.size(14.dp).align(Alignment.CenterVertically))
                note.status?.let { com.daffyderp.rhylotic.core.designsystem.StatusPill(it) }
                Text(relativeTime(note.updatedAt).let { if (it == "now" || it.first().isLetter()) it else if (it.last().isLetter() && it.length <= 4) "$it ago" else it }, style = Rhy.type.meta, color = p.inkSoft)
                NoteReminderMeta(note.id)
                if (folderName != null) Text("· $folderName", style = Rhy.type.meta, color = p.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
                if (note.tags.isNotEmpty()) {
                    // Tags in the same quiet small capitals as the date: the accent stays for the one thing that matters.
                    Text(
                        note.tags.take(4).joinToString("  ") { "#$it" },
                        style = Rhy.type.meta,
                        color = p.inkSoft,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (note.pinned) PinRibbon(Modifier.align(Alignment.TopEnd).padding(end = 16.dp))
        // Where a swipe set to Move (Settings → Customise) sends the note: the folder picker.
        if (moveMenu) FolderPickerSheet(
            title = "Move “${note.displayTitle}” to", targets = noteMoveTargets(folders), current = note.folderId,
            onPick = { f -> moveMenu = false; if (f != note.folderId) onMove(f) }, onDismiss = { moveMenu = false },
        )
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
    RhyAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            RhyTextField(value = text, onValueChange = { text = it }, singleLine = true, label = { Text("Name") })
        },
        confirmButton = { RhyTextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(confirm) } },
        dismissButton = { RhyTextButton(onClick = onDismiss) { Text("Cancel") } },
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
    RhySheet(onDismissRequest = onDismiss) {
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
                "No tags yet. Add one under a note's title, or write #word in a note.",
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
                    val on = t.tag.equals(selected, ignoreCase = true)
                    // A luggage label for each tag: its name, how many notes, a quill to rename it.
                    Icon(RhyIcons.Tag, contentDescription = null, tint = if (on) Rhy.palette.accent else Rhy.palette.inkFaint, modifier = Modifier.size(18.dp))
                    Text(
                        t.tag,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (on) Rhy.palette.accent else Rhy.palette.ink,
                        modifier = Modifier.weight(1f).padding(start = s.md, top = 10.dp, bottom = 10.dp),
                    )
                    Text(if (t.count == 1) "1 note" else "${t.count} notes", style = Rhy.type.meta, color = Rhy.palette.inkSoft)
                    if (onRename != null) IconButton(onClick = { onRename(t.tag) }) { Icon(RhyIcons.Quill, contentDescription = "Rename #${t.tag}", tint = Rhy.palette.inkFaint, modifier = Modifier.size(20.dp)) }
                }
            }
        }
    }
}

/** The first-time hint for swipes, in words that match what they do now. */
internal fun swipeHint(sw: SwipeActions): String {
    fun does(a: com.daffyderp.rhylotic.core.model.SwipeAction) = when (a) {
        com.daffyderp.rhylotic.core.model.SwipeAction.PIN -> "pin it"
        com.daffyderp.rhylotic.core.model.SwipeAction.MOVE -> "move it to a folder"
        com.daffyderp.rhylotic.core.model.SwipeAction.TRASH -> "move it to the trash"
        com.daffyderp.rhylotic.core.model.SwipeAction.NONE -> ""
    }
    val n = com.daffyderp.rhylotic.core.model.SwipeAction.NONE
    val swipes = when {
        sw.right != n && sw.left != n -> "Swipe a note right to ${does(sw.right)}, left to ${does(sw.left)}. "
        sw.right != n -> "Swipe a note right to ${does(sw.right)}. "
        sw.left != n -> "Swipe a note left to ${does(sw.left)}. "
        else -> ""
    }
    return swipes + "Hold one to start choosing notes. Settings → Customise changes swipes."
}

/**
 * What shows under a note row as it's swiped: the action that direction does, on its own side (by
 * default pin on the left, trash on the right). [inset] keeps the list's gutter around it.
 */
@Composable
fun SwipeBackground(
    direction: androidx.compose.material3.SwipeToDismissBoxValue,
    armed: Boolean,
    pinned: Boolean,
    right: com.daffyderp.rhylotic.core.model.SwipeAction = com.daffyderp.rhylotic.core.model.SwipeAction.PIN,
    left: com.daffyderp.rhylotic.core.model.SwipeAction = com.daffyderp.rhylotic.core.model.SwipeAction.TRASH,
    inset: Boolean = true,
) {
    val fromStart = direction == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd
    val fromEnd = direction == androidx.compose.material3.SwipeToDismissBoxValue.EndToStart
    val action = when { fromStart -> right; fromEnd -> left; else -> null }
    val p = Rhy.palette
    val (armedBg, fg) = when (action) {
        com.daffyderp.rhylotic.core.model.SwipeAction.PIN -> p.giltWash to (if (p.dark) p.gilt else p.onGiltWash)
        com.daffyderp.rhylotic.core.model.SwipeAction.TRASH -> p.dangerWash to p.danger
        com.daffyderp.rhylotic.core.model.SwipeAction.MOVE -> p.forestWash to (if (p.dark) p.forest else p.onForestWash)
        else -> p.sunken to p.inkSoft
    }
    val bg by androidx.compose.animation.animateColorAsState(if (armed && action != null) armedBg else p.sunken, RhyMotion.snappy(), label = "swipe")
    val (icon, label) = when (action) {
        com.daffyderp.rhylotic.core.model.SwipeAction.PIN -> RhyIcons.Pin to (if (pinned) "Unpin" else "Pin")
        com.daffyderp.rhylotic.core.model.SwipeAction.TRASH -> RhyIcons.Delete to "Trash"
        com.daffyderp.rhylotic.core.model.SwipeAction.MOVE -> RhyIcons.Move to "Move"
        else -> null to null
    }
    Row(
        Modifier.fillMaxSize()
            .then(if (inset) Modifier.padding(horizontal = Rhy.spacing.gutter, vertical = Rhy.spacing.cardGap / 2) else Modifier)
            .background(bg, RhyShapes.card).padding(horizontal = Rhy.spacing.xl),
        horizontalArrangement = if (fromEnd) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && label != null) {
            if (fromEnd) { Text(label, color = fg, style = MaterialTheme.typography.labelLarge); Spacer(Modifier.width(Rhy.spacing.sm)); Icon(icon, null, tint = fg) }
            else { Icon(icon, null, tint = fg); Spacer(Modifier.width(Rhy.spacing.sm)); Text(label, color = fg, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/** A gilt silk ribbon hanging from a pinned note's top edge, like a bookmark. */
@Composable
internal fun PinRibbon(modifier: Modifier = Modifier) {
    val p = Rhy.palette
    androidx.compose.foundation.Canvas(modifier.size(width = 12.dp, height = 22.dp).semantics { contentDescription = "Pinned" }) {
        val w = size.width; val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w / 2, h - w * 0.45f); lineTo(0f, h); close()
        }
        drawPath(path, androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.lerp(p.gilt, Color.Black, 0.15f), p.gilt, androidx.compose.ui.graphics.lerp(p.gilt, Color.White, 0.2f), p.gilt)))
        drawLine(Color.Black.copy(alpha = 0.18f), androidx.compose.ui.geometry.Offset(0f, 1f), androidx.compose.ui.geometry.Offset(w, 1f), strokeWidth = 2f)
    }
}

/** The manuscript folder [folderId] is a chapter or the research folder of (its parent, when that is a manuscript), or null. */
fun manuscriptAround(folderId: String?, folders: List<Folder>, manuscripts: Set<String>): String? =
    folders.firstOrNull { it.id == folderId }?.parentId?.takeIf { it in manuscripts && it != folderId }
