package com.daffyderp.rhylotic.feature.notes

import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import com.daffyderp.rhylotic.core.designsystem.shade
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.daffyderp.rhylotic.core.data.NotesRepository
import com.daffyderp.rhylotic.core.data.SmartFolder
import com.daffyderp.rhylotic.core.data.SmartRule
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.LookMark
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyBarAction
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyMenuItem
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySectionLabel
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhySnackbarHost
import com.daffyderp.rhylotic.core.designsystem.RhySwitchRow
import com.daffyderp.rhylotic.core.designsystem.RhyTextField
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.StatusPill
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.Folder
import com.daffyderp.rhylotic.core.model.NoteStatus
import com.daffyderp.rhylotic.core.model.NoteSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** The places beyond folders: starred notes, the archive, and searches kept as smart folders. */
enum class PlaceKind(val key: String) {
    FAVOURITES("favourites"), ARCHIVE("archive"), SMART("smart");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } ?: FAVOURITES }
}

/** The search a place runs: favourites and the archive are searches too (`is:favorite`, `is:archived`). */
internal fun placeQuery(kind: PlaceKind, smart: SmartFolder?): String? = when (kind) {
    PlaceKind.FAVOURITES -> "is:favorite"
    PlaceKind.ARCHIVE -> "is:archived"
    PlaceKind.SMART -> smart?.query
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal class PlaceListViewModel(notes: NotesRepository) : ViewModel() {
    val query = MutableStateFlow<String?>(null)
    val paged: Flow<PagingData<NoteSummary>> = query.flatMapLatest { q -> q?.let { notes.pagedSearch(it) } ?: flowOf(PagingData.empty()) }.cachedIn(viewModelScope)
}

/** What a place's cards can ask for. */
data class PlaceActions(
    val onBack: () -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    val onFavorite: (NoteSummary, Boolean) -> Unit = { _, _ -> },
    val onArchive: (NoteSummary) -> Unit = {},
    val onUnarchive: (NoteSummary) -> Unit = {},
    val onPin: (NoteSummary) -> Unit = {},
    val onMove: (NoteSummary, String?) -> Unit = { _, _ -> },
    val onTrash: (NoteSummary) -> Unit = {},
    val onEditSmart: () -> Unit = {},
    val onDeleteSmart: () -> Unit = {},
)

/** Favourites, Archive or a smart folder, with the real database. */
@Composable
fun PlaceListScreen(kind: PlaceKind, smartId: String?, onBack: () -> Unit, onOpenNote: (String) -> Unit, onEditSmart: (String) -> Unit = {}) {
    val data = dataContainer()
    val vm: PlaceListViewModel = viewModel(key = "place-${kind.key}-$smartId") { PlaceListViewModel(data.notes) }
    val smartFolders by data.smartFolders.folders.collectAsState()
    val smart = smartFolders.firstOrNull { it.id == smartId }
    val query = placeQuery(kind, smart)
    LaunchedEffect(query) { vm.query.value = query }
    val notes = vm.paged.collectAsLazyPagingItems()
    val folders by data.notes.folderList.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope { kotlinx.coroutines.Dispatchers.Main.immediate }
    val snackbar = remember { SnackbarHostState() }
    // A smart folder deleted from its own screen: back to where it was opened from.
    var leaving by remember { mutableStateOf(false) }
    DepthUndoHost(snackbar, isList = false)
    PlaceListContent(
        kind = kind, smart = smart, notes = notes, folders = folders, snackbar = snackbar,
        actions = PlaceActions(
            onBack = onBack,
            onOpenNote = onOpenNote,
            onFavorite = { n, on -> scope.launch { data.notes.setFavorite(n.id, on) } },
            onArchive = { n -> scope.launch { archiveWithUndo(data.notes, listOf(n.id), "Archived “${n.displayTitle}”", snackbar) } },
            onUnarchive = { n ->
                scope.launch {
                    data.notes.unarchive(listOf(n.id))
                    val r = snackbar.showSnackbar("“${n.displayTitle}” is back in your notes", actionLabel = "Undo", withDismissAction = true)
                    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) data.notes.archive(listOf(n.id))
                }
            },
            onPin = { n -> scope.launch { data.notes.setPinned(n.id, !n.pinned) } },
            onMove = { n, f ->
                scope.launch {
                    val was = n.folderId
                    data.notes.moveToFolder(n.id, f)
                    val r = snackbar.showSnackbar("Moved “${n.displayTitle}” to ${folderLabel(f, folders)}", actionLabel = "Undo", withDismissAction = true)
                    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) data.notes.moveToFolder(n.id, was)
                }
            },
            onTrash = { n ->
                scope.launch {
                    data.notes.trash(n.id)
                    val r = snackbar.showSnackbar("Moved “${n.displayTitle}” to trash", actionLabel = "Undo", withDismissAction = true)
                    if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) data.notes.restore(n.id)
                }
            },
            onEditSmart = { smartId?.let(onEditSmart) },
            onDeleteSmart = { if (!leaving && smart != null) { leaving = true; scope.launch { data.smartFolders.delete(smart.id); DepthUndo.post("Deleted the smart folder “${smart.name}”", listOnly = true) { data.smartFolders.save(smart) }; onBack() } } },
        ),
    )
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun PlaceListContent(kind: PlaceKind, smart: SmartFolder?, notes: LazyPagingItems<NoteSummary>, folders: List<Folder>, actions: PlaceActions, snackbar: SnackbarHostState = remember { SnackbarHostState() }) {
    val s = Rhy.spacing
    val pal = Rhy.palette
    val title = when (kind) { PlaceKind.FAVOURITES -> "Favourites"; PlaceKind.ARCHIVE -> "Archive"; PlaceKind.SMART -> smart?.name ?: "Smart folder" }
    var menu by remember { mutableStateOf(false) }
    RhyScaffold(
        snackbarHost = { RhySnackbarHost(snackbar) },
        topBar = {
            RhyTopBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
                actions = {
                    if (kind == PlaceKind.SMART && smart != null) Box {
                        IconButton(onClick = { menu = true }) { Icon(RhyIcons.More, contentDescription = "Smart folder options") }
                        RhyDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            RhyMenuItem("Edit smart folder…", onClick = { menu = false; actions.onEditSmart() })
                            RhyMenuItem("Delete smart folder", danger = true, onClick = { menu = false; actions.onDeleteSmart() })
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // What the place is, in one quiet line (a smart folder says what it looks for).
            Text(
                when (kind) {
                    PlaceKind.FAVOURITES -> "Notes you starred, newest first."
                    PlaceKind.ARCHIVE -> "Out of your lists and searches, kept here. Search finds them with is:archived."
                    PlaceKind.SMART -> smart?.let { "Notes that match: " + describeRule(SmartRule.of(it.query)) } ?: "This smart folder is gone."
                },
                style = Rhy.type.caption, color = pal.inkSoft,
                modifier = Modifier.padding(horizontal = s.gutter).padding(bottom = s.sm).testTag("place-caption"),
            )
            val refreshing = notes.loadState.refresh is androidx.paging.LoadState.Loading && notes.itemCount == 0
            when {
                refreshing -> LoadingState()
                notes.itemCount == 0 -> when (kind) {
                    PlaceKind.FAVOURITES -> MessageState(RhyIcons.Star, "No favourites yet", "A star gathers a note here, whatever its folder. Star one from its More → Add to favourites, or choose notes in the list (hold one) and pick Add to favourites under More.")
                    PlaceKind.ARCHIVE -> MessageState(RhyIcons.Archive, "Nothing archived", "Archive a note you're done with from its More → Archive. It leaves your lists and searches, waits here, and comes back with Unarchive.")
                    PlaceKind.SMART -> MessageState(RhyIcons.SmartFolder, "Nothing matches yet", "Notes appear here as soon as they match. Edit the smart folder to look more widely.", actionLabel = if (smart != null) "Edit smart folder" else null, onAction = if (smart != null) actions.onEditSmart else null)
                }
                else -> LazyColumn(Modifier.fillMaxSize().testTag("place-notes"), contentPadding = PaddingValues(bottom = s.lg)) {
                    items(count = notes.itemCount, key = notes.itemKey { it.id }) { i ->
                        val n = notes[i] ?: return@items
                        DepthNoteCard(
                            n, folders, onOpen = { actions.onOpenNote(n.id) },
                            onFavorite = { actions.onFavorite(n, !n.favorite) },
                            onArchive = if (kind == PlaceKind.ARCHIVE) null else ({ actions.onArchive(n) }),
                            onUnarchive = if (kind == PlaceKind.ARCHIVE) ({ actions.onUnarchive(n) }) else null,
                            onPin = { actions.onPin(n) }, onMove = { f -> actions.onMove(n, f) }, onTrash = { actions.onTrash(n) },
                        )
                    }
                }
            }
        }
    }
}

/** A smart folder's rule in words: "“ferry” · #travel · Draft · edited in the last 7 days · starred". */
internal fun describeRule(r: SmartRule): String = buildList {
    r.words.takeIf { it.isNotBlank() }?.let { add("“$it”") }
    r.tags.forEach { add("#$it") }
    if (r.statuses.isNotEmpty()) add(r.statuses.joinToString(" or "))
    when {
        r.withinDays == 0 -> add("edited today")
        r.withinDays == 1 -> add("edited since yesterday")
        r.withinDays != null -> add("edited in the last ${r.withinDays} days")
        r.after != null && r.before != null -> add("edited ${r.after} to ${r.before}")
        r.after != null -> add("edited since ${r.after}")
        r.before != null -> add("edited before ${r.before}")
    }
    if (r.favoritesOnly) add("starred")
}.joinToString(" · ").ifEmpty { "everything" }

/**
 * A note card for the home and the places: its mark, title, two lines of preview (a locked note's
 * says only that it is locked), then a colophon of star, status, when and where.
 *
 * Holding it opens the note's actions, the same ones the notes list's selection bars offer for
 * one note: Open, Pin or Unpin, Add to or Remove from favourites, Move to folder…, Archive or
 * Unarchive, and Move to trash (TalkBack has each as an action). A menu rather than choosing:
 * the home and the places are gatherings from every folder, not a folder's list, and choosing
 * there would put a second set of selection bars over the list's.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun DepthNoteCard(
    note: NoteSummary, folders: List<Folder>, onOpen: () -> Unit,
    onFavorite: (() -> Unit)? = null, onArchive: (() -> Unit)? = null, onUnarchive: (() -> Unit)? = null,
    onPin: (() -> Unit)? = null, onMove: ((String?) -> Unit)? = null, onTrash: (() -> Unit)? = null,
    compact: Boolean = false, modifier: Modifier = Modifier,
) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var menu by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    val folderName = remember(note.folderId, folders) { note.folderId?.let { id -> folders.firstOrNull { it.id == id }?.name } }
    val shown = remember(note.title) { com.daffyderp.rhylotic.core.model.DailyNotes.dateOf(note.title)?.let { com.daffyderp.rhylotic.core.model.DailyNotes.heading(it) } ?: note.displayTitle }
    Box(modifier.padding(horizontal = s.gutter, vertical = s.cardGap / 2)) {
        Column(
            Modifier.fillMaxWidth()
                .raisedSurface(p, RhyShapes.card).clip(RhyShapes.card)
                .combinedClickable(onClick = onOpen, onLongClick = { menu = true }, onLongClickLabel = "Note actions")
                .semantics {
                    customActions = listOfNotNull(
                        onPin?.let { f -> CustomAccessibilityAction(if (note.pinned) "Unpin" else "Pin") { f(); true } },
                        onFavorite?.let { f -> CustomAccessibilityAction(if (note.favorite) "Remove from favourites" else "Add to favourites") { f(); true } },
                        onMove?.let { CustomAccessibilityAction("Move to folder") { moving = true; true } },
                        onArchive?.let { f -> CustomAccessibilityAction("Archive") { f(); true } },
                        onUnarchive?.let { f -> CustomAccessibilityAction("Unarchive") { f(); true } },
                        onTrash?.let { f -> CustomAccessibilityAction("Move to trash") { f(); true } },
                    )
                }
                .padding(start = 18.dp, end = if (note.pinned) 34.dp else 18.dp, top = if (compact) 12.dp else 15.dp, bottom = if (compact) 11.dp else 14.dp)
                .testTag("card-${note.id}"),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                LookMark(note.icon, note.color, size = 20.dp, modifier = Modifier.padding(top = 2.dp, end = s.sm))
                Text(shown, style = MaterialTheme.typography.titleMedium, color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
            if (!compact && note.preview.isNotBlank()) Text(
                Highlight.markers(note.preview).first, style = MaterialTheme.typography.bodyMedium, color = p.inkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (note.favorite) Icon(RhyIcons.StarFilled, contentDescription = "Favourite", tint = p.gilt, modifier = Modifier.size(14.dp).align(Alignment.CenterVertically))
                note.status?.let { StatusPill(it) }
                Text(relativeTime(note.updatedAt).let { if (it == "now" || it.first().isLetter()) it else if (it.last().isLetter() && it.length <= 4) "$it ago" else it }, style = Rhy.type.meta, color = p.inkSoft)
                if (folderName != null) Text("· $folderName", style = Rhy.type.meta, color = p.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp))
            }
        }
        // A pinned note carries the gilt ribbon here too, as in the list.
        if (note.pinned) PinRibbon(Modifier.align(Alignment.TopEnd).padding(end = 16.dp))
        RhyDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            CardMenuItems(
                note, onOpen = { menu = false; onOpen() },
                onPin = onPin?.let { f -> { menu = false; f() } }, onFavorite = onFavorite?.let { f -> { menu = false; f() } },
                onMove = onMove?.let { { menu = false; moving = true } },
                onArchive = onArchive?.let { f -> { menu = false; f() } }, onUnarchive = onUnarchive?.let { f -> { menu = false; f() } },
                onTrash = onTrash?.let { f -> { menu = false; f() } },
            )
        }
        if (moving && onMove != null) FolderPickerSheet(
            title = "Move “$shown” to", targets = noteMoveTargets(folders), current = note.folderId,
            onPick = { f -> moving = false; if (f != note.folderId) onMove(f) }, onDismiss = { moving = false },
        )
    }
}

/** A card's menu: every row with its icon, Pin and Favourite each saying what it does. */
@Composable
fun CardMenuItems(
    note: NoteSummary, onOpen: () -> Unit, onPin: (() -> Unit)? = null, onFavorite: (() -> Unit)? = null, onMove: (() -> Unit)? = null,
    onArchive: (() -> Unit)? = null, onUnarchive: (() -> Unit)? = null, onTrash: (() -> Unit)? = null,
) {
    IconMenuItem("Open", RhyIcons.Note, onClick = onOpen)
    onPin?.let { ExplainedMenuItem(if (note.pinned) "Unpin" else "Pin", PinAndStar.PIN_ONE, RhyIcons.Pin, onClick = it) }
    onFavorite?.let { ExplainedMenuItem(if (note.favorite) "Remove from favourites" else "Add to favourites", PinAndStar.STAR_ONE, if (note.favorite) RhyIcons.StarFilled else RhyIcons.Star, onClick = it) }
    onMove?.let { IconMenuItem("Move to folder…", RhyIcons.Move, onClick = it) }
    onArchive?.let { IconMenuItem("Archive", RhyIcons.Archive, onClick = it) }
    onUnarchive?.let { IconMenuItem("Unarchive", RhyIcons.Archive, onClick = it) }
    onTrash?.let { IconMenuItem("Move to trash", RhyIcons.Delete, onClick = it, danger = true) }
}

// ----- The smart folder editor -----

/** Making or changing a smart folder, with the real database (its live count, the tags and statuses in use). */
@Composable
fun SmartFolderEditorScreen(id: String?, onBack: () -> Unit, onSaved: (String) -> Unit) {
    val data = dataContainer()
    val existing = remember(id) { id?.let { data.smartFolders.get(it) } }
    val tags by data.notes.tagCounts.collectAsState(initial = emptyList())
    val statuses by data.notes.statusCounts.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope { kotlinx.coroutines.Dispatchers.Main.immediate }
    SmartFolderEditorContent(
        existing = existing,
        tags = tags.map { it.tag },
        statuses = (NoteStatus.BUILT_IN + statuses.map { it.tag }).distinctBy { it.lowercase() },
        count = { q -> data.notes.rankedSearchIds(q).size },
        onBack = onBack,
        onSave = { f -> scope.launch { data.smartFolders.save(f)?.let(onSaved) } },
    )
}

/** The edited-within choices: any time, today, the last week, the last month, or between two days. */
private enum class Within(val label: String, val days: Int?) { ANY("Any time", null), TODAY("Today", 0), WEEK("Last 7 days", 7), MONTH("Last 30 days", 30), BETWEEN("Between…", null) }

@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SmartFolderEditorContent(
    existing: SmartFolder?, tags: List<String>, statuses: List<String>,
    count: suspend (String) -> Int, onBack: () -> Unit, onSave: (SmartFolder) -> Unit,
) {
    val s = Rhy.spacing
    val pal = Rhy.palette
    val start = remember(existing) { existing?.let { SmartRule.of(it.query) } ?: SmartRule() }
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var words by rememberSaveable { mutableStateOf(start.words) }
    var chosenTags by rememberSaveable { mutableStateOf(start.tags) }
    var chosenStatuses by rememberSaveable { mutableStateOf(start.statuses) }
    var within by rememberSaveable { mutableStateOf(when { start.withinDays != null -> Within.entries.firstOrNull { it.days == start.withinDays } ?: Within.WEEK; start.after != null || start.before != null -> Within.BETWEEN; else -> Within.ANY }) }
    var after by rememberSaveable { mutableStateOf(start.after.orEmpty()) }
    var before by rememberSaveable { mutableStateOf(start.before.orEmpty()) }
    var favourites by rememberSaveable { mutableStateOf(start.favoritesOnly) }
    var untagged by rememberSaveable { mutableStateOf(start.untagged) }
    var unlinked by rememberSaveable { mutableStateOf(start.unlinked) }
    var icon by rememberSaveable { mutableStateOf(existing?.icon) }
    var color by rememberSaveable { mutableStateOf(existing?.color) }
    fun day(t: String) = t.trim().takeIf { runCatching { java.time.LocalDate.parse(it) }.isSuccess }
    val badDay = within == Within.BETWEEN && ((after.isNotBlank() && day(after) == null) || (before.isNotBlank() && day(before) == null))
    val rule = SmartRule(
        words = words, tags = chosenTags, statuses = chosenStatuses,
        withinDays = within.days, after = if (within == Within.BETWEEN) day(after) else null, before = if (within == Within.BETWEEN) day(before) else null,
        favoritesOnly = favourites, untagged = untagged, unlinked = unlinked,
    )
    val query = rule.query()
    val found by produceState<Int?>(null, query) { value = null; if (query.isNotBlank()) { kotlinx.coroutines.delay(250); value = count(query) } }
    val canSave = name.isNotBlank() && query.isNotBlank() && !badDay
    fun save() { if (canSave) onSave(SmartFolder(existing?.id ?: java.util.UUID.randomUUID().toString(), name.trim(), query, icon, color)) }
    RhyScaffold(
        topBar = {
            RhyTopBar(
                title = { Text("Smart folder", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(RhyIcons.Close, contentDescription = "Cancel") } },
                actions = { RhyBarAction("Save", onClick = ::save, enabled = canSave, filled = true, modifier = Modifier.testTag("smart-save")) },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = s.gutter).padding(bottom = s.xxl).testTag("smart-editor"),
            verticalArrangement = Arrangement.spacedBy(s.sm),
        ) {
            Text(
                if (existing == null) "A new smart folder: a search kept as a place, its notes whatever matches now. Words are optional."
                else "A search kept as a place: its notes are whatever matches now. Words are optional.",
                style = Rhy.type.caption, color = pal.inkSoft,
            )
            // How many notes it finds now, as it is set: up here, in sight of the chips that change it.
            Text(
                when {
                    query.isBlank() -> "Choose words, tags, a status, a time or a switch below."
                    found == null -> "Counting…"
                    found == 1 -> "Finds 1 note now"
                    else -> "Finds $found notes now"
                },
                style = Rhy.type.caption, color = pal.ink, modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }.testTag("smart-count"),
            )
            RhyTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("smart-name"))
            RhySectionLabel("Words", Modifier.padding(top = s.sm))
            RhyTextField(
                value = words, onValueChange = { words = it.take(200) }, singleLine = true,
                placeholder = { Text("Words to find", maxLines = 1) },
                modifier = Modifier.fillMaxWidth().testTag("smart-words"),
            )
            if (tags.isNotEmpty()) {
                RhySectionLabel("Tags", Modifier.padding(top = s.sm))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                    for (t in tags.take(40)) {
                        val on = chosenTags.any { it.equals(t, true) }
                        RhyChip(selected = on, onClick = { chosenTags = if (on) chosenTags.filterNot { it.equals(t, true) } else chosenTags + t }, label = { Text("#$t", maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
            }
            RhySectionLabel("Status", Modifier.padding(top = s.sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                for (st in statuses) {
                    val on = chosenStatuses.any { it.equals(st, true) }
                    RhyChip(
                        selected = on, onClick = { chosenStatuses = if (on) chosenStatuses.filterNot { it.equals(st, true) } else chosenStatuses + st },
                        label = { Text(st, maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp),
                        leadingIcon = { Box(Modifier.size(8.dp).statusDot(NoteStatus.tint(st))) },
                    )
                }
            }
            RhySectionLabel("Edited", Modifier.padding(top = s.sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                for (w in Within.entries) RhyChip(selected = within == w, onClick = { within = w }, label = { Text(w.label, maxLines = 1) }, modifier = Modifier.heightIn(min = 48.dp))
            }
            if (within == Within.BETWEEN) FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                RhyTextField(value = after, onValueChange = { after = it.take(10) }, label = { Text("From") }, placeholder = { Text("2026-01-01") }, singleLine = true, isError = after.isNotBlank() && day(after) == null, modifier = Modifier.widthIn(min = 140.dp).weight(1f).testTag("smart-after"))
                RhyTextField(value = before, onValueChange = { before = it.take(10) }, label = { Text("Before") }, placeholder = { Text("2026-02-01") }, singleLine = true, isError = before.isNotBlank() && day(before) == null, modifier = Modifier.widthIn(min = 140.dp).weight(1f).testTag("smart-before"))
            }
            if (badDay) Text("Write days as year-month-day, such as 2026-12-01.", style = Rhy.type.caption, color = pal.danger)
            RhySwitchRow("Only favourites", checked = favourites, onCheckedChange = { favourites = it }, icon = RhyIcons.Star)
            RhySwitchRow("Only notes without tags", checked = untagged, onCheckedChange = { untagged = it }, icon = RhyIcons.Tag)
            RhySwitchRow("Only notes without links", checked = unlinked, onCheckedChange = { unlinked = it }, icon = RhyIcons.Link)
            RhySectionLabel("Icon and colour", Modifier.padding(top = s.sm))
            LooksChooser(icon, color, { icon = it }, { color = it }, fallback = RhyIcons.SmartFolder)
        }
    }
}

/** A status dot: the label's colour, as on its pill. */
@Composable
private fun Modifier.statusDot(t: com.daffyderp.rhylotic.core.model.NoteTint): Modifier = this.background(t.shade(Rhy.palette), RhyShapes.pill)
