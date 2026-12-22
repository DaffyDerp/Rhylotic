package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyButton
import com.daffyderp.rhylotic.core.designsystem.RhyTextButton
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.Sketch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The sketch sheet: a page of drawing paper over the note (in the same window, as the table editor
 * is, so the note's editor and its undo history stay alive under it). Pen, pencil, highlighter and
 * eraser; five inks; a stylus draws heavier as it presses (a finger draws at an even weight); Undo
 * and Redo walk the strokes. Done hands back the strokes and the picture (a PNG on the paper's
 * colour, so it reads the same in every theme and in any other app).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SketchEditor(initial: Sketch?, onDone: (Sketch, ByteArray) -> Unit, onCancel: () -> Unit) {
    val pal = Rhy.palette
    val s = Rhy.spacing
    val strokes = remember { mutableStateListOf<Sketch.Stroke>().apply { initial?.let { addAll(it.strokes) } } }
    val undone = remember { mutableStateListOf<Sketch.Stroke>() }
    var tool by remember { mutableStateOf(Sketch.Tool.PEN) }
    var ink by remember { mutableStateOf(SketchInks.first().second) }
    var live by remember { mutableStateOf<Sketch.Stroke?>(null) }
    var canvasPx by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Drawing needs the whole page: the keyboard was left up over the canvas and Done.
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    androidx.compose.runtime.LaunchedEffect(Unit) { keyboard?.hide() }
    // The strokes are kept in the page units they were drawn in; on a canvas of another size they scale.
    val unitScale = if (initial != null && canvasPx.width > 0) canvasPx.width / initial.width else 1f

    Column(Modifier.fillMaxSize().background(pal.page).verticalScroll(rememberScrollState()).padding(vertical = s.md).testTag("sketch-editor")) {
        val side = Modifier.padding(horizontal = s.gutter)
        Row(side.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(if (initial == null) "New sketch" else "Sketch", style = Rhy.type.display.copy(fontSize = 26.sp), color = pal.ink, modifier = Modifier.weight(1f).semantics { heading() })
        }
        Text("Draw with a finger or a stylus; a stylus draws heavier as you press.", style = Rhy.type.caption, color = pal.inkSoft, modifier = side.padding(top = s.xxs, bottom = s.sm))
        // Tools, then Undo and Redo: the row scrolls rather than squeeze at large text.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = s.gutter - 6.dp).testTag("sketch-tools"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (t in Sketch.Tool.entries) {
                val on = tool == t
                IconButton(onClick = { tool = t }, modifier = Modifier.semantics { selected = on }) {
                    Box(Modifier.size(40.dp).background(if (on) pal.accentWash else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(t.icon(), contentDescription = t.label, tint = if (on) pal.accentDeep else pal.ink)
                    }
                }
            }
            Box(Modifier.padding(horizontal = 6.dp).width(1.dp).height(22.dp).background(pal.inkFaint.copy(alpha = 0.45f))) // faint-ok: a hairline between groups
            IconButton(onClick = { strokes.removeLastOrNull()?.let { undone += it } }, enabled = strokes.isNotEmpty()) { Icon(RhyIcons.Undo, contentDescription = "Undo stroke") }
            IconButton(onClick = { undone.removeLastOrNull()?.let { strokes += it } }, enabled = undone.isNotEmpty()) { Icon(RhyIcons.Redo, contentDescription = "Redo stroke") }
        }
        // The inks: a swatch each (the eraser takes none).
        FlowRow(side.fillMaxWidth().testTag("sketch-inks"), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for ((name, c) in SketchInks) {
                val on = ink == c && tool != Sketch.Tool.ERASER
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button) { ink = c; if (tool == Sketch.Tool.ERASER) tool = Sketch.Tool.PEN }
                        .semantics { contentDescription = "$name ink"; selected = on },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(if (on) 30.dp else 26.dp).background(Color(c), CircleShape)
                            .border(if (on) 2.dp else 1.dp, if (on) pal.accent else pal.inkFaint.copy(alpha = 0.5f), CircleShape), // faint-ok: a swatch's edge
                    )
                }
            }
        }
        // The paper: the same in every theme (it is a picture once done).
        BoxWithConstraints(side.fillMaxWidth().padding(top = s.sm)) {
            val ratio = initial?.let { it.width / it.height } ?: SKETCH_RATIO
            Box(
                Modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(14.dp)).background(Color(SKETCH_PAPER))
                    .border(1.dp, pal.inkFaint.copy(alpha = 0.35f), RoundedCornerShape(14.dp)) // faint-ok: the paper's edge
                    .onSizeChanged { canvasPx = it }
                    .pointerInput(tool, ink) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val stylus = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                            fun pressure(p: Float) = if (stylus) p.coerceIn(0.05f, 1f) else 1f
                            val useTool = if (down.type == PointerType.Eraser) Sketch.Tool.ERASER else tool
                            val scale = if (unitScale > 0f) unitScale else 1f
                            val points = mutableListOf(Sketch.Point(down.position.x / scale, down.position.y / scale, pressure(down.pressure)))
                            live = Sketch.Stroke(useTool, ink, useTool.baseWidth(), points.toList())
                            down.consume()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                points += Sketch.Point(ch.position.x / scale, ch.position.y / scale, pressure(ch.pressure))
                                live = Sketch.Stroke(useTool, ink, useTool.baseWidth(), points.toList())
                                ch.consume()
                            }
                            live?.let { strokes += it; undone.clear() }
                            live = null
                        }
                    }
                    .semantics { contentDescription = "Drawing paper, ${strokes.size} strokes" }
                    .testTag("sketch-canvas"),
            ) {
                Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                    val sc = if (unitScale > 0f) unitScale else 1f
                    for (st in strokes) drawStroke(st, sc)
                    live?.let { drawStroke(it, sc) }
                }
            }
        }
        Row(side.fillMaxWidth().padding(top = s.md), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            RhyTextButton(onClick = onCancel, contentColor = pal.ink) { Text("Cancel") }
            Spacer(Modifier.width(8.dp))
            RhyButton(
                onClick = {
                    if (saving || canvasPx.width <= 0) return@RhyButton
                    saving = true
                    val sc = if (unitScale > 0f) unitScale else 1f
                    val sketch = Sketch(canvasPx.width / sc, canvasPx.height / sc, strokes.toList())
                    scope.launch {
                        val png = withContext(Dispatchers.Default) { renderSketchPng(sketch, canvasPx.width, canvasPx.height) }
                        onDone(sketch, png)
                    }
                },
                enabled = strokes.isNotEmpty() && !saving,
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(if (saving) "Saving…" else "Done") }
        }
    }
}

