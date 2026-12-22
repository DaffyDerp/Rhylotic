package com.daffyderp.rhylotic.feature.notes

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.toSize
import androidx.compose.animation.core.VectorConverter
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.data.ManuscriptState
import com.daffyderp.rhylotic.core.designsystem.LoadingState
import com.daffyderp.rhylotic.core.designsystem.MessageState
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyDropdownMenu
import com.daffyderp.rhylotic.core.designsystem.RhyScaffold
import com.daffyderp.rhylotic.core.designsystem.RhySecondaryButton
import com.daffyderp.rhylotic.core.designsystem.RhySegmented
import com.daffyderp.rhylotic.core.designsystem.RhyTopBar
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.Manuscripts
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.PlanNote
import com.daffyderp.rhylotic.core.model.PlannedChapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest

/** What the manuscript screen shows. */
sealed interface ManuscriptUi {
    data object Loading : ManuscriptUi
    data object NotAManuscript : ManuscriptUi
    data class Ready(val state: ManuscriptState) : ManuscriptUi
}

enum class ManuscriptMode { Binder, Corkboard }

class ManuscriptActions(
    val onBack: () -> Unit = {},
    val onOpenNote: (String) -> Unit = {},
    val onMoveChapter: (id: String, to: Int) -> Unit = { _, _ -> },
    val onMoveScene: (chapter: String, id: String, to: Int) -> Unit = { _, _, _ -> },
    /** A scene dragged (or moved by TalkBack) from chapter folder [from] to position [to] of chapter folder [into]. */
    val onMoveSceneTo: (from: String, id: String, into: String, to: Int) -> Unit = { _, _, _, _ -> },
    val onNewChapter: () -> Unit = {},
    val onNewScene: (chapter: String) -> Unit = {},
    /** Compile in [CompileFormat] with [CompileOptions]; the screen asks where to save (or prints, for PDF). */
    val onCompile: (CompileFormat, CompileOptions) -> Unit = { _, _ -> },
    val onMakeResearch: () -> Unit = {},
    val onUnmake: () -> Unit = {},
    /** The author and word target from the binder's slip (target 0: none). */
    val onSetAuthorAndTarget: (author: String, target: Int) -> Unit = { _, _ -> },
    /** A chapter renamed from the binder: a chapter folder's name, or a one-note chapter's title. */
    val onRenameChapter: (id: String, name: String) -> Unit = { _, _ -> },
)

@Composable
fun ManuscriptScreen(folderId: String, onBack: () -> Unit, onOpenNote: (String) -> Unit, onOpenNewNote: (String) -> Unit) {
    val data = dataContainer()
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val ui by produceState<ManuscriptUi>(ManuscriptUi.Loading, folderId) {
        data.manuscripts.state(folderId).collect { value = if (it == null) ManuscriptUi.NotAManuscript else ManuscriptUi.Ready(it) }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    // The book's language: the app's (the device's, unless set for this app alone).
    val language = ManuscriptExport.languageTag(context.resources.configuration.locales.get(0))
    // The compile waiting on the system's file picker: saved, because the activity may be recreated
    // behind the picker (a rotation, or the system reclaiming it), and then the file must still be written.
    var pendingSaved by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    fun pending(): Pair<CompileFormat, CompileOptions>? = pendingSaved?.let(::decodePending)
    fun setPending(f: CompileFormat?, o: CompileOptions?) { pendingSaved = if (f == null || o == null) null else encodePending(f, o) }
    var savedMessage by remember { mutableStateOf<String?>(null) }
    // EPUB and Word are written to a file the system's picker names; nothing leaves the phone otherwise.
    // Pictures are read from the attachment store and the book is built off the main thread.
    fun write(uri: android.net.Uri?) {
        val chosen = pending()
        setPending(null, null)
        if (uri == null) return
        if (chosen == null) {
            // The picker made a file but what to write is gone: take the empty file away again.
            runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri) }
            savedMessage = "Couldn't save the file"
            return
        }
        val (format, options) = chosen
        // Even if the screen closes during the wait, an unwritten file is taken away again.
        fun deleteQuietly(u: android.net.Uri) { runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, u) } }
        scope.launch {
            var written = false
            try {
            // From the repository, not the screen: after a recreation the screen may still be loading.
            val st = kotlinx.coroutines.withTimeoutOrNull(10_000) { data.manuscripts.state(folderId).filterNotNull().first() }
            val ok = st != null && kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    val m = st.toManuscript()
                    val pictures = { id: String -> exportImage(data.attachments.file(id)) }
                    val bytes = if (format == CompileFormat.Epub) ManuscriptExport.epub(m, options, id = java.util.UUID.randomUUID().toString(), modified = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString(), language = language, images = pictures)
                    else ManuscriptExport.docx(m, options, language = language, images = pictures)
                    context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
                }.isSuccess
            }
            // A failed compile (below, in finally) leaves no empty file where the user chose to save.
            written = ok
            savedMessage = if (ok) "Saved ${st!!.folder.name}.${format.extension}" else "Couldn't save the ${format.label} file"
            } finally {
                if (!written) kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { deleteQuietly(uri) }
            }
        }
    }
    val saveEpub = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument(CompileFormat.Epub.mime)) { write(it) }
    val saveDocx = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument(CompileFormat.Docx.mime)) { write(it) }

    ManuscriptContent(
        ui, notice = savedMessage, onNoticeShown = { savedMessage = null },
        actions = 
        ManuscriptActions(
            onBack = onBack, onOpenNote = onOpenNote,
            onMoveChapter = { id, to -> scope.launch { data.manuscripts.moveChapter(folderId, id, to) } },
            onMoveScene = { c, id, to -> scope.launch { data.manuscripts.moveScene(folderId, c, id, to) } },
            onMoveSceneTo = { from, id, into, to -> scope.launch { data.manuscripts.moveSceneTo(folderId, from, id, into, to) } },
            onNewChapter = { scope.launch { data.manuscripts.newChapter(folderId, "New chapter") } },
            onNewScene = { c -> scope.launch { onOpenNewNote(data.manuscripts.newScene(c, "")) } },
            onMakeResearch = { scope.launch { data.manuscripts.setResearch(folderId, null, make = true) } },
            onUnmake = { scope.launch { data.manuscripts.unmake(folderId); onBack() } },
            onSetAuthorAndTarget = { author, target -> scope.launch { data.manuscripts.setAuthorAndTarget(folderId, author, target) } },
            onRenameChapter = { id, name -> scope.launch { data.manuscripts.renameChapter(folderId, id, name) } },
            onCompile = { format, options ->
                val st = (ui as? ManuscriptUi.Ready)?.state ?: return@ManuscriptActions
                // The sheet opens with these choices next time.
                scope.launch { data.manuscripts.saveCompileChoices(folderId, format.extension, options.titlePage, options.sceneTitles, options.sceneBreak) }
                if (format == CompileFormat.Pdf) {
                    // The pictures come from the attachment store (this screen has no editor around it
                    // to lend one), scaled as EPUB and Word scale them.
                    val activity = context as? android.app.Activity
                    if (activity != null) scope.launch {
                        val html = kotlinx.coroutines.withContext(Dispatchers.IO) { printableBook(st.toManuscript(), options, language) { id -> data.attachments.file(id) } }
                        NotePrinter.printHtml(activity, st.folder.name, html)
                    }
                } else {
                    setPending(format, options)
                    (if (format == CompileFormat.Epub) saveEpub else saveDocx).launch("${st.folder.name}.${format.extension}")
                }
            },
        ),
    )
}

