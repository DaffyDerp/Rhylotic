package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.MarkdownTable
import com.daffyderp.rhylotic.core.model.MarkdownTable.Align

/**
 * A Markdown table edited as a grid: type in the cells, add, move or remove rows and columns, set a
 * column's alignment. It takes the page while open (in the same window as the note) and writes the
 * table back, padded so the source reads as a table too, as one change that Undo takes back.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TableEditor(initial: MarkdownTable, isNew: Boolean, onDone: (MarkdownTable) -> Unit, onCancel: () -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    var table by remember { mutableStateOf(initial) }
    var row by remember { mutableStateOf(0) }
    var col by remember { mutableStateOf(0) }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val headerStyle = Rhy.type.meta.copy(fontWeight = FontWeight.SemiBold)
    val cellStyle = Rhy.type.reading.copy(fontSize = 16.sp)
    // Each column as wide as its longest cell (header included), never narrower than a short word
    // and never wider than most of a phone; a longer cell wraps onto more lines within that, its
    // field growing taller, so no cell's words are hidden. Cells are measured once per text (a
    // keystroke measures the one cell it changed), and while you type in a column it may widen but
    // never narrows under you; it settles when you leave it.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val cellWidths = remember(headerStyle, cellStyle, density) {
        CellWidths { text, header -> measurer.measure(text.ifEmpty { " " }, if (header) headerStyle else cellStyle, softWrap = false, maxLines = 1).size.width }
    }
    var focused by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val hold = remember { ColumnHold() }
    val pad = with(density) { (CELL_PAD * 2 + CELL_GAP * 2 + 2.dp).toPx() }
    val fresh = (0 until table.columns).map { c ->
        with(density) { (cellWidths.widest(table.rows, c) + pad).toDp() }.coerceIn(CELL_MIN_WIDTH, CELL_MAX_WIDTH)
    }
    val widths = hold.apply(fresh, focused?.second, table.columns)
    // Header cells are lifted wells: sunken on Paper, a step brighter than the cells on the dark
    // themes (Lamplight's sunken is nearly black and read as holes in the page).
    val headerFill = if (pal.dark) lerp(pal.raised, pal.ink, 0.07f) else pal.sunken
    Column(Modifier.fillMaxWidth().background(pal.page).verticalScroll(rememberScrollState()).padding(vertical = s.md).testTag("table-editor")) {
        val side = Modifier.padding(horizontal = s.gutter)
        Text(if (isNew) "New table" else "Table", style = Rhy.type.display.copy(fontSize = 26.sp), color = pal.ink, modifier = side.semantics { heading() })
        Text("Tap a cell to type in it. The buttons act on the row and column of the cell you are in.", style = Rhy.type.caption, color = pal.inkSoft, modifier = side.padding(top = s.xxs, bottom = s.md))
        // The grid scrolls sideways across the whole width, with the gutter as its margin at both
        // ends; while more columns lie past the edge, that edge fades (as a collection's table does).
        val scroll = rememberScrollState()
        Box(Modifier.fillMaxWidth()) {
            Column(Modifier.horizontalScroll(scroll).padding(horizontal = s.gutter - CELL_GAP).testTag("table-grid")) {
                table.rows.forEachIndexed { r, cells ->
                    // A row is as tall as its tallest cell, so the wells line up as a grid.
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        cells.forEachIndexed { c, v ->
                            val here = r == row && c == col
                            BasicTextField(
                                // A cell is one line of Markdown: a line break typed or pasted becomes a space.
                                value = v.replace("\\|", "|"), onValueChange = { table = table.set(r, c, it.replace(Regex("[\r\n]+"), " ")) },
                                singleLine = false,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Next) }),
                                textStyle = (if (r == 0) headerStyle else cellStyle).copy(
                                    color = pal.ink,
                                    textAlign = when (table.aligns[c]) { Align.Right -> TextAlign.End; Align.Center -> TextAlign.Center; else -> TextAlign.Start },
                                ),
                                cursorBrush = SolidColor(pal.accent),
                                modifier = Modifier.width(widths[c]).fillMaxHeight().heightIn(min = 48.dp).padding(CELL_GAP)
                                    .background(if (here) pal.accentWash else if (r == 0) headerFill else pal.raised, RhyShapes.small)
                                    .border(if (here) 1.5.dp else 0.dp, if (here) pal.accent else pal.raised, RhyShapes.small)
                                    .padding(horizontal = CELL_PAD, vertical = s.sm)
                                    .onFocusChanged { if (it.isFocused) { row = r; col = c; focused = r to c } else if (focused == r to c) focused = null }
                                    .semantics { contentDescription = if (r == 0) "Header, column ${c + 1}" else "Row $r, column ${c + 1}" }
                                    .testTag("cell-$r-$c"),
                            )
                        }
                    }
                }
            }
            if (scroll.canScrollForward) Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.width(MoreEdgeWidth).fillMaxHeight().drawBehind { drawRect(moreEdgeBrush(pal.page, 0f, size.width)) }.testTag("table-more-edge"))
            }
        }
        // Each section is named by what it acts on: the row by its first cell, the column by its header.
        fun named(text: String, fallback: String) = text.replace("\\|", "|").trim().ifEmpty { fallback }.uppercase()
        val rowName = if (row == 0) "HEADER ROW" else named(table.rows[row][0], "Row $row")
        val colName = named(table.rows[0][col], "Column ${col + 1}")
        Text(rowName, style = Rhy.type.overline, color = pal.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = side.padding(top = s.lg).testTag("table-row-name"))
        // What can't apply here isn't shown (the header never moves or goes); a move that can only go
        // one way keeps both arrows together in one control, so nothing is left alone on a line.
        FlowRow(side, horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
            RhyChip(false, { table = table.addRow(after = row); row += 1 }, label = { Text("Add row below", maxLines = 1, softWrap = false) })
            if (row > 0 && table.rows.size > 2) {
                MovePair(
                    RhyIcons.ChevronUp, RhyIcons.ChevronDown, "Move row up", "Move row down",
                    canBack = row > 1, canForward = row < table.rows.lastIndex,
                    onBack = { table = table.moveRow(row, row - 1); row -= 1 },
                    onForward = { table = table.moveRow(row, row + 1); row += 1 },
                )
                RhyChip(false, { table = table.removeRow(row); row = row.coerceAtMost(table.rows.lastIndex) }, label = { Text("Delete row", maxLines = 1, softWrap = false) })
            }
        }
        Text(colName, style = Rhy.type.overline, color = pal.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = side.padding(top = s.md).testTag("table-column-name"))
        FlowRow(side, horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
            RhyChip(false, { hold.reset(); table = table.addColumn(after = col); col += 1 }, label = { Text("Add column right", maxLines = 1, softWrap = false) })
            if (table.columns > 1) {
                MovePair(
                    RhyIcons.ChevronLeft, RhyIcons.ChevronRight, "Move column left", "Move column right",
                    canBack = col > 0, canForward = col < table.columns - 1,
                    onBack = { hold.reset(); table = table.moveColumn(col, col - 1); col -= 1 },
                    onForward = { hold.reset(); table = table.moveColumn(col, col + 1); col += 1 },
                )
                RhyChip(false, { hold.reset(); table = table.removeColumn(col); col = col.coerceAtMost(table.columns - 1) }, label = { Text("Delete column", maxLines = 1, softWrap = false) })
            }
        }
        FlowRow(side.padding(top = s.xs), horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
            for ((a, name) in listOf(Align.Left to "Align left", Align.Center to "Centre", Align.Right to "Align right")) {
                val on = table.aligns[col] == a || (a == Align.Left && table.aligns[col] == Align.None)
                RhyChip(on, { table = table.align(col, a) }, label = { Text(name, maxLines = 1, softWrap = false) })
            }
        }
        Row(side.fillMaxWidth().padding(top = s.lg), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            RhyTextButton(onClick = onCancel, contentColor = pal.ink) { Text("Cancel") }
            RhyButton(onClick = { onDone(table) }, modifier = Modifier.padding(start = s.sm)) { Text(if (isNew) "Insert table" else "Done") }
        }
    }
}

/**
 * Moving a row or column: both arrows in one chip-shaped well, so they read as one control. An
 * arrow with nowhere to go is drawn in the faint ink (3:1), not washed out to nothing.
 */