/** The paper a sketch is drawn on (and its picture's ground): Paper's raised card. */
internal const val SKETCH_PAPER = 0xFFFFFCF5.toInt()
/** A new sketch's page is 4 : 3. */
internal const val SKETCH_RATIO = 4f / 3f

/** The inks offered: Paper's ink, oxblood, a fountain-pen blue, forest and gilt. */
internal val SketchInks = listOf(
    "Black" to 0xFF1D1A15.toInt(), "Oxblood" to 0xFF7B2C30.toInt(), "Blue" to 0xFF2F5BA8.toInt(),
    "Green" to 0xFF2F5040.toInt(), "Gold" to 0xFFC9962E.toInt(),
)

private fun Sketch.Tool.icon() = when (this) {
    Sketch.Tool.PEN -> RhyIcons.Pen
    Sketch.Tool.PENCIL -> RhyIcons.Pencil
    Sketch.Tool.HIGHLIGHTER -> RhyIcons.Highlighter
    Sketch.Tool.ERASER -> RhyIcons.Eraser
}

/** Each tool's width in page units (a pen's at full pressure). */
internal fun Sketch.Tool.baseWidth(): Float = when (this) {
    Sketch.Tool.PEN -> 6f
    Sketch.Tool.PENCIL -> 3.5f
    Sketch.Tool.HIGHLIGHTER -> 26f
    Sketch.Tool.ERASER -> 30f
}

/** How the tool's ink lies: alpha, and how far pressure thins it (a pen 0.35–1 of its width, a pencil 0.6–1). */
private fun Sketch.Tool.alpha() = when (this) { Sketch.Tool.PENCIL -> 0.82f; Sketch.Tool.HIGHLIGHTER -> 0.38f; else -> 1f }
private fun Sketch.Tool.pressureFloor() = when (this) { Sketch.Tool.PEN -> 0.35f; Sketch.Tool.PENCIL -> 0.6f; else -> 1f }
internal fun Sketch.Stroke.widthAt(p: Sketch.Point): Float = width * (tool.pressureFloor() + (1f - tool.pressureFloor()) * p.pressure)

