package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyChip
import com.daffyderp.rhylotic.core.designsystem.RhyShapes
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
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
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = s.gutter, vertical = s.md).testTag("table-editor")) {
        Text(if (isNew) "New table" else "Table", style = Rhy.type.display.copy(fontSize = 26.sp), color = pal.ink, modifier = Modifier.semantics { heading() })
        Text("Tap a cell to type in it. The buttons act on the row and column of the cell you are in.", style = Rhy.type.caption, color = pal.inkSoft, modifier = Modifier.padding(top = s.xxs, bottom = s.md))
        // The grid, in a book's style: small caps over a rule for the header, rows separated by space.
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            table.rows.forEachIndexed { r, cells ->
                Row {
                    cells.forEachIndexed { c, v ->
                        val here = r == row && c == col
                        BasicTextField(
                            value = v.replace("\\|", "|"), onValueChange = { table = table.set(r, c, it) }, singleLine = true,
                            textStyle = (if (r == 0) Rhy.type.meta.copy(fontWeight = FontWeight.SemiBold) else Rhy.type.reading.copy(fontSize = 16.sp)).copy(
                                color = pal.ink,
                                textAlign = when (table.aligns[c]) { Align.Right -> TextAlign.End; Align.Center -> TextAlign.Center; else -> TextAlign.Start },
                            ),
                            cursorBrush = SolidColor(pal.accent),
                            modifier = Modifier.width(132.dp).heightIn(min = 48.dp).padding(2.dp)
                                .background(if (here) pal.accentWash else if (r == 0) pal.sunken else pal.raised, RhyShapes.small)
                                .border(if (here) 1.5.dp else 0.dp, if (here) pal.accent else pal.raised, RhyShapes.small)
                                .padding(horizontal = s.sm, vertical = s.sm)
                                .onFocusChanged { if (it.isFocused) { row = r; col = c } }
                                .semantics { contentDescription = if (r == 0) "Header, column ${c + 1}" else "Row $r, column ${c + 1}" }
                                .testTag("cell-$r-$c"),
                        )
                    }
                }
            }
        }
        val label = if (row == 0) "header" else "row $row"
        Text("Row".uppercase(), style = Rhy.type.overline, color = pal.inkSoft, modifier = Modifier.padding(top = s.lg))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
            RhyChip(false, { table = table.addRow(after = row); row += 1 }, label = { Text("Add row below") })
            RhyChip(false, { if (row > 1) { table = table.moveRow(row, row - 1); row -= 1 } }, enabled = row > 1, label = { Text("Move up") })
            RhyChip(false, { if (row in 1 until table.rows.lastIndex) { table = table.moveRow(row, row + 1); row += 1 } }, enabled = row in 1 until table.rows.lastIndex, label = { Text("Move down") })
            RhyChip(false, { table = table.removeRow(row); row = row.coerceAtMost(table.rows.lastIndex) }, enabled = row > 0 && table.rows.size > 2, label = { Text("Delete $label") })
        }
        Text("Column ${col + 1}".uppercase(), style = Rhy.type.overline, color = pal.inkSoft, modifier = Modifier.padding(top = s.md))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
            RhyChip(false, { table = table.addColumn(after = col); col += 1 }, label = { Text("Add column right") })
            RhyChip(false, { if (col > 0) { table = table.moveColumn(col, col - 1); col -= 1 } }, enabled = col > 0, label = { Text("Move left") })
            RhyChip(false, { if (col < table.columns - 1) { table = table.moveColumn(col, col + 1); col += 1 } }, enabled = col < table.columns - 1, label = { Text("Move right") })
            RhyChip(false, { table = table.removeColumn(col); col = col.coerceAtMost(table.columns - 1) }, enabled = table.columns > 1, label = { Text("Delete column") })
        }
        FlowRow(Modifier.padding(top = s.xs), horizontalArrangement = Arrangement.spacedBy(s.sm), verticalArrangement = Arrangement.spacedBy(s.xs)) {
            for ((a, name) in listOf(Align.Left to "Align left", Align.Center to "Centre", Align.Right to "Align right")) {
                val on = table.aligns[col] == a || (a == Align.Left && table.aligns[col] == Align.None)
                RhyChip(on, { table = table.align(col, a) }, label = { Text(name) })
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = s.lg), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            RhyTextButton(onClick = onCancel, contentColor = pal.ink) { Text("Cancel") }
            RhyButton(onClick = { onDone(table) }, modifier = Modifier.padding(start = s.sm)) { Text(if (isNew) "Insert table" else "Done") }
        }
    }
}