/**
 * A manuscript: its title and progress, then the binder (chapters with their scenes, in order,
 * research apart) or the corkboard (each chapter's scenes as index cards). Reordering is offered on
 * every chapter and scene as Move up / Move down (also TalkBack actions). New chapter and New scene
 * live in a bar under the content, never floating over it.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ManuscriptContent(ui: ManuscriptUi, actions: ManuscriptActions = ManuscriptActions(), initialMode: ManuscriptMode = ManuscriptMode.Binder, initialRearranging: Boolean = false, initialCompileOpen: Boolean = false,
    /** Opens the author and target slip at first (screenshots, tests). */
    initialDetailsOpen: Boolean = false,
    /** With [initialCompileOpen]: the sheet already asking about locked scenes (screenshots). */
    initialLockedWarning: Boolean = false,
    /** A short message to show once in the snackbar slip ("Saved The Crossing.epub"). */
    notice: String? = null, onNoticeShown: () -> Unit = {},
    /** For previews/screenshots: a piece shown lifted mid-drag, over the gap it would land in. */
    initialLift: Pair<ManuscriptLift, ManuscriptDrop>? = null,
) {
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    androidx.compose.runtime.LaunchedEffect(notice) { if (notice != null) { snackbar.showSnackbar(notice); onNoticeShown() } }
    val s = Rhy.spacing
    val p = Rhy.palette
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var menu by remember { mutableStateOf(false) }
    // Rearranging shows move buttons on every chapter and scene; otherwise the rows stay quiet
    // (TalkBack offers the moves on each row all the time).
    var rearranging by rememberSaveable { mutableStateOf(initialRearranging) }
    var compiling by rememberSaveable { mutableStateOf(initialCompileOpen) }
    // The author and target slip, at the top of the binder (in the window, not a dialog).
    var details by rememberSaveable { mutableStateOf(initialDetailsOpen) }
    /** The chapter being renamed on its slip, if any. */
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    val ready = ui as? ManuscriptUi.Ready
    if (compiling && ready != null) CompileSheet(ready.state, initialConfirming = initialLockedWarning, onDismiss = { compiling = false }) { f, o -> compiling = false; actions.onCompile(f, o) }
    RhyScaffold(
        snackbarHost = { com.daffyderp.rhylotic.core.designsystem.RhySnackbarHost(snackbar) },
        topBar = {
            RhyTopBar(
                title = { Text(ready?.state?.folder?.name ?: "Manuscript", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(RhyIcons.Back, contentDescription = "Back") } },
                actions = {
                    if (ready != null && rearranging) com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = { rearranging = false }) { Text("Done") }
                    else if (ready != null) {
                        IconButton(onClick = { compiling = true }) { Icon(RhyIcons.Book, contentDescription = "Compile") }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(RhyIcons.More, contentDescription = "More options") }
                            RhyDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                MenuRow("Author and target…") { menu = false; details = true }
                                MenuRow("Rearrange chapters and scenes") { menu = false; rearranging = true }
                                if (ready.state.planned.research == null) MenuRow("Add a research folder") { menu = false; actions.onMakeResearch() }
                                MenuRow("Stop being a manuscript") { menu = false; actions.onUnmake() }
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (ready != null) DockSurface(Modifier.testTag("manuscript-new-bar")) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = s.gutter, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(s.sm, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(s.xs),
                ) {
                    // A new scene is added in its own chapter (under its scenes, or after its cards).
                    RhyButton(onClick = actions.onNewChapter) { Icon(RhyIcons.Add, null, Modifier.size(20.dp)); Text("New chapter") }
                }
            }
        },
    ) { padding ->
        when (ui) {
            ManuscriptUi.Loading -> LoadingState(Modifier.padding(padding))
            ManuscriptUi.NotAManuscript -> MessageState(RhyIcons.Book, "Not a manuscript", "This folder isn't laid out as a manuscript.", Modifier.padding(padding), actionLabel = "Back", onAction = actions.onBack)
            is ManuscriptUi.Ready -> {
                val st = ui.state
                val planned = st.planned
                // After a drop the new order shows at once and holds until the database answers with it.
                var held by remember(planned) { mutableStateOf<List<PlannedChapter>?>(null) }
                val base = held ?: planned.chapters
                val board = remember { DragBoard(initialLift) }
                val density = androidx.compose.ui.platform.LocalDensity.current
                board.base = base
                board.corkboard = mode == ManuscriptMode.Corkboard
                board.haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
                board.edges = with(density) { padding.calculateTopPadding().toPx() to padding.calculateBottomPadding().toPx() }
                val lift = board.lift
                val drop = board.drop
                val shown = if (lift != null) Rearranging.without(base, lift) else base
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                // The slip opens at the top of the binder: bring it into view.
                androidx.compose.runtime.LaunchedEffect(details) { if (details && listState.firstVisibleItemIndex > 0) listState.animateScrollToItem(0) }
                val still = androidx.compose.ui.platform.LocalInspectionMode.current
                val reduced = com.daffyderp.rhylotic.core.designsystem.reducedMotion()
                // Near the top or bottom edge the list scrolls under the lifted piece, faster the closer it is.
                if (lift != null && !still) androidx.compose.runtime.LaunchedEffect(Unit) {
                    val edge = with(density) { 72.dp.toPx() }; val step = with(density) { 16.dp.toPx() }
                    fun speed(): Float {
                        val y = board.pointer.y.takeIf { board.pointer.isSpecified } ?: return 0f
                        val (top, bottom) = board.edges
                        return when { y < top + edge -> (y - top - edge) / edge; y > board.height - bottom - edge -> (y - (board.height - bottom - edge)) / edge; else -> 0f }.coerceIn(-1f, 1f)
                    }
                    // Frames are asked for only while the finger is in an edge band.
                    androidx.compose.runtime.snapshotFlow { board.pointer }.collectLatest {
                        while (speed() != 0f) {
                            androidx.compose.runtime.withFrameNanos { }
                            if (listState.scrollBy(speed() * step) == 0f) break
                            board.retarget()
                        }
                    }
                }
                fun finish() {
                    val (l, d) = board.finish() ?: return
                    if (d == Rearranging.origin(base, l)) return
                    held = Rearranging.applied(base, l, d)
                    when (l) {
                        is ManuscriptLift.Chapter -> actions.onMoveChapter(l.id, d.index)
                        is ManuscriptLift.Scene -> if (d.chapter == l.chapter) actions.onMoveScene(l.chapter, l.id, d.index) else actions.onMoveSceneTo(l.chapter, l.id, d.chapter!!, d.index)
                    }
                }
                val placement: androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset>? = if (reduced || still) null else com.daffyderp.rhylotic.core.designsystem.RhyMotion.settle()
                // A readable measure on wide screens: the book stays a column, centred.
                Box(
                    Modifier.fillMaxSize()
                        .onGloballyPositioned { board.origin = it.positionInRoot(); board.height = it.size.height.toFloat() }
                        .pointerInput(board) { dragGestures(board, ::finish) }
                        .testTag("manuscript-board"),
                    contentAlignment = Alignment.TopCenter,
                ) {
                LazyColumn(Modifier.widthIn(max = MANUSCRIPT_MAX_WIDTH), state = listState, contentPadding = PaddingValues(start = s.gutter, end = s.gutter, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + s.lg)) {
                    if (details) item(key = "details") {
                        DetailsSlip(st.plan.author, st.plan.target, planned.words, onCancel = { details = false }) { author, target ->
                            details = false
                            actions.onSetAuthorAndTarget(author, target)
                        }
                    }
                    item(key = "head") {
                        Column(Modifier.padding(bottom = s.md)) {
                            if (st.plan.author.isNotBlank()) Text(st.plan.author, style = Rhy.type.caption.copy(fontSize = 16.sp), color = p.inkSoft, modifier = Modifier.testTag("manuscript-author"))
                            Text(
                                Manuscripts.progress(planned.words, st.plan.target) + " · " + chapters(planned.chapters.size) + " · " + scenes(planned.sceneCount),
                                style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.padding(top = s.xs).testTag("manuscript-progress"),
                            )
                            if (st.plan.target > 0) ProgressRule(planned.words, st.plan.target, Modifier.padding(top = s.sm))
                            // No target yet: a quiet way to set one (also in More).
                            else if (!details) com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = { details = true }, modifier = Modifier.offset(x = (-12).dp).testTag("manuscript-set-target")) { Text("Set a word target") }
                            RhySegmented(
                                options = ManuscriptMode.entries.toList(), selected = mode, onSelect = { mode = it },
                                label = { if (it == ManuscriptMode.Binder) "Binder" else "Corkboard" },
                                modifier = Modifier.padding(top = s.md).testTag("manuscript-mode"),
                            )
                        }
                    }
                    if (planned.chapters.isNotEmpty()) item(key = "hint-drag") {
                        com.daffyderp.rhylotic.core.designsystem.FirstTimeHint(
                            com.daffyderp.rhylotic.core.designsystem.HintIds.MANUSCRIPT_DRAG,
                            "Hold a chapter or a scene and drag it to put it in its place; a scene can go into another chapter.",
                            Modifier.padding(vertical = s.xs),
                        )
                    }
                    if (planned.chapters.isEmpty()) item(key = "empty") {
                        // A bounded height: in a list the message can't fill the (unbounded) height itself.
                        MessageState(RhyIcons.Book, "No chapters yet", "Start with New chapter below. Folders inside this one are chapters; their notes are scenes.", Modifier.fillParentMaxHeight(0.75f).testTag("manuscript-empty"), tip = "Later, hold a chapter or scene to drag it into place, and Compile the book to PDF, EPUB or Word.")
                    }
                    val folders = shown.filter { it.isFolder }.map { it.id }
                    val liftH = with(density) { board.liftSize.height.toDp() }
                    shown.forEachIndexed { ci, chapter ->
                        if (lift is ManuscriptLift.Chapter && drop?.index == ci) item(key = "gap") { RowGap(liftH, board, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = placement)) }
                        item(key = "c-${chapter.id}") {
                            if (renaming == chapter.id) ChapterRenameSlip(chapter.title, onCancel = { renaming = null }) { name -> renaming = null; actions.onRenameChapter(chapter.id, name) }
                            else ChapterHeading(chapter, ci, shown.size, actions, mode, rearranging, board, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = placement), onRename = { renaming = chapter.id })
                        }
                        val gapAt = if (lift is ManuscriptLift.Scene && drop?.chapter == chapter.id) drop.index else null
                        // Neighbouring chapter folders, for TalkBack's "to the previous / next chapter".
                        val fi = folders.indexOf(chapter.id)
                        val near = (if (fi > 0) folders[fi - 1] else null) to folders.getOrNull(fi + 1).takeIf { fi >= 0 }
                        if (mode == ManuscriptMode.Binder) {
                            if (chapter.isFolder) {
                                chapter.scenes.forEachIndexed { si, scene ->
                                    if (gapAt == si) item(key = "gap") { RowGap(liftH, board, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = placement)) }
                                    item(key = "s-${scene.id}") { SceneRow(scene, st.bodies[scene.id].orEmpty(), chapter.id, si, chapter.scenes.size, actions, rearranging = rearranging, near = near, board = board, modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = placement)) }
                                }
                                if (gapAt != null && gapAt >= chapter.scenes.size) item(key = "gap") { RowGap(liftH, board, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = placement)) }
                                // Every chapter folder can take a new scene, at its end.
                                item(key = "add-${chapter.id}") { NewSceneRow(chapter, actions, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = placement)) }
                            } // A one-note chapter is its heading alone (tapping it opens the note).
                        } else item(key = "cards-${chapter.id}") {
                            // As many columns of cards as fit at about 150dp each, filling the width.
                            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = placement).padding(bottom = s.md).then(if (chapter.isFolder) Modifier.dragZone(board, Zone.Cards(chapter.id)) else Modifier)) {
                                val gap = s.sm
                                // Cards widen with the text size, so at 2.0 a phone shows one card a row, whole.
                                val minCard = CARD_MIN_WIDTH * density.fontScale.coerceIn(1f, 2f)
                                val cols = ((maxWidth + gap) / (minCard + gap)).toInt().coerceAtLeast(1)
                                val w = (maxWidth - gap * (cols - 1)) / cols
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap), maxItemsInEachRow = cols) {
                                    chapter.scenes.forEachIndexed { si, scene ->
                                        if (gapAt == si) androidx.compose.runtime.key("gap") { CardGap(board, Modifier.width(w).settlePlacement(placement)) }
                                        androidx.compose.runtime.key(scene.id) {
                                            IndexCard(scene, st.bodies[scene.id].orEmpty(), if (chapter.isFolder) chapter.id else null, si, chapter.scenes.size, actions, Modifier.width(w), near = near, board = board, placement = placement)
                                        }
                                    }
                                    if (gapAt != null && gapAt >= chapter.scenes.size) androidx.compose.runtime.key("gap") { CardGap(board, Modifier.width(w).settlePlacement(placement)) }
                                    if (chapter.isFolder) androidx.compose.runtime.key("add") { NewSceneCard(chapter, actions, Modifier.width(w).settlePlacement(placement)) }
                                }
                            }
                        }
                    }
                    if (lift is ManuscriptLift.Chapter && (drop?.index ?: 0) >= shown.size) item(key = "gap") { RowGap(liftH, board, Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = placement)) }
                    planned.research?.let { r ->
                        item(key = "research") {
                            Text("RESEARCH · ${r.name}", style = Rhy.type.overline, color = p.inkSoft, modifier = Modifier.padding(top = s.xl, bottom = s.xs).semantics { heading() })
                        }
                        planned.researchNotes.forEach { n ->
                            item(key = "r-${n.id}") { SceneRow(n, st.bodies[n.id].orEmpty(), null, 0, 1, actions, research = true) }
                        }
                    }
                }
                // The lifted piece rides over everything under the finger, a little larger, on a deeper shadow.
                if (lift != null) LiftedPiece(lift, base, st.bodies, board, mode, Modifier.align(Alignment.TopStart))
                }
            }
        }
    }
}

