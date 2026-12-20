package com.daffyderp.rhylotic.feature.notes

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
    val onNewChapter: () -> Unit = {},
    val onNewScene: (chapter: String) -> Unit = {},
    /** Compile in [CompileFormat] with [CompileOptions]; the screen asks where to save (or prints, for PDF). */
    val onCompile: (CompileFormat, CompileOptions) -> Unit = { _, _ -> },
    val onMakeResearch: () -> Unit = {},
    val onUnmake: () -> Unit = {},
)

@Composable
fun ManuscriptScreen(folderId: String, onBack: () -> Unit, onOpenNote: (String) -> Unit, onOpenNewNote: (String) -> Unit) {
    val data = dataContainer()
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    val ui by produceState<ManuscriptUi>(ManuscriptUi.Loading, folderId) {
        data.manuscripts.state(folderId).collect { value = if (it == null) ManuscriptUi.NotAManuscript else ManuscriptUi.Ready(it) }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val attachments = LocalAttachments.current
    var pending by remember { mutableStateOf<Pair<CompileFormat, CompileOptions>?>(null) }
    var savedMessage by remember { mutableStateOf<String?>(null) }
    // EPUB and Word are written to a file the system's picker names; nothing leaves the phone otherwise.
    fun write(uri: android.net.Uri?) {
        val st = (ui as? ManuscriptUi.Ready)?.state
        val (format, options) = pending ?: return
        pending = null
        if (uri == null || st == null) return
        scope.launch {
            val ok = kotlinx.coroutines.withContext(Dispatchers.IO) {
                runCatching {
                    val m = st.toManuscript()
                    val bytes = if (format == CompileFormat.Epub) ManuscriptExport.epub(m, options, id = java.util.UUID.randomUUID().toString(), modified = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString())
                    else ManuscriptExport.docx(m, options)
                    context.contentResolver.openOutputStream(uri)!!.use { it.write(bytes) }
                }.isSuccess
            }
            savedMessage = if (ok) "Saved ${st.folder.name}.${format.extension}" else "Couldn't save the ${format.label} file"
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
            onNewChapter = { scope.launch { data.manuscripts.newChapter(folderId, "New chapter") } },
            onNewScene = { c -> scope.launch { onOpenNewNote(data.manuscripts.newScene(c, "")) } },
            onMakeResearch = { scope.launch { data.manuscripts.setResearch(folderId, null, make = true) } },
            onUnmake = { scope.launch { data.manuscripts.unmake(folderId); onBack() } },
            onCompile = { format, options ->
                val st = (ui as? ManuscriptUi.Ready)?.state ?: return@ManuscriptActions
                if (format == CompileFormat.Pdf) {
                    (context as? android.app.Activity)?.let { a ->
                        NotePrinter.printHtml(a, st.folder.name, ManuscriptExport.html(st.toManuscript(), options) { id -> NotePrinter.imageUri(attachments, id) })
                    }
                } else {
                    pending = format to options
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
    /** A short message to show once in the snackbar slip ("Saved The Crossing.epub"). */
    notice: String? = null, onNoticeShown: () -> Unit = {},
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
    val ready = ui as? ManuscriptUi.Ready
    if (compiling && ready != null) CompileSheet(ready.state, onDismiss = { compiling = false }) { f, o -> compiling = false; actions.onCompile(f, o) }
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
                    RhyButton(onClick = actions.onNewChapter) { Icon(RhyIcons.Add, null, Modifier.size(20.dp)); Text("New chapter") }
                    val last = ready.state.planned.chapters.lastOrNull { it.isFolder }
                    if (last != null) RhySecondaryButton(onClick = { actions.onNewScene(last.id) }) { Icon(RhyIcons.Note, null, Modifier.size(20.dp)); Text("New scene") }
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
                // A readable measure on wide screens: the book stays a column, centred.
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(Modifier.widthIn(max = MANUSCRIPT_MAX_WIDTH), contentPadding = PaddingValues(start = s.gutter, end = s.gutter, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + s.lg)) {
                    item(key = "head") {
                        Column(Modifier.padding(bottom = s.md)) {
                            if (st.plan.author.isNotBlank()) Text(st.plan.author, style = Rhy.type.caption.copy(fontSize = 16.sp), color = p.inkSoft)
                            Text(
                                Manuscripts.progress(planned.words, st.plan.target) + " · " + chapters(planned.chapters.size) + " · " + scenes(planned.sceneCount),
                                style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.padding(top = s.xs).testTag("manuscript-progress"),
                            )
                            if (st.plan.target > 0) ProgressRule(planned.words, st.plan.target, Modifier.padding(top = s.sm))
                            RhySegmented(
                                options = ManuscriptMode.entries.toList(), selected = mode, onSelect = { mode = it },
                                label = { if (it == ManuscriptMode.Binder) "Binder" else "Corkboard" },
                                modifier = Modifier.padding(top = s.md).testTag("manuscript-mode"),
                            )
                        }
                    }
                    if (planned.chapters.isEmpty()) item(key = "empty") {
                        MessageState(RhyIcons.Book, "No chapters yet", "Start with New chapter below. Folders inside this one are chapters; their notes are scenes.")
                    }
                    planned.chapters.forEachIndexed { ci, chapter ->
                        item(key = "c-${chapter.id}") {
                            ChapterHeading(chapter, ci, planned.chapters.size, actions, mode, rearranging)
                        }
                        if (mode == ManuscriptMode.Binder) {
                            if (chapter.isFolder) chapter.scenes.forEachIndexed { si, scene ->
                                item(key = "s-${scene.id}") { SceneRow(scene, st.bodies[scene.id].orEmpty(), chapter.id, si, chapter.scenes.size, actions, rearranging = rearranging) }
                            } // A one-note chapter is its heading alone (tapping it opens the note).
                        } else item(key = "cards-${chapter.id}") {
                            // As many columns of cards as fit at about 150dp each, filling the width.
                            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.padding(bottom = s.md)) {
                                val gap = s.sm
                                // Cards widen with the text size, so at 2.0 a phone shows one card a row, whole.
                                val minCard = CARD_MIN_WIDTH * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 2f)
                                val cols = ((maxWidth + gap) / (minCard + gap)).toInt().coerceAtLeast(1)
                                val w = (maxWidth - gap * (cols - 1)) / cols
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(gap), verticalArrangement = Arrangement.spacedBy(gap), maxItemsInEachRow = cols) {
                                    chapter.scenes.forEachIndexed { si, scene ->
                                        IndexCard(scene, st.bodies[scene.id].orEmpty(), if (chapter.isFolder) chapter.id else null, si, chapter.scenes.size, actions, Modifier.width(w))
                                    }
                                }
                            }
                        }
                    }
                    planned.research?.let { r ->
                        item(key = "research") {
                            Text("RESEARCH · ${r.name}", style = Rhy.type.overline, color = p.inkSoft, modifier = Modifier.padding(top = s.xl, bottom = s.xs).semantics { heading() })
                        }
                        planned.researchNotes.forEach { n ->
                            item(key = "r-${n.id}") { SceneRow(n, st.bodies[n.id].orEmpty(), null, 0, 1, actions, research = true) }
                        }
                    }
                }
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

private fun moveActions(index: Int, count: Int, name: String, move: (Int) -> Unit) = buildList {
    if (index > 0) add(CustomAccessibilityAction("Move $name up") { move(index - 1); true })
    if (index < count - 1) add(CustomAccessibilityAction("Move $name down") { move(index + 1); true })
}

@Composable
private fun ChapterHeading(chapter: PlannedChapter, index: Int, count: Int, actions: ManuscriptActions, mode: ManuscriptMode, rearranging: Boolean = false) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Row(
        Modifier.fillMaxWidth().padding(top = if (index == 0) s.sm else s.xl, bottom = s.xs)
            .then(if (!chapter.isFolder) Modifier.clickable(onClickLabel = "Open ${chapter.title}") { actions.onOpenNote(chapter.id) } else Modifier)
            .semantics(mergeDescendants = true) { heading(); customActions = moveActions(index, count, "chapter") { actions.onMoveChapter(chapter.id, it) } }
            .testTag("chapter-${chapter.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(chapter.title, style = Rhy.type.display.copy(fontSize = 22.sp, lineHeight = 28.sp), color = p.ink)
            Text("%,d words".format(chapter.words), style = Rhy.type.meta, color = p.inkSoft)
        }
        if (rearranging) ReorderButtons(index, count, "chapter") { actions.onMoveChapter(chapter.id, it) }
    }
    if (mode == ManuscriptMode.Binder) Box(Modifier.fillMaxWidth().height(1.dp).background(p.inkFaint.copy(alpha = 0.3f))) // faint-ok: a rule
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
private fun SceneRow(scene: PlanNote, body: String, chapter: String?, index: Int, count: Int, actions: ManuscriptActions, research: Boolean = false, rearranging: Boolean = false) {
    val s = Rhy.spacing
    val p = Rhy.palette
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clickable(onClickLabel = "Open ${scene.title.ifBlank { "Untitled" }}") { actions.onOpenNote(scene.id) }
            .semantics { if (chapter != null) customActions = moveActions(index, count, "scene") { actions.onMoveScene(chapter, scene.id, it) } }
            .padding(vertical = s.xs).testTag("scene-${scene.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(start = if (research) 0.dp else s.sm)) {
            Text(scene.title.ifBlank { "Untitled" }, style = Rhy.type.reading.copy(fontSize = 17.sp, lineHeight = 22.sp), color = if (research) p.inkSoft else p.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val preview = remember(body) { synopsisOf(body) }
            if (preview.isNotBlank()) Text(preview, style = Rhy.type.caption, color = p.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("%,d".format(scene.words), style = Rhy.type.figures.copy(fontSize = 14.sp), color = p.inkSoft, modifier = Modifier.padding(horizontal = s.sm))
        if (chapter != null && rearranging) ReorderButtons(index, count, "scene") { actions.onMoveScene(chapter, scene.id, it) }
    }
}

/** An index card: the scene's title, its synopsis, status and words, with a red rule across the top. */
@Composable
private fun IndexCard(scene: PlanNote, body: String, chapter: String?, index: Int, count: Int, actions: ManuscriptActions, modifier: Modifier = Modifier) {
    val s = Rhy.spacing
    val p = Rhy.palette
    val status = remember(body) { frontMatterValue(body, "status") }
    Column(
        modifier.heightIn(min = 150.dp)
            .raisedSurface(p, RoundedCornerShape(6.dp))
            .clickable(onClickLabel = "Open ${scene.title.ifBlank { "Untitled" }}") { actions.onOpenNote(scene.id) }
            .semantics { if (chapter != null) customActions = moveActions(index, count, "card") { actions.onMoveScene(chapter, scene.id, it) } }
            .padding(vertical = 10.dp).testTag("card-${scene.id}"),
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
            if (status != null) Text(status.uppercase(), style = Rhy.type.overline.copy(fontSize = 9.sp), color = p.accent, modifier = Modifier.weight(1f))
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
internal fun CompileSheet(state: ManuscriptState, onDismiss: () -> Unit, onCompile: (CompileFormat, CompileOptions) -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    var format by rememberSaveable { mutableStateOf(CompileFormat.Pdf) }
    var titlePage by rememberSaveable { mutableStateOf(true) }
    var sceneTitles by rememberSaveable { mutableStateOf(state.plan.sceneTitles) }
    var sceneBreak by rememberSaveable { mutableStateOf(state.plan.sceneBreak) }
    com.daffyderp.rhylotic.core.designsystem.RhySheet(onDismissRequest = onDismiss, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        // Scrolls: at large text the options outgrow a phone's height.
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = s.gutter).padding(bottom = s.xl).testTag("compile-sheet")) {
            Text("Compile ${state.folder.name}", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, color = p.ink, modifier = Modifier.semantics { heading() })
            Text(
                "%,d words in ".format(state.planned.words) + chapters(state.planned.chapters.size) + (state.planned.research?.let { " · research left out" } ?: ""),
                style = Rhy.type.meta, color = p.inkSoft, modifier = Modifier.padding(top = s.xs, bottom = s.md),
            )
            RhySegmented(options = CompileFormat.entries.toList(), selected = format, onSelect = { format = it }, label = { it.label }, modifier = Modifier.fillMaxWidth().testTag("compile-format"))
            Text(
                when (format) {
                    CompileFormat.Pdf -> "Opens the print dialog: choose Save as PDF, or a printer."
                    CompileFormat.Epub -> "An e-book for readers and phones. Pictures are left out for now."
                    CompileFormat.Docx -> "A Word document for editors and agents. Pictures are left out for now."
                },
                style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(top = s.sm, bottom = s.sm),
            )
            com.daffyderp.rhylotic.core.designsystem.RhySwitchRow("Title page", titlePage, { titlePage = it }, supporting = "The title and ${state.plan.author.ifBlank { "the author" }} on a page of their own")
            com.daffyderp.rhylotic.core.designsystem.RhySwitchRow("Scene titles", sceneTitles, { sceneTitles = it }, supporting = if (sceneTitles) "A working draft: each scene's title above it" else "A reading copy: scenes run on, with a mark between them")
            Text("BETWEEN SCENES", style = Rhy.type.overline, color = p.inkSoft, modifier = Modifier.padding(top = s.md, bottom = s.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm)) {
                for (mark in listOf("⁂", "* * *", "#", "§")) {
                    com.daffyderp.rhylotic.core.designsystem.RhyChip(selected = sceneBreak == mark, onClick = { sceneBreak = mark }, label = { Text(mark) }, modifier = Modifier.heightIn(min = 48.dp))
                }
            }
            RhyButton(
                onClick = { onCompile(format, CompileOptions(sceneTitles = sceneTitles, sceneBreak = sceneBreak, titlePage = titlePage)) },
                modifier = Modifier.fillMaxWidth().padding(top = s.lg).testTag("compile-go"),
            ) { Text(if (format == CompileFormat.Pdf) "Print or save as PDF" else "Save ${format.label} file") }
        }
    }
}