@Composable
private fun MovePair(
    back: ImageVector, forward: ImageVector, backLabel: String, forwardLabel: String,
    canBack: Boolean, canForward: Boolean, onBack: () -> Unit, onForward: () -> Unit,
) {
    val pal = Rhy.palette
    val colors = IconButtonDefaults.iconButtonColors(contentColor = pal.ink, disabledContentColor = pal.inkFaint)
    Row(
        Modifier.heightIn(min = 48.dp).drawBehind {
            val h = 36.dp.toPx()
            drawRoundRect(pal.sunken, topLeft = androidx.compose.ui.geometry.Offset(0f, (size.height - h) / 2), size = androidx.compose.ui.geometry.Size(size.width, h), cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2))
        }.testTag("move-pair"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, enabled = canBack, colors = colors) { Icon(back, contentDescription = backLabel) }
        IconButton(onClick = onForward, enabled = canForward, colors = colors) { Icon(forward, contentDescription = forwardLabel) }
    }
}

/** A cell's inner padding, the space between cells, and the narrowest and widest a column is drawn. */
private val CELL_PAD = 8.dp
private val CELL_GAP = 2.dp
private val CELL_MIN_WIDTH = 88.dp
private val CELL_MAX_WIDTH = 300.dp

/**
 * Cell widths for the table editor, each text measured once: typing in a cell measures only its new
 * text, and the column's width is the widest of the remembered widths.
 */
internal class CellWidths(private val measure: (text: String, header: Boolean) -> Int) {
    private val known = HashMap<Pair<String, Boolean>, Int>()
    /** How many texts have been measured (for tests). */
    var measured = 0
        private set

    fun width(text: String, header: Boolean): Int = known.getOrPut(text to header) { measured++; measure(text, header) }

    /** The widest cell of column [c] in px, header included. */
    fun widest(rows: List<List<String>>, c: Int): Int =
        rows.withIndex().maxOf { (r, cells) -> width(cells.getOrElse(c) { "" }.replace("\\|", "|"), r == 0) }
}

/**
 * Keeps the column being typed in from narrowing under the cursor: while a cell of a column has
 * focus, the column is drawn at the widest it has been since; it settles when focus leaves it.
 */
internal class ColumnHold {
    private var col = -1
    private var columns = -1
    private var held: Dp? = null

    /** The widths to draw: [fresh], but the column [focusedCol] (if any) never narrower than it has been while focused. */
    fun apply(fresh: List<Dp>, focusedCol: Int?, columnCount: Int): List<Dp> {
        if (focusedCol == null || focusedCol != col || columnCount != columns) { col = focusedCol ?: -1; columns = columnCount; held = null }
        val out = fresh.mapIndexed { c, w -> if (c == col) maxOf(w, held ?: w) else w }
        if (col in out.indices) held = out[col]
        return out
    }

    /** The columns moved or changed in number: what was held belongs to another column now. */
    fun reset() { col = -1; held = null }
}
