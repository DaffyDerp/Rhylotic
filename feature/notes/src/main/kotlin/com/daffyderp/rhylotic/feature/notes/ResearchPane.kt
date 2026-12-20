package com.daffyderp.rhylotic.feature.notes

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.data.ResearchNote
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyMotion
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.paperGrain
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import kotlinx.coroutines.launch

/**
 * The research a manuscript keeps beside its draft, as the editor shows it: the notes of the
 * manuscript's research folder and how to read one ([load] gives its text, null if it can't be read).
 */
class ResearchShelf(val notes: List<ResearchNote>, val load: suspend (id: String) -> String?)

/** From this editor width research lies beside the writing column; narrower, it comes up in a sheet. */
internal val RESEARCH_PANE_MIN_WIDTH = 840.dp

/** The side pane's width in an editor [total] wide: a third or so, so the reading column keeps its 620 dp on a 1024 dp window. */
internal fun researchPaneWidth(total: Dp): Dp = (total * 0.36f).coerceIn(300.dp, 400.dp)

/**
 * The research pane on a wide window: a sheet of paper lying beside the writing column (as the
 * open note lies beside the list), the list of research notes on top and the chosen one under it.
 */
@Composable
internal fun ResearchSidePane(
    shelf: ResearchShelf,
    chosen: String?,
    onChoose: (String) -> Unit,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
    onWikiLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = Rhy.palette
    val shape = RoundedCornerShape(22.dp)
    // Fades and slides in a little; the column beside it takes its new width at once (one reflow, not one per frame).
    val still = LocalInspectionMode.current
    val enter = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, RhyMotion.settle()) }
    val slide = with(LocalDensity.current) { 16.dp.toPx() }
    Box(
        modifier.fillMaxHeight()
            .graphicsLayer { alpha = enter.value.coerceIn(0f, 1f); translationX = (1f - enter.value) * slide }
            .padding(start = 4.dp, top = Rhy.spacing.sm, end = 12.dp, bottom = 12.dp)
            .raisedSurface(p, shape, color = p.page, lifted = true)
            .clip(shape)
            .semantics { paneTitle = "Research" }
            .testTag("research-pane"),
    ) {
        ResearchPanel(shelf, chosen, onChoose, onOpen, onClose, onWikiLink)
    }
}

/**
 * The research sheet on a phone: in the window (not a dialog), over the editor, which stays
 * alive under it with its caret, scroll and undo history. Tap the shade, Close, or drag the
 * handle down to put it away.
 */
@Composable
internal fun ResearchSheet(
    visible: Boolean,
    shelf: ResearchShelf,
    chosen: String?,
    onChoose: (String) -> Unit,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
    onWikiLink: (String) -> Unit,
) {
    val p = Rhy.palette
    Box(Modifier.fillMaxSize()) {
        // The shade fades with the sheet; it takes taps (to close) only while the sheet is up.
        val shade by animateFloatAsState(if (visible) 1f else 0f, tween(if (visible) 160 else 120), label = "shade")
        if (shade > 0f) Box(
            Modifier.fillMaxSize()
                .graphicsLayer { alpha = shade }
                .background((if (p.dark) Color.Black else p.shadow).copy(alpha = if (p.dark) 0.55f else 0.36f))
                .then(if (visible) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close research", onClick = onClose) else Modifier),
        )
        AnimatedVisibility(
            visible, modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(RhyMotion.settle()) { it } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(120)),
        ) {
            val scope = rememberCoroutineScope()
            val drag = remember { Animatable(0f) }
            val closeAt = with(LocalDensity.current) { 96.dp.toPx() }
            Column(
                Modifier.fillMaxWidth().fillMaxHeight(RESEARCH_SHEET_HEIGHT)
                    .graphicsLayer { translationY = drag.value }
                    .clip(RhyShapes.sheet)
                    .background(if (p.dark) p.raised else p.page)
                    .paperGrain(p, vignette = false)
                    .navigationBarsPadding()
                    // A tap on the paper between rows stays on the sheet, never reaching the shade under it.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics { paneTitle = "Research" }
                    .testTag("research-sheet"),
            ) {
                // The handle: drag it down to put the sheet away (Close and the shade do the same).
                Box(
                    Modifier.fillMaxWidth().height(28.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = { scope.launch { if (drag.value > closeAt) onClose() else drag.animateTo(0f, RhyMotion.settle()) } },
                                onDragCancel = { scope.launch { drag.animateTo(0f, RhyMotion.settle()) } },
                            ) { c, dy -> c.consume(); scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) } }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(width = 36.dp, height = 4.dp).background(Brush.horizontalGradient(listOf(p.gilt.copy(alpha = 0.5f), p.gilt, p.gilt.copy(alpha = 0.5f))), RhyShapes.pill))
                }
                ResearchPanel(shelf, chosen, onChoose, onOpen, onClose, onWikiLink)
            }
        }
    }
}