private fun chapters(n: Int) = if (n == 1) "1 chapter" else "$n chapters"
private fun scenes(n: Int) = if (n == 1) "1 scene" else "$n scenes"

@Composable
private fun MenuRow(label: String, onClick: () -> Unit) {
    Text(
        label, style = Rhy.type.reading.copy(fontSize = 16.sp), color = Rhy.palette.ink,
        modifier = Modifier.fillMaxWidth().widthIn(min = 200.dp).heightIn(min = 48.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

/** A hairline that fills to the share of the target written, in the accent. */
@Composable
private fun ProgressRule(words: Int, target: Int, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val share = (words.toFloat() / target).coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(3.dp).background(p.sunken, RoundedCornerShape(2.dp)).drawBehind {
        drawRoundRect(p.accent, size = size.copy(width = size.width * share), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
    }.testTag("manuscript-progress-rule"))
}

/** "New scene" at the end of a chapter folder's scenes in the binder: a quiet accent row, as wide as a scene. */
@Composable
private fun NewSceneRow(chapter: PlannedChapter, actions: ManuscriptActions, modifier: Modifier = Modifier) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(onClickLabel = "Add a scene to ${chapter.title}") { actions.onNewScene(chapter.id) }
            .semantics(mergeDescendants = true) { }
            .padding(start = s.sm, top = s.xxs, bottom = s.xxs)
            .testTag("new-scene-${chapter.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(RhyIcons.Add, contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp))
        Text("New scene", style = Rhy.type.reading.copy(fontSize = 15.sp, lineHeight = 20.sp), color = p.accent, modifier = Modifier.padding(start = s.xs))
    }
}

/** "New scene" after a chapter folder's cards on the corkboard: a blank card's place, outlined in faint dashes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.FlowRowScope.NewSceneCard(chapter: PlannedChapter, actions: ManuscriptActions, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier.heightIn(min = 72.dp).fillMaxRowHeight()
            .clip(shape)
            .drawBehind {
                val w = 1.dp.toPx()
                drawRoundRect(
                    p.inkFaint.copy(alpha = 0.7f), topLeft = Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .clickable(onClickLabel = "Add a scene to ${chapter.title}") { actions.onNewScene(chapter.id) }
            .semantics(mergeDescendants = true) { }
            .padding(12.dp)
            .testTag("new-card-${chapter.id}"),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(RhyIcons.Add, contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp))
        Text("New scene", style = Rhy.type.reading.copy(fontSize = 15.sp, lineHeight = 20.sp), color = p.accent, modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * The manuscript's author and word target, on a slip at the top of the binder in the same window
 * (no dialog over it): two fields, the progress the target would show, Cancel and Save. A target
 * may be typed with grouping ("90,000"); empty is none.
 */
@Composable
internal fun DetailsSlip(author: String, target: Int, words: Int, onCancel: () -> Unit, onSave: (author: String, target: Int) -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var name by rememberSaveable { mutableStateOf(author) }
    var goal by rememberSaveable { mutableStateOf(if (target > 0) "%,d".format(target) else "") }
    val parsed = Manuscripts.parseTarget(goal)
    Column(
        Modifier.fillMaxWidth().padding(top = s.xs, bottom = s.md)
            .raisedSurface(p, RhyShapes.control).clip(RhyShapes.control)
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("manuscript-details-slip"),
    ) {
        Text("Author and target", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.semantics { heading() })
        com.daffyderp.rhylotic.core.designsystem.RhyTextField(
            value = name, onValueChange = { name = it }, label = { Text("Author") }, placeholder = { Text("The name on the title page") }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
            modifier = Modifier.fillMaxWidth().padding(top = s.sm, end = s.sm).testTag("manuscript-author-field"),
        )
        com.daffyderp.rhylotic.core.designsystem.RhyTextField(
            value = goal, onValueChange = { goal = it }, label = { Text("Word target") }, placeholder = { Text("90,000") }, singleLine = true, isError = parsed == null,
            supportingText = { Text(when { parsed == null -> "Words as a whole number, up to 10,000,000"; parsed == 0 -> "Empty: no target"; else -> Manuscripts.progress(words, parsed) }) },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            modifier = Modifier.fillMaxWidth().padding(top = s.sm, end = s.sm).testTag("manuscript-target-field"),
        )
        Row(Modifier.align(Alignment.End)) {
            com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = onCancel, contentColor = p.ink) { Text("Cancel") }
            com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = { parsed?.let { onSave(name.trim(), it) } }, enabled = parsed != null) { Text("Save") }
        }
    }
}

