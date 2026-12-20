package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.model.Fuzzy

/** A command the palette offers after `>`. */
class PaletteCommand(val label: String, val icon: ImageVector, val keys: String? = null, val run: () -> Unit)

/**
 * The quick switcher (Ctrl+P): type a few letters of a note's title to go there, newest first when
 * the field is empty; a title that doesn't exist yet can be created from here. Typing `>` turns it
 * into the command palette. Arrow keys move, Enter opens, Esc closes. It is drawn in the app's own
 * window, over the page, so typing never fights the note's editor for focus.
 */
@Composable
fun QuickSwitcher(
    notes: List<Pair<String, String>>,
    commands: List<PaletteCommand>,
    onOpenNote: (String) -> Unit,
    onCreateNote: (String) -> Unit,
    onDismiss: () -> Unit,
    initialQuery: String = "",
    /** What the empty field says, and what TalkBack calls it (picking a note for split view says so). */
    prompt: String = "Go to a note, or > for a command",
    fieldLabel: String = "Go to a note",
) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    var query by remember { mutableStateOf(initialQuery) }
    var at by remember { mutableIntStateOf(0) }
    val commanding = query.startsWith(">")
    val q = if (commanding) query.drop(1).trim() else query.trim()
    data class Row_(val label: String, val positions: List<Int>, val icon: ImageVector, val keys: String?, val go: () -> Unit)
    val rows: List<Row_> = remember(query, notes, commands) {
        if (commanding) Fuzzy.rank(q, commands) { it.label }.map { (c, m) -> Row_(c.label, m.positions, c.icon, c.keys) { c.run() } }
        else {
            val ranked = Fuzzy.rank(q, notes) { it.second.ifBlank { "Untitled" } }.take(40)
                .map { (n, m) -> Row_(n.second.ifBlank { "Untitled" }, m.positions, RhyIcons.Note, null) { onOpenNote(n.first) } }
            val exact = q.isNotEmpty() && notes.any { it.second.equals(q, ignoreCase = true) }
            if (q.isNotEmpty() && !exact) ranked + Row_("Create “$q”", emptyList(), RhyIcons.Add, null) { onCreateNote(q) } else ranked
        }
    }
    val pick = at.coerceIn(0, (rows.size - 1).coerceAtLeast(0))
    val stacked = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.3f
    val list = rememberLazyListState()
    LaunchedEffect(pick) { if (rows.isNotEmpty()) list.animateScrollToItem(pick) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun choose(i: Int) { rows.getOrNull(i)?.let { onDismiss(); it.go() } }

    // A scrim that closes it, and the slip itself near the top, where the eye already is.
    Box(
        Modifier.fillMaxSize().background(if (pal.dark) Color.Black.copy(alpha = 0.55f) else pal.shadow.copy(alpha = 0.32f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClickLabel = "Close the quick switcher", onClick = onDismiss)
            .testTag("quick-switcher"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.statusBarsPadding().padding(top = s.xl, start = s.md, end = s.md).widthIn(max = 560.dp).fillMaxWidth()
                .raisedSurface(pal, RhyShapes.card)
                .clickable(remember { MutableInteractionSource() }, indication = null) { }
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionDown -> { at = (pick + 1).coerceAtMost(rows.lastIndex.coerceAtLeast(0)); true }
                        Key.DirectionUp -> { at = (pick - 1).coerceAtLeast(0); true }
                        Key.Enter, Key.NumPadEnter -> { choose(pick); true }
                        Key.Escape -> { onDismiss(); true }
                        else -> false
                    }
                },
        ) {
            Row(Modifier.fillMaxWidth().padding(start = s.lg, end = s.lg), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (commanding) RhyIcons.Settings else RhyIcons.Search, contentDescription = null, tint = pal.accent, modifier = Modifier.size(20.dp))
                BasicTextField(
                    query, { query = it; at = 0 }, singleLine = true,
                    textStyle = Rhy.type.reading.copy(fontSize = 18.sp, color = pal.ink),
                    cursorBrush = SolidColor(pal.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { choose(pick) }),
                    modifier = Modifier.weight(1f).padding(horizontal = s.sm).heightIn(min = 56.dp).focusRequester(focus)
                        .semantics { contentDescription = fieldLabel }.testTag("switcher-field"),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.heightIn(min = 56.dp)) {
                            // One line, ending in an ellipsis before it would wrap (as find's placeholder does), so the caret sits at its start.
                            if (query.isEmpty()) Text(
                                prompt, style = Rhy.type.caption.copy(fontSize = 17.sp), color = pal.inkSoft,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("switcher-placeholder"),
                            )
                            inner()
                        }
                    },
                )
                Text("Esc", style = Rhy.type.meta, color = pal.inkSoft)
            }
            com.daffyderp.rhylotic.core.designsystem.RhyRule()
            if (rows.isEmpty()) Text(
                if (commanding) "No command by that name." else "No notes yet.",
                style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(s.lg),
            )
            val nameStyle = Rhy.type.reading.copy(fontSize = 16.sp)
            val firstLineGuess = with(androidx.compose.ui.platform.LocalDensity.current) { nameStyle.lineHeight.toDp() }
            LazyColumn(Modifier.heightIn(max = 420.dp), state = list) {
                itemsIndexed(rows) { i, r ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .background(if (i == pick) pal.accentWash else Color.Transparent)
                            .clickable { choose(i) }
                            .padding(horizontal = s.lg, vertical = s.xs)
                            .semantics { selected = i == pick }
                            .testTag("switcher-row-$i"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // The icon is centred on the name's first line, so on a two-line row it stays
                        // beside the start of the name instead of floating between the lines.
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        var firstLine by remember { mutableStateOf(firstLineGuess) }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                            Box(Modifier.height(firstLine), contentAlignment = Alignment.Center) {
                                Icon(r.icon, contentDescription = null, tint = if (i == pick) pal.accent else pal.inkSoft, modifier = Modifier.size(18.dp).testTag("switcher-icon-$i"))
                            }
                            val label = @Composable { m: Modifier ->
                                Text(
                                    highlighted(r.label, r.positions, pal.accent), style = nameStyle, color = pal.ink,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = m.testTag("switcher-name-$i"),
                                    onTextLayout = { l -> with(density) { l.getLineBottom(0).toDp() }.let { if (it != firstLine) firstLine = it } },
                                )
                            }
                            // At large text a shortcut beside the name would squeeze it, so it goes under it.
                            if (stacked && r.keys != null) Column(Modifier.weight(1f).padding(start = s.md)) {
                                label(Modifier)
                                Text(r.keys, style = Rhy.type.meta, color = pal.inkSoft, maxLines = 1)
                            } else Row(Modifier.weight(1f)) {
                                label(Modifier.weight(1f).padding(start = s.md, end = s.sm).alignByBaseline())
                                r.keys?.let { Text(it, style = Rhy.type.meta, color = pal.inkSoft, maxLines = 1, modifier = Modifier.alignByBaseline()) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The letters the query matched, in the accent and a touch bolder. */
private fun highlighted(text: String, positions: List<Int>, accent: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    for (p in positions) if (p < text.length) addStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold), p, p + 1)
}