private fun DrawScope.drawStroke(st: Sketch.Stroke, scale: Float) {
    val color = if (st.tool == Sketch.Tool.ERASER) Color.Black else Color(st.color).copy(alpha = st.tool.alpha())
    val blend = if (st.tool == Sketch.Tool.ERASER) BlendMode.Clear else BlendMode.SrcOver
    val cap = if (st.tool == Sketch.Tool.HIGHLIGHTER) StrokeCap.Square else StrokeCap.Round
    val pts = st.points
    if (pts.size == 1) {
        drawCircle(color, st.widthAt(pts[0]) * scale / 2f, Offset(pts[0].x * scale, pts[0].y * scale), blendMode = blend)
        return
    }
    if (st.tool == Sketch.Tool.HIGHLIGHTER) {
        // One path, so overlapping segments don't darken each other.
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(pts[0].x * scale, pts[0].y * scale)
            for (i in 1 until pts.size) lineTo(pts[i].x * scale, pts[i].y * scale)
        }
        drawPath(path, color, style = androidx.compose.ui.graphics.drawscope.Stroke(width = st.width * scale, cap = cap, join = androidx.compose.ui.graphics.StrokeJoin.Round), blendMode = blend)
        return
    }
    for (i in 1 until pts.size) {
        val a = pts[i - 1]; val b = pts[i]
        drawLine(color, Offset(a.x * scale, a.y * scale), Offset(b.x * scale, b.y * scale), strokeWidth = (st.widthAt(a) + st.widthAt(b)) / 2f * scale, cap = cap, blendMode = blend)
    }
}

/** The sketch as a PNG of [w] × [h] pixels on its paper, drawn as the canvas draws it. */
internal fun renderSketchPng(sketch: Sketch, w: Int, h: Int): ByteArray {
    val bmp = android.graphics.Bitmap.createBitmap(w.coerceAtLeast(1), h.coerceAtLeast(1), android.graphics.Bitmap.Config.ARGB_8888)
    val ink = android.graphics.Bitmap.createBitmap(bmp.width, bmp.height, android.graphics.Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(ink)
    val scale = w / sketch.width
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeJoin = android.graphics.Paint.Join.ROUND }
    for (st in sketch.strokes) {
        val erase = st.tool == Sketch.Tool.ERASER
        paint.xfermode = if (erase) android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) else null
        paint.color = st.color
        paint.alpha = (st.tool.alpha() * 255).toInt()
        paint.strokeCap = if (st.tool == Sketch.Tool.HIGHLIGHTER) android.graphics.Paint.Cap.SQUARE else android.graphics.Paint.Cap.ROUND
        val pts = st.points
        if (pts.size == 1) {
            paint.style = android.graphics.Paint.Style.FILL
            c.drawCircle(pts[0].x * scale, pts[0].y * scale, st.widthAt(pts[0]) * scale / 2f, paint)
            paint.style = android.graphics.Paint.Style.STROKE
            continue
        }
        if (st.tool == Sketch.Tool.HIGHLIGHTER) {
            val path = android.graphics.Path().apply { moveTo(pts[0].x * scale, pts[0].y * scale); for (i in 1 until pts.size) lineTo(pts[i].x * scale, pts[i].y * scale) }
            paint.strokeWidth = st.width * scale
            c.drawPath(path, paint)
            continue
        }
        for (i in 1 until pts.size) {
            val a = pts[i - 1]; val b = pts[i]
            paint.strokeWidth = (st.widthAt(a) + st.widthAt(b)) / 2f * scale
            c.drawLine(a.x * scale, a.y * scale, b.x * scale, b.y * scale, paint)
        }
    }
    android.graphics.Canvas(bmp).apply { drawColor(SKETCH_PAPER); drawBitmap(ink, 0f, 0f, null) }
    ink.recycle()
    val out = java.io.ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
    bmp.recycle()
    return out.toByteArray()
}