/** Renaming a chapter in the binder, in place of its heading: the name, Cancel and Rename. */
@Composable
internal fun ChapterRenameSlip(current: String, onCancel: () -> Unit, onRename: (String) -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var name by rememberSaveable { mutableStateOf(current) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val ok = name.isNotBlank() && name.trim() != current
    Column(
        Modifier.fillMaxWidth().padding(top = s.md, bottom = s.xs)
            .raisedSurface(p, RhyShapes.control).clip(RhyShapes.control)
            .padding(start = s.md, end = s.xs, top = s.sm)
            .testTag("chapter-rename-slip"),
    ) {
        Text("Rename chapter", style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.semantics { heading() })
        com.daffyderp.rhylotic.core.designsystem.RhyTextField(
            value = name, onValueChange = { name = it.replace("\n", " ").take(200) }, label = { Text("Chapter") }, singleLine = true,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { if (ok) onRename(name.trim()) }),
            modifier = Modifier.fillMaxWidth().padding(top = s.xs, end = s.sm).focusRequester(focus).testTag("chapter-rename-field"),
        )
        Row(Modifier.align(Alignment.End)) {
            com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = onCancel, contentColor = p.ink) { Text("Cancel", maxLines = 1, softWrap = false) }
            com.daffyderp.rhylotic.core.designsystem.RhyTextButton(onClick = { onRename(name.trim()) }, enabled = ok) { Text("Rename", maxLines = 1, softWrap = false) }
        }
    }
}

private fun moveActions(index: Int, count: Int, name: String, move: (Int) -> Unit) = buildList {
    if (index > 0) add(CustomAccessibilityAction("Move $name up") { move(index - 1); true })
    if (index < count - 1) add(CustomAccessibilityAction("Move $name down") { move(index + 1); true })
}

/** A scene's moves into the neighbouring chapter folders: to the end of the one before, the start of the one after. */
private fun acrossActions(chapter: String, id: String, near: Pair<String?, String?>, prevCount: () -> Int, actions: ManuscriptActions) = buildList {
    near.first?.let { prev -> add(CustomAccessibilityAction("Move scene to the previous chapter") { actions.onMoveSceneTo(chapter, id, prev, prevCount()); true }) }
    near.second?.let { next -> add(CustomAccessibilityAction("Move scene to the next chapter") { actions.onMoveSceneTo(chapter, id, next, 0); true }) }
}

@Composable
private fun ChapterHeading(chapter: PlannedChapter, index: Int, count: Int, actions: ManuscriptActions, mode: ManuscriptMode, rearranging: Boolean = false, board: DragBoard? = null, modifier: Modifier = Modifier, ghost: Boolean = false, onRename: (() -> Unit)? = null) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Column(modifier) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (ghost) Modifier.shadow(6.dp, RhyShapes.control).background(p.raised, RhyShapes.control).padding(horizontal = s.sm, vertical = s.xs) else Modifier.padding(top = if (index == 0) s.sm else s.xl, bottom = s.xs))
            .then(if (board != null) Modifier.dragZone(board, Zone.Heading(chapter.id)) else Modifier)
            .testTag(if (ghost) "lifted-chapter-${chapter.id}" else "chapter-${chapter.id}")
            .then(if (!chapter.isFolder && !ghost) Modifier.clickable(onClickLabel = "Open ${chapter.title}") { actions.onOpenNote(chapter.id) } else Modifier)
            .then(if (ghost) Modifier.clearAndSetSemantics { } else Modifier.semantics(mergeDescendants = true) { heading(); customActions = moveActions(index, count, "chapter") { actions.onMoveChapter(chapter.id, it) } }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(chapter.title, style = Rhy.type.display.copy(fontSize = 22.sp, lineHeight = 28.sp), color = p.ink)
            Text("%,d words".format(chapter.words) + if (ghost && chapter.isFolder) " · " + scenes(chapter.scenes.size) else "", style = Rhy.type.meta, color = p.inkSoft)
        }
        if (rearranging) ReorderButtons(index, count, chapter.title.ifBlank { "chapter" }) { actions.onMoveChapter(chapter.id, it) }
        else {
            // The quill renames the chapter in place (new chapters all start as "New chapter").
            if (onRename != null && !ghost) androidx.compose.material3.IconButton(onClick = onRename, modifier = Modifier.testTag("rename-chapter-${chapter.id}")) {
                Icon(RhyIcons.Quill, contentDescription = "Rename ${chapter.title}", tint = p.inkSoft, modifier = Modifier.size(20.dp))
            }
            if (mode == ManuscriptMode.Binder && (board != null || ghost)) DragGrip(board, ManuscriptLift.Chapter(chapter.id), "chapter-${chapter.id}")
        }
    }
    if (mode == ManuscriptMode.Binder && !ghost) Box(Modifier.fillMaxWidth().height(1.dp).background(p.inkFaint.copy(alpha = 0.3f))) // faint-ok: a rule
    }
}