/** How much of the window the phone's research sheet takes. */
private const val RESEARCH_SHEET_HEIGHT = 0.88f

/**
 * The pane's contents: "Research" and Close, the research notes as rows (the one shown carries a
 * short accent mark, as the outline marks the section you are in), and under them the chosen note
 * in the reading view with Open to go to it.
 */
@Composable
private fun ResearchPanel(
    shelf: ResearchShelf,
    chosen: String?,
    onChoose: (String) -> Unit,
    onOpen: (String) -> Unit,
    onClose: () -> Unit,
    onWikiLink: (String) -> Unit,
) {
    val p = Rhy.palette
    val s = Rhy.spacing
    val shown = shelf.notes.firstOrNull { it.id == chosen } ?: shelf.notes.firstOrNull()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val listMax = maxHeight * 0.38f
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = s.lg, end = s.xs, top = s.xs), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Research", style = Rhy.type.display.copy(fontSize = 24.sp), color = p.ink,
                    modifier = Modifier.weight(1f).padding(vertical = s.xs).semantics { heading() },
                )
                IconButton(onClick = onClose, modifier = Modifier.testTag("research-close")) { Icon(RhyIcons.Close, contentDescription = "Close research") }
            }
            Column(Modifier.fillMaxWidth().heightIn(max = listMax).verticalScroll(rememberScrollState()).padding(bottom = s.sm)) {
                if (shelf.notes.isEmpty()) {
                    Text("No research notes yet. Notes in the manuscript's Research folder show here, beside your draft.", style = Rhy.type.caption, color = p.inkSoft, modifier = Modifier.padding(horizontal = s.lg, vertical = s.md))
                }
                shelf.notes.forEach { n -> ResearchRow(n, n.id == shown?.id) { onChoose(n.id) } }
            }
            RhyRule(Modifier.padding(horizontal = s.lg))
            if (shown != null) key(shown.id) { ResearchReading(shelf, shown, onOpen, onWikiLink, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun ResearchRow(note: ResearchNote, chosen: Boolean, onClick: () -> Unit) {
    val p = Rhy.palette
    val s = Rhy.spacing
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = "Show", onClick = onClick)
            .semantics { selected = chosen }
            .testTag("research-row-${note.id}")
            .padding(start = s.lg, end = s.md, top = s.xs, bottom = s.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 3.dp, height = 18.dp).background(if (chosen) p.accent else Color.Transparent, RhyShapes.pill))
        Text(
            note.title.ifBlank { "Untitled" },
            style = Rhy.type.reading.copy(fontSize = 16.sp, lineHeight = 22.sp),
            color = if (chosen) p.ink else p.inkSoft,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = s.sm),
        )
        if (note.locked) Icon(RhyIcons.Lock, contentDescription = "Locked", tint = p.inkSoft, modifier = Modifier.padding(start = s.sm).size(16.dp))
    }
}

/** The chosen research note in the reading view, scrolling on its own; read again when the note changes. */
@Composable
private fun ResearchReading(shelf: ResearchShelf, note: ResearchNote, onOpen: (String) -> Unit, onWikiLink: (String) -> Unit, modifier: Modifier) {
    val p = Rhy.palette
    val s = Rhy.spacing
    val body by produceState<String?>(null, note.id, note.updatedAt, note.locked) { value = if (note.locked) null else shelf.load(note.id) }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = s.lg).testTag("research-reading")) {
        Row(Modifier.fillMaxWidth().padding(top = s.md), verticalAlignment = Alignment.Top) {
            Text(
                note.title.ifBlank { "Untitled" }, style = Rhy.type.display.copy(fontSize = 22.sp, lineHeight = 28.sp), color = p.ink,
                modifier = Modifier.weight(1f).padding(top = s.xs, bottom = s.sm).semantics { heading() }.testTag("research-title"),
            )
            RhyTextButton(onClick = { onOpen(note.id) }, modifier = Modifier.testTag("research-open")) {
                Text("Open")
            }
        }
        val text = body
        when {
            note.locked -> Quiet("This note is locked. Open it to unlock it.")
            text == null -> Spacer(Modifier.height(48.dp))
            text.isBlank() -> Quiet("Nothing written yet.")
            // The pane's own margin is the room an opening quote may hang into.
            else -> androidx.compose.runtime.CompositionLocalProvider(LocalReadingMargin provides s.lg) {
                // Read only here: ticking a box is done in the note itself (Open).
                MarkdownView(md = text, onWikiLink = onWikiLink, onToggleTask = {}, title = note.title)
            }
        }
        Spacer(Modifier.height(s.xxl))
    }
}

@Composable
private fun Quiet(text: String) {
    Text(text, style = Rhy.type.reading.copy(fontSize = 16.sp, fontStyle = FontStyle.Italic), color = Rhy.palette.inkSoft, modifier = Modifier.padding(vertical = Rhy.spacing.sm))
}