/** Up and down arrows, shown only where a move is possible (TalkBack gets them as actions on the row). */
@Composable
private fun ReorderButtons(index: Int, count: Int, what: String, move: (Int) -> Unit) {
    val p = Rhy.palette
    Row {
        if (index > 0) IconButton(onClick = { move(index - 1) }) { Icon(RhyIcons.ChevronUp, contentDescription = "Move $what up", tint = p.accent) }
        else Box(Modifier.size(48.dp))
        if (index < count - 1) IconButton(onClick = { move(index + 1) }) { Icon(RhyIcons.ChevronDown, contentDescription = "Move $what down", tint = p.accent) }
        else Box(Modifier.size(48.dp))
    }
}

/** How wide the manuscript's column may grow on a tablet. */
private val MANUSCRIPT_MAX_WIDTH = 880.dp

/** The narrowest an index card gets before the corkboard drops a column. */
private val CARD_MIN_WIDTH = 150.dp

@Composable
private fun SceneRow(
    scene: PlanNote, body: String, chapter: String?, index: Int, count: Int, actions: ManuscriptActions, research: Boolean = false, rearranging: Boolean = false,
    near: Pair<String?, String?> = null to null, board: DragBoard? = null, modifier: Modifier = Modifier, ghost: Boolean = false,
) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (board != null && chapter != null) Modifier.dragZone(board, Zone.Scene(scene.id, chapter)) else Modifier)
            .testTag(if (ghost) "lifted-scene-${scene.id}" else "scene-${scene.id}")
            .then(
                if (ghost) Modifier.shadow(6.dp, RhyShapes.control).background(p.raised, RhyShapes.control).clearAndSetSemantics { }
                else Modifier.clickable(onClickLabel = "Open ${scene.title.ifBlank { "Untitled" }}") { actions.onOpenNote(scene.id) }
                    .semantics { if (chapter != null) customActions = moveActions(index, count, "scene") { actions.onMoveScene(chapter, scene.id, it) } + acrossActions(chapter, scene.id, near, { board?.base?.firstOrNull { it.id == near.first }?.scenes?.size ?: 0 }, actions) },
            )
            .padding(vertical = s.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(start = if (research) 0.dp else s.sm)) {
            Text(scene.title.ifBlank { "Untitled" }, style = Rhy.type.reading.copy(fontSize = 17.sp, lineHeight = 22.sp), color = if (research) p.inkSoft else p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val preview = remember(body) { synopsisOf(body) }
            if (preview.isNotBlank()) Text(preview, style = Rhy.type.caption, color = p.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("%,d".format(scene.words), style = Rhy.type.figures.copy(fontSize = 14.sp), color = p.inkSoft, modifier = Modifier.padding(start = s.sm, end = if (chapter != null && !rearranging) 0.dp else s.sm))
        if (chapter != null && rearranging) ReorderButtons(index, count, scene.title.ifBlank { "scene" }) { actions.onMoveScene(chapter, scene.id, it) }
        else if (chapter != null && (board != null || ghost)) DragGrip(board, ManuscriptLift.Scene(scene.id, chapter), "scene-${scene.id}")
    }
}

/** An index card: the scene's title, its synopsis, status and words, with a red rule across the top. */
@Composable
private fun IndexCard(
    scene: PlanNote, body: String, chapter: String?, index: Int, count: Int, actions: ManuscriptActions, modifier: Modifier = Modifier,
    near: Pair<String?, String?> = null to null, board: DragBoard? = null, placement: androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset>? = null, ghost: Boolean = false,
) {
    val s = Rhy.spacing
    val p = Rhy.palette
    val status = remember(body) { frontMatterValue(body, "status") }
    Column(
        modifier
            // Its hit zone is where it settles, not where the spring has it on the way.
            .then(if (board != null && chapter != null) Modifier.dragZone(board, Zone.Scene(scene.id, chapter)) else Modifier)
            .settlePlacement(placement)
            .heightIn(min = 150.dp)
            .raisedSurface(p, RoundedCornerShape(6.dp), lifted = ghost)
            .testTag(if (ghost) "lifted-card-${scene.id}" else "card-${scene.id}")
            .then(
                if (ghost) Modifier.clearAndSetSemantics { }
                else Modifier.clickable(onClickLabel = "Open ${scene.title.ifBlank { "Untitled" }}") { actions.onOpenNote(scene.id) }
                    .semantics { if (chapter != null) customActions = moveActions(index, count, "card") { actions.onMoveScene(chapter, scene.id, it) } + acrossActions(chapter, scene.id, near, { board?.base?.firstOrNull { it.id == near.first }?.scenes?.size ?: 0 }, actions) },
            )
            .padding(vertical = 10.dp),
    ) {
        Text(scene.title.ifBlank { "Untitled" }, style = Rhy.type.reading.copy(fontSize = 15.sp, lineHeight = 20.sp), color = p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = s.sm))
        // The index card's red rule under its title, wherever the title ends (it grows with the text).
        Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(1.dp).background(p.danger.copy(alpha = 0.55f)))
        val lineHeight = 20.sp
        val ruleStep = with(androidx.compose.ui.platform.LocalDensity.current) { lineHeight.toPx() }
        Text(
            remember(body) { synopsisOf(body) }, style = Rhy.type.caption.copy(fontSize = 13.sp, lineHeight = lineHeight), color = p.inkSoft, maxLines = 5, overflow = TextOverflow.Ellipsis,
            // Faint ruling under the synopsis, one line per line of text.
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).drawBehind {
                var y = ruleStep
                while (y < size.height + 1f) { drawLine(p.accent.copy(alpha = 0.10f), Offset(0f, y), Offset(size.width, y), 0.6.dp.toPx()); y += ruleStep }
            }.padding(horizontal = s.sm),
        )
        Row(Modifier.padding(top = s.xs).padding(horizontal = s.sm), verticalAlignment = Alignment.CenterVertically) {
            // The scene's status in its colour, as on a note's card (Idea, Draft, Revising, Done or the writer's own).
            if (status != null) Box(Modifier.weight(1f)) { com.daffyderp.rhylotic.core.designsystem.StatusPill(status) }
            else Box(Modifier.weight(1f))
            Text("%,d".format(scene.words), style = Rhy.type.figures.copy(fontSize = 12.sp), color = p.inkSoft)
        }
    }
}

/** A scene's synopsis: its front matter's `synopsis:` if it has one, else its opening words. */
internal fun synopsisOf(body: String): String =
    frontMatterValue(body, "synopsis") ?: Markdown.preview(ManuscriptExport.withoutFrontMatter(body), 160).lineSequence().firstOrNull().orEmpty()

/** A value from the note's front matter (`key: value` between leading `---` lines), if present. */
internal fun frontMatterValue(body: String, key: String): String? {
    if (!body.startsWith("---\n")) return null
    val end = body.indexOf("\n---", 4).takeIf { it > 0 } ?: return null
    return body.substring(4, end).lineSequence().map { it.trim() }
        .firstOrNull { it.startsWith("$key:", ignoreCase = true) }?.substringAfter(':')?.trim()?.trim('"')?.takeIf { it.isNotEmpty() }
}


/**
 * Compile: a format (PDF through the print dialog, or an EPUB or Word file saved where you choose)
 * and how the book is set — a title page, scene titles (a working draft) or not (a reading copy),
 * and the mark between scenes. The manuscript's research folder is never compiled.
 */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun CompileSheet(state: ManuscriptState, initialConfirming: Boolean = false, onDismiss: () -> Unit, onCompile: (CompileFormat, CompileOptions) -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    // Opens with the choices of the last compile (kept in the plan).
    var format by rememberSaveable { mutableStateOf(CompileFormat.entries.firstOrNull { it.extension == state.plan.compileFormat } ?: CompileFormat.Pdf) }
    var titlePage by rememberSaveable { mutableStateOf(state.plan.titlePage) }
    var sceneTitles by rememberSaveable { mutableStateOf(state.plan.sceneTitles) }
    var sceneBreak by rememberSaveable { mutableStateOf(state.plan.sceneBreak) }
    val locked = state.planned.lockedScenes
    // Compile with locked scenes asks first: their text is sealed, so they are left out.
    var confirming by rememberSaveable { mutableStateOf(initialConfirming) }
    val nothing = remember(state) { state.toManuscript().chapters.isEmpty() }
    com.daffyderp.rhylotic.core.designsystem.RhySheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        // Scrolls: at large text the options outgrow a phone's height.
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = s.gutter).padding(bottom = s.xl).testTag("compile-sheet")) {
            Text("Compile ${state.folder.name}", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, color = p.ink, modifier = Modifier.semantics { heading() })
            Text(
                "%,d words in ".format(state.planned.words) + chapters(state.planned.chapters.size) + (state.planned.research?.let { " · research left out" } ?: "") +
                    (if (locked.isNotEmpty()) " · ${locked.size}\u00A0locked" else ""),
                style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.padding(top = s.xs, bottom = s.md),
            )
            RhySegmented(options = CompileFormat.entries.toList(), selected = format, onSelect = { format = it }, label = { it.label }, modifier = Modifier.fillMaxWidth().testTag("compile-format"))
            Text(
                when (format) {
                    CompileFormat.Pdf -> "Opens the print dialog: choose Save as PDF, or a printer."
                    CompileFormat.Epub -> "An e-book for readers and phones, pictures and their captions included."
                    CompileFormat.Docx -> "A Word document for editors and agents, pictures and their captions included."
                },
                style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = s.sm, bottom = s.sm),
            )
            // The switches' state on the rows themselves, so TalkBack reads On or Off.
            com.daffyderp.rhylotic.core.designsystem.RhySwitchRow("Title page", titlePage, { titlePage = it }, modifier = Modifier.semantics { toggleableState = androidx.compose.ui.state.ToggleableState(titlePage) }, supporting = "The title and ${state.plan.author.ifBlank { "the author" }} on a page of their own")
            com.daffyderp.rhylotic.core.designsystem.RhySwitchRow("Scene titles", sceneTitles, { sceneTitles = it }, modifier = Modifier.semantics { toggleableState = androidx.compose.ui.state.ToggleableState(sceneTitles) }, supporting = if (sceneTitles) "A working draft: each scene's title above it" else "A reading copy: scenes run on, with a mark between them")
            Text("BETWEEN SCENES", style = Rhy.type.overline, color = p.inkSoft, modifier = Modifier.padding(top = s.md, bottom = s.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                for (mark in listOf("⁂", "* * *", "#", "§")) {
                    com.daffyderp.rhylotic.core.designsystem.RhyChip(selected = sceneBreak == mark, onClick = { sceneBreak = mark }, label = { Text(mark) }, modifier = Modifier.heightIn(min = 48.dp))
                }
            }
            val go = { onCompile(format, CompileOptions(sceneTitles = sceneTitles, sceneBreak = sceneBreak, titlePage = titlePage)) }
            if (nothing) Text(
                if (locked.isEmpty()) "Nothing to compile yet: add a chapter first." else "Nothing to compile: every scene is locked. Unlock a scene to compile it.",
                style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = s.lg).testTag("compile-nothing"),
            )
            if (confirming && locked.isNotEmpty() && !nothing) Column(Modifier.padding(top = s.lg).testTag("compile-locked")) {
                // The warning gets the whole width; the choice sits under it.
                com.daffyderp.rhylotic.core.designsystem.RhyNotice(text = lockedWarning(locked.map { it.title }), icon = RhyIcons.Lock, tone = com.daffyderp.rhylotic.core.designsystem.NoticeTone.Danger)
                FlowRow(Modifier.fillMaxWidth().padding(top = s.sm), horizontalArrangement = Arrangement.spacedBy(s.sm, Alignment.End), verticalArrangement = Arrangement.spacedBy(s.xs)) {
                    RhySecondaryButton(onClick = { confirming = false }) { Text("Don't compile") }
                    RhyButton(onClick = go) { Text("Compile anyway") }
                }
            } else RhyButton(
                onClick = { if (locked.isNotEmpty()) confirming = true else go() }, enabled = !nothing,
                modifier = Modifier.fillMaxWidth().padding(top = if (nothing) s.sm else s.lg).testTag("compile-go"),
            ) { Text(if (format == CompileFormat.Pdf) "Print or save as PDF" else "Save ${format.label} file") }
        }
    }
}

/** "2 locked scenes will be left out: The last ferry and On deck. Unlock them to include their text." */
internal fun lockedWarning(titles: List<String>): String {
    val names = titles.map { it.ifBlank { "Untitled" } }
    val listed = when {
        names.size == 1 -> names[0]
        names.size <= 3 -> names.dropLast(1).joinToString(", ") + " and " + names.last()
        else -> names.take(2).joinToString(", ") + " and ${names.size - 2} more"
    }
    return if (names.size == 1) "1 locked scene will be left out: $listed. Unlock it to include its text."
    else "${names.size} locked scenes will be left out: $listed. Unlock them to include their text."
}

// ---------- Dragging in the binder and on the corkboard ----------

/** What a drag in the binder or on the corkboard has lifted: a scene of a chapter folder, or a whole chapter. */
sealed interface ManuscriptLift {
    data class Scene(val id: String, val chapter: String) : ManuscriptLift
    data class Chapter(val id: String) : ManuscriptLift
}

/**
 * Where a lifted piece would land: a scene at [index] among the other scenes of chapter folder
 * [chapter]; a chapter at [index] among the other chapters ([chapter] null).
 */
data class ManuscriptDrop(val chapter: String?, val index: Int)

/** The book as a drag shows it: the lifted piece taken out, where it started, and the book once it is dropped. */
internal object Rearranging {
    fun without(chapters: List<PlannedChapter>, lift: ManuscriptLift): List<PlannedChapter> = when (lift) {
        is ManuscriptLift.Chapter -> chapters.filter { it.id != lift.id }
        is ManuscriptLift.Scene -> chapters.map { c -> if (c.id == lift.chapter) c.copy(scenes = c.scenes.filter { it.id != lift.id }) else c }
    }

    fun origin(chapters: List<PlannedChapter>, lift: ManuscriptLift): ManuscriptDrop = when (lift) {
        is ManuscriptLift.Chapter -> ManuscriptDrop(null, chapters.indexOfFirst { it.id == lift.id })
        is ManuscriptLift.Scene -> ManuscriptDrop(lift.chapter, chapters.firstOrNull { it.id == lift.chapter }?.scenes?.indexOfFirst { it.id == lift.id } ?: -1)
    }

    fun applied(chapters: List<PlannedChapter>, lift: ManuscriptLift, drop: ManuscriptDrop): List<PlannedChapter> {
        val rest = without(chapters, lift)
        return when (lift) {
            is ManuscriptLift.Chapter -> {
                val c = chapters.firstOrNull { it.id == lift.id } ?: return chapters
                rest.toMutableList().apply { add(drop.index.coerceIn(0, size), c) }
            }
            is ManuscriptLift.Scene -> {
                val n = chapters.firstOrNull { it.id == lift.chapter }?.scenes?.firstOrNull { it.id == lift.id } ?: return chapters
                rest.map { c -> if (c.id == drop.chapter && c.isFolder) c.copy(scenes = c.scenes.toMutableList().apply { add(drop.index.coerceIn(0, size), n) }) else c }
            }
        }
    }
}

/** A place on the board a drag knows about: what can be lifted there, or where it can land. */
internal sealed interface Zone {
    data class Scene(val id: String, val chapter: String) : Zone
    data class Heading(val chapter: String) : Zone
    /** A chapter's corkboard, cards and the space after them (a drop there goes last). */
    data class Cards(val chapter: String) : Zone
    data class Grip(val lift: ManuscriptLift) : Zone
    data object Gap : Zone
}

/**
 * One drag at a time over the manuscript: what is lifted, where the finger is (in the board's
 * coordinates), and where it would land. The gesture lives on the board, not on the row or card,
 * so the piece can leave its chapter (and its row be recomposed elsewhere) without ending the drag.
 */
@androidx.compose.runtime.Stable
internal class DragBoard(initial: Pair<ManuscriptLift, ManuscriptDrop>?) {
    var lift by mutableStateOf(initial?.first)
    var drop by mutableStateOf(initial?.second)
    var pointer by mutableStateOf(Offset.Unspecified)
    var grab by mutableStateOf(Offset.Zero)
    var liftSize by mutableStateOf(androidx.compose.ui.unit.IntSize.Zero)
    /** Where the gap is (previews place the lifted piece by it). */
    var gap by mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
    private val preview = initial != null

    var base: List<PlannedChapter> = emptyList()
    var corkboard = false
    var haptics: androidx.compose.ui.hapticfeedback.HapticFeedback? = null
    var origin = Offset.Zero
    var height = 0f
    /** The bars' heights over and under the list, where scrolling starts. */
    var edges = 0f to 0f
    val zones = HashMap<Zone, androidx.compose.ui.geometry.Rect>()

    fun place(zone: Zone, c: androidx.compose.ui.layout.LayoutCoordinates) {
        val r = androidx.compose.ui.geometry.Rect(c.positionInRoot() - origin, c.size.toSize())
        zones[zone] = r
        if (zone == Zone.Gap) {
            gap = r
            // A preview has no finger: the piece hovers just off its gap.
            if (preview && pointer.isUnspecified && r.width > 0f) {
                if (liftSize == androidx.compose.ui.unit.IntSize.Zero) liftSize = androidx.compose.ui.unit.IntSize(r.width.toInt(), r.height.toInt())
                grab = Offset(r.width / 2, r.height / 2)
                pointer = r.center + Offset(r.width * 0.015f, -r.height * 0.08f)
            }
        }
    }

    /** What a press at [p] would lift, its bounds, and whether it was the grip (which drags at once). */
    fun liftAt(p: Offset): Triple<ManuscriptLift, androidx.compose.ui.geometry.Rect, Boolean>? {
        zones.entries.firstOrNull { (z, r) -> z is Zone.Grip && r.contains(p) }?.let { (z, _) ->
            val l = (z as Zone.Grip).lift
            val row = zones[if (l is ManuscriptLift.Scene) Zone.Scene(l.id, l.chapter) else Zone.Heading((l as ManuscriptLift.Chapter).id)] ?: return null
            return Triple(l, row, true)
        }
        zones.entries.firstOrNull { (z, r) -> z is Zone.Scene && r.contains(p) }?.let { (z, r) -> z as Zone.Scene; return Triple(ManuscriptLift.Scene(z.id, z.chapter), r, false) }
        zones.entries.firstOrNull { (z, r) -> z is Zone.Heading && r.contains(p) }?.let { (z, r) -> return Triple(ManuscriptLift.Chapter((z as Zone.Heading).chapter), r, false) }
        return null
    }

    fun begin(l: ManuscriptLift, bounds: androidx.compose.ui.geometry.Rect, at: Offset) {
        haptics?.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        liftSize = androidx.compose.ui.unit.IntSize(bounds.width.toInt(), bounds.height.toInt())
        grab = at - bounds.topLeft
        pointer = at
        drop = Rearranging.origin(base, l)
        lift = l
    }

    fun moveTo(p: Offset) { pointer = p; retarget() }

    /** The drop place under the finger; over the gap itself, or nowhere a piece can go, it stays. */
    fun retarget() {
        val l = lift ?: return
        val p = pointer.takeIf { it.isSpecified } ?: return
        if (zones[Zone.Gap]?.contains(p) == true) return
        val shown = Rearranging.without(base, l)
        val next: ManuscriptDrop? = when (l) {
            is ManuscriptLift.Scene -> {
                fun folder(id: String) = shown.firstOrNull { it.id == id && it.isFolder }
                zones.entries.firstNotNullOfOrNull { (z, r) ->
                    if (z !is Zone.Scene || z.id == l.id || !r.contains(p)) null
                    else folder(z.chapter)?.let { c ->
                        val i = c.scenes.indexOfFirst { it.id == z.id }
                        if (i < 0) null else ManuscriptDrop(c.id, i + if (if (corkboard) p.x > r.center.x else p.y > r.center.y) 1 else 0)
                    }
                } ?: zones.entries.firstNotNullOfOrNull { (z, r) -> if (z is Zone.Heading && r.contains(p)) folder(z.chapter)?.let { ManuscriptDrop(it.id, 0) } else null }
                // Under a chapter's last row of cards: last in that chapter (between cards: no change).
                ?: zones.entries.firstNotNullOfOrNull { (z, r) ->
                    if (z !is Zone.Cards || !r.contains(p)) null
                    else folder(z.chapter)?.takeIf { c -> zones.none { (zz, rr) -> zz is Zone.Scene && zz.chapter == c.id && zz.id != l.id && rr.bottom > p.y } }?.let { ManuscriptDrop(it.id, it.scenes.size) }
                }
            }
            is ManuscriptLift.Chapter -> {
                // Each chapter's block on screen: its heading down to its last scene or card.
                fun block(c: PlannedChapter) = zones.entries.filter { (z, _) -> (z is Zone.Heading && z.chapter == c.id && c.id != l.id) || (z is Zone.Scene && z.chapter == c.id) || (z is Zone.Cards && z.chapter == c.id) }
                    .map { it.value }.takeIf { it.isNotEmpty() }?.let { rs -> rs.minOf { it.top } to rs.maxOf { it.bottom } }
                var at: Int? = null
                var lastSeen = -1
                for ((i, c) in shown.withIndex()) {
                    val (top, bottom) = block(c) ?: continue
                    lastSeen = i
                    if ((top + bottom) / 2 > p.y) { at = i; break }
                }
                ManuscriptDrop(null, at ?: (lastSeen + 1).coerceAtLeast(0)).takeIf { at != null || lastSeen >= 0 }
            }
        }
        if (next != null && next != drop) {
            drop = next
            haptics?.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        }
    }

    /** Ends the drag: what was lifted and where it lands. */
    fun finish(): Pair<ManuscriptLift, ManuscriptDrop>? {
        val l = lift; val d = drop
        lift = null; drop = null; pointer = Offset.Unspecified; gap = null
        zones.remove(Zone.Gap)
        return if (l != null && d != null) l to d else null
    }
}

/** Tells [board] where this piece is, while it is on screen. */
@Composable
private fun Modifier.dragZone(board: DragBoard, zone: Zone): Modifier {
    androidx.compose.runtime.DisposableEffect(board, zone) { onDispose { board.zones.remove(zone) } }
    return onGloballyPositioned { board.place(zone, it) }
}

/**
 * The board's gesture: a long press on a scene, card or chapter heading lifts it; a grip lifts at
 * once when dragged. Once lifted, every event is the drag's (taken before the list or the card
 * sees it, so the list doesn't scroll and the card doesn't open); release drops.
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.dragGestures(board: DragBoard, onDrop: () -> Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val (lift, bounds, grip) = board.liftAt(down.position) ?: return@awaitEachGesture
        var at = down.position
        if (grip) {
            var moved = Offset.Zero
            while (true) {
                val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val c = e.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (!c.pressed) return@awaitEachGesture
                moved += c.position - c.previousPosition
                if (moved.getDistance() > viewConfiguration.touchSlop) { c.consume(); at = c.position; break }
            }
        } else {
            val long = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            at = long.position
        }
        board.begin(lift, bounds, down.position)
        board.pointer = at
        while (true) {
            val e = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val c = e.changes.firstOrNull { it.id == down.id }
            if (c == null) { onDrop(); break }
            c.consume()
            if (!c.pressed) { onDrop(); break }
            board.moveTo(c.position)
        }
    }
}

/**
 * Moves to a new place in its row of cards on [spec] (the settle spring) instead of jumping: the
 * cards a lifted one passes step aside. Null: no animation (reduced motion, previews).
 */
@Composable
private fun Modifier.settlePlacement(spec: androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset>?): Modifier {
    if (spec == null) return this
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<androidx.compose.ui.unit.IntOffset?>(null) }
    val anim = remember { mutableStateOf<androidx.compose.animation.core.Animatable<androidx.compose.ui.unit.IntOffset, androidx.compose.animation.core.AnimationVector2D>?>(null) }
    return onPlaced { target = it.positionInParent().round() }.offset {
        val t = target ?: return@offset androidx.compose.ui.unit.IntOffset.Zero
        val a = anim.value ?: androidx.compose.animation.core.Animatable(t, androidx.compose.ui.unit.IntOffset.VectorConverter).also { anim.value = it }
        if (a.targetValue != t) scope.launch { a.animateTo(t, spec) }
        a.value - t
    }
}

/** The gap a lifted row or chapter would land in: its height, with the outline's accent rule and dot across it. */
@Composable
private fun RowGap(height: androidx.compose.ui.unit.Dp, board: DragBoard, modifier: Modifier = Modifier) {
    val pal = Rhy.palette
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(height.coerceAtLeast(24.dp)).dragZone(board, Zone.Gap).testTag("manuscript-gap")) {
        val y = size.height / 2
        drawCircle(pal.accent, radius = 3.dp.toPx(), center = Offset(3.dp.toPx(), y))
        drawLine(pal.accent, Offset(3.dp.toPx(), y), Offset(size.width, y), strokeWidth = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

/** The place a lifted card would land: a card-sized slot outlined in the accent, dashed, on a faint wash. */
@Composable
private fun CardGap(board: DragBoard, modifier: Modifier = Modifier) {
    val pal = Rhy.palette
    val h = with(androidx.compose.ui.platform.LocalDensity.current) { board.liftSize.height.toDp() }.coerceAtLeast(150.dp)
    androidx.compose.foundation.Canvas(modifier.height(h).dragZone(board, Zone.Gap).testTag("manuscript-gap")) {
        val r = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
        drawRoundRect(pal.accent.copy(alpha = 0.06f), cornerRadius = r)
        val w = 1.5.dp.toPx()
        drawRoundRect(
            pal.accent.copy(alpha = 0.55f), topLeft = Offset(w / 2, w / 2), size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w), cornerRadius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = w, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
        )
    }
}

/** The lifted piece under the finger: the row, card or chapter heading itself, slightly larger, on a deeper shadow. */
@Composable
private fun LiftedPiece(lift: ManuscriptLift, chapters: List<PlannedChapter>, bodies: Map<String, String>, board: DragBoard, mode: ManuscriptMode, modifier: Modifier) {
    if (board.pointer.isUnspecified || board.liftSize.width == 0) return
    val w = with(androidx.compose.ui.platform.LocalDensity.current) { board.liftSize.width.toDp() }
    Box(
        modifier.offset { (board.pointer - board.grab).round() }.width(w)
            .graphicsLayer { scaleX = LIFT_SCALE; scaleY = LIFT_SCALE }
            .testTag("manuscript-lifted"),
    ) {
        when (lift) {
            is ManuscriptLift.Chapter -> chapters.firstOrNull { it.id == lift.id }?.let { ChapterHeading(it, 0, 1, ManuscriptActions(), mode, ghost = true) }
            is ManuscriptLift.Scene -> chapters.firstOrNull { it.id == lift.chapter }?.scenes?.firstOrNull { it.id == lift.id }?.let { n ->
                if (mode == ManuscriptMode.Corkboard) IndexCard(n, bodies[n.id].orEmpty(), lift.chapter, 0, 1, ManuscriptActions(), Modifier.fillMaxWidth(), ghost = true)
                else SceneRow(n, bodies[n.id].orEmpty(), lift.chapter, 0, 1, ManuscriptActions(), ghost = true)
            }
        }
    }
}

/** How much a lifted piece grows: enough to read as picked up, not enough to jump. */
private const val LIFT_SCALE = 1.03f

/**
 * A drag handle, as the editor's outline draws it: six dots in two columns in `inkFaint`. Dragging
 * it lifts its row at once (no long press); TalkBack moves rows with the row's own actions instead.
 */
@Composable
private fun DragGrip(board: DragBoard?, lift: ManuscriptLift, tag: String) {
    val ink = Rhy.palette.inkFaint
    androidx.compose.foundation.Canvas(
        Modifier.size(48.dp).then(if (board != null) Modifier.dragZone(board, Zone.Grip(lift)) else Modifier).testTag("grip-$tag").clearAndSetSemantics { },
    ) {
        val r = 1.6.dp.toPx(); val dx = 3.dp.toPx(); val dy = 5.dp.toPx()
        val cx = size.width / 2; val cy = size.height / 2
        for (col in listOf(-1, 1)) for (row in -1..1) drawCircle(ink, radius = r, center = Offset(cx + col * dx, cy + row * dy))
    }
}

/** The pending compile as a saved string: format, scene titles, title page, then the scene break (which may hold anything). */
internal fun encodePending(f: CompileFormat, o: CompileOptions): String = "${f.name}|${o.sceneTitles}|${o.titlePage}|${o.sceneBreak}"

internal fun decodePending(s: String): Pair<CompileFormat, CompileOptions>? {
    val parts = s.split('|', limit = 4)
    if (parts.size < 4) return null
    val f = CompileFormat.entries.firstOrNull { it.name == parts[0] } ?: return null
    return f to CompileOptions(sceneTitles = parts[1].toBoolean(), titlePage = parts[2].toBoolean(), sceneBreak = parts[3])
}
