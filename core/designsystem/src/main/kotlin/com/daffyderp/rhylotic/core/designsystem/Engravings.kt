package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Small engraved illustrations for empty and error states (DESIGN.md §6): outlines in ink, shading
 * by parallel hatching and stipple, over a soft watercolour wash. Each is drawn on a 120-unit
 * square, so they share one line weight at any size.
 */
enum class Engraving { OpenBook, Magnifier, Basket, Constellation, Seedling, Ledger, Lantern, Inkwell, Hourglass, Padlock }

@Composable
fun EngravingArt(kind: Engraving, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    Canvas(modifier.clearAndSetSemantics { }) {
        val k = size.minDimension / 120f
        withTransform({
            translate((size.width - 120f * k) / 2f, (size.height - 120f * k) / 2f)
            scale(k, k, pivot = Offset.Zero)
        }) {
            val pen = Pen(this, p, 1f / k)
            pen.wash(kind)
            when (kind) {
                Engraving.OpenBook -> pen.openBook()
                Engraving.Magnifier -> pen.magnifier()
                Engraving.Basket -> pen.basket()
                Engraving.Constellation -> pen.constellation()
                Engraving.Seedling -> pen.seedling()
                Engraving.Ledger -> pen.ledger()
                Engraving.Lantern -> pen.lantern()
                Engraving.Inkwell -> pen.inkwell()
                Engraving.Hourglass -> pen.hourglass()
                Engraving.Padlock -> pen.padlock()
            }
        }
    }
}

private class Pen(val d: DrawScope, val p: RhyPalette, val px: Float) {
    val ink = p.ink.copy(alpha = 0.88f)
    val shade = p.ink.copy(alpha = if (p.dark) 0.34f else 0.42f)
    val line get() = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val fine get() = Stroke(width = 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun outline(path: Path, w: Float = 1.6f, color: Color = ink) =
        d.drawPath(path, color, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))

    /** Parallel hatching inside [region], at [angle] degrees, [gap] units apart. */
    fun hatch(region: Path, angle: Float = 45f, gap: Float = 3.2f, w: Float = 0.8f, color: Color = shade) {
        val b = region.getBounds()
        d.clipPath(region) {
            val a = Math.toRadians(angle.toDouble())
            val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
            val len = b.width + b.height
            val cx = b.center.x; val cy = b.center.y
            var t = -len
            while (t <= len) {
                val ox = cx - dy * t; val oy = cy + dx * t
                drawLine(color, Offset(ox - dx * len, oy - dy * len), Offset(ox + dx * len, oy + dy * len), strokeWidth = w, cap = StrokeCap.Round)
                t += gap
            }
        }
    }

    /** Stipple: dots scattered inside [region], denser toward [toward]. */
    fun stipple(region: Path, count: Int, seed: Int, toward: Offset? = null, color: Color = shade) {
        val b = region.getBounds()
        val rnd = Random(seed)
        d.clipPath(region) {
            repeat(count) {
                var x = b.left + rnd.nextFloat() * b.width
                var y = b.top + rnd.nextFloat() * b.height
                if (toward != null && rnd.nextFloat() < 0.55f) {
                    val f = rnd.nextFloat() * 0.6f
                    x += (toward.x - x) * f; y += (toward.y - y) * f
                }
                drawCircle(color, radius = 0.55f + rnd.nextFloat() * 0.35f, center = Offset(x, y))
            }
        }
    }

    /** A soft watercolour blot behind the drawing, with a darker pooled rim. */
    fun wash(kind: Engraving) {
        val c = when (kind) {
            Engraving.Seedling -> p.forestWash
            Engraving.Constellation, Engraving.Lantern, Engraving.Hourglass, Engraving.Padlock -> p.giltWash
            else -> p.accentWash
        }
        val blot = Path().apply {
            moveTo(22f, 66f)
            cubicTo(18f, 40f, 44f, 22f, 66f, 26f)
            cubicTo(92f, 30f, 106f, 50f, 100f, 74f)
            cubicTo(94f, 96f, 64f, 104f, 44f, 98f)
            cubicTo(30f, 94f, 24f, 82f, 22f, 66f)
            close()
        }
        d.drawPath(blot, Brush.radialGradient(listOf(c.copy(alpha = 0.55f), c.copy(alpha = 0.85f)), center = Offset(60f, 62f), radius = 46f))
        d.drawPath(blot, c.copy(alpha = 0.9f), style = Stroke(width = 1.4f))
    }

    fun ground(y: Float, x0: Float = 26f, x1: Float = 94f) {
        d.drawLine(shade, Offset(x0, y), Offset(x1, y), strokeWidth = 0.9f, cap = StrokeCap.Round)
        d.drawLine(shade, Offset(x0 + 10f, y + 3f), Offset(x1 - 12f, y + 3f), strokeWidth = 0.7f, cap = StrokeCap.Round)
    }

    // ---------------------------------------------------------------- subjects

    fun openBook() {
        ground(90f)
        val left = Path().apply { moveTo(60f, 46f); cubicTo(50f, 38f, 36f, 36f, 22f, 40f); lineTo(22f, 84f); cubicTo(36f, 80f, 50f, 82f, 60f, 88f); close() }
        val right = Path().apply { moveTo(60f, 46f); cubicTo(70f, 38f, 84f, 36f, 98f, 40f); lineTo(98f, 84f); cubicTo(84f, 80f, 70f, 82f, 60f, 88f); close() }
        d.drawPath(left, p.raised); d.drawPath(right, p.raised)
        hatch(Path().apply { moveTo(60f, 46f); cubicTo(56f, 43f, 52f, 41f, 48f, 40f); lineTo(48f, 83f); cubicTo(53f, 84f, 57f, 86f, 60f, 88f); close() }, angle = 80f, gap = 2.6f)
        outline(left); outline(right)
        for (i in 0..4) {
            val y = 50f + i * 6.5f
            d.drawLine(shade, Offset(28f, y), Offset(50f, y + 1.5f), strokeWidth = 0.8f)
            d.drawLine(shade, Offset(70f, y + 1.5f), Offset(92f - if (i == 4) 10f else 0f, y), strokeWidth = 0.8f)
        }
        // a ribbon marker
        val ribbon = Path().apply { moveTo(78f, 40f); lineTo(78f, 100f); lineTo(81f, 96f); lineTo(84f, 100f); lineTo(84f, 40f) }
        d.drawPath(ribbon, p.accent.copy(alpha = 0.85f))
    }

    fun magnifier() {
        val page = Path().apply { moveTo(30f, 28f); lineTo(76f, 28f); lineTo(86f, 38f); lineTo(86f, 92f); lineTo(30f, 92f); close() }
        d.drawPath(page, p.raised); outline(page, 1.3f)
        for (i in 0..6) d.drawLine(shade, Offset(38f, 44f + i * 7f), Offset(78f - (i % 3) * 6f, 44f + i * 7f), strokeWidth = 0.8f)
        val lens = Path().apply { addOval(Rect(Offset(64f, 62f), 17f)) }
        d.drawPath(lens, p.page.copy(alpha = 0.6f))
        hatch(Path().apply { addOval(Rect(Offset(64f, 62f), 17f)) }, angle = -35f, gap = 4f, w = 0.6f, color = shade.copy(alpha = 0.22f))
        outline(lens, 2.2f)
        d.drawArc(ink, 200f, 70f, false, Offset(52f, 50f), Size(24f, 24f), style = fine)
        d.drawLine(ink, Offset(76.5f, 74.5f), Offset(96f, 94f), strokeWidth = 5f, cap = StrokeCap.Round)
        d.drawLine(p.raised, Offset(79f, 77f), Offset(94f, 92f), strokeWidth = 1f, cap = StrokeCap.Round)
    }

    fun basket() {
        ground(94f)
        val body = Path().apply { moveTo(30f, 46f); lineTo(90f, 46f); lineTo(82f, 92f); lineTo(38f, 92f); close() }
        d.drawPath(body, p.raised)
        d.clipPath(body) {
            for (i in 0..10) {
                val x = 26f + i * 7f
                drawLine(shade, Offset(x, 44f), Offset(60f + (x - 60f) * 0.78f, 94f), strokeWidth = 0.9f)
            }
            for (j in 0..6) {
                val y = 52f + j * 6.5f
                for (i in 0..10) {
                    if ((i + j) % 2 == 0) drawLine(shade, Offset(26f + i * 7f, y), Offset(30f + i * 7f, y), strokeWidth = 2.2f, cap = StrokeCap.Round)
                }
            }
        }
        hatch(Path().apply { moveTo(78f, 46f); lineTo(90f, 46f); lineTo(82f, 92f); lineTo(74f, 92f); close() }, angle = 60f, gap = 2.4f)
        outline(body)
        d.drawRoundRect(ink, Offset(26f, 41f), Size(68f, 6f), androidx.compose.ui.geometry.CornerRadius(3f), style = line)
        // a crumpled page resting on the rim
        val page = Path().apply { moveTo(48f, 42f); cubicTo(46f, 32f, 54f, 26f, 62f, 30f); cubicTo(70f, 26f, 76f, 34f, 70f, 42f) }
        outline(page, 1.1f, shade)
    }

    fun constellation() {
        val stars = listOf(Offset(30f, 44f), Offset(48f, 32f), Offset(70f, 40f), Offset(88f, 30f), Offset(62f, 62f), Offset(40f, 74f), Offset(80f, 80f))
        val edges = listOf(0 to 1, 1 to 2, 2 to 3, 2 to 4, 4 to 5, 4 to 6, 0 to 5)
        for ((a, b) in edges) d.drawLine(ink.copy(alpha = 0.55f), stars[a], stars[b], strokeWidth = 0.8f, cap = StrokeCap.Round)
        val rnd = Random(7)
        stars.forEachIndexed { i, s ->
            val r = if (i == 4) 4.2f else 2.4f + rnd.nextFloat() * 1.2f
            d.drawCircle(p.gilt.copy(alpha = 0.25f), r * 3f, s)
            d.drawCircle(ink, r, s)
            for (k in 0..3) {
                val a = k * Math.PI / 2 + 0.4
                d.drawLine(ink.copy(alpha = 0.6f), Offset(s.x + (r + 1.5f) * cos(a).toFloat(), s.y + (r + 1.5f) * sin(a).toFloat()), Offset(s.x + (r + 4.5f) * cos(a).toFloat(), s.y + (r + 4.5f) * sin(a).toFloat()), strokeWidth = 0.6f)
            }
        }
        repeat(40) { d.drawCircle(shade, 0.5f, Offset(18f + rnd.nextFloat() * 84f, 20f + rnd.nextFloat() * 76f)) }
    }

    fun seedling() {
        ground(96f)
        val pot = Path().apply { moveTo(38f, 64f); lineTo(82f, 64f); lineTo(76f, 94f); lineTo(44f, 94f); close() }
        d.drawPath(pot, p.raised)
        hatch(Path().apply { moveTo(70f, 64f); lineTo(82f, 64f); lineTo(76f, 94f); lineTo(66f, 94f); close() }, angle = 70f, gap = 2.2f)
        stipple(pot, 60, 3, Offset(78f, 92f))
        outline(pot)
        d.drawRoundRect(ink, Offset(34f, 58f), Size(52f, 7f), androidx.compose.ui.geometry.CornerRadius(2f), style = line)
        d.drawLine(ink, Offset(60f, 58f), Offset(60f, 36f), strokeWidth = 1.8f, cap = StrokeCap.Round)
        val leafL = Path().apply { moveTo(60f, 46f); cubicTo(56f, 34f, 44f, 30f, 34f, 32f); cubicTo(36f, 44f, 48f, 50f, 60f, 46f); close() }
        val leafR = Path().apply { moveTo(60f, 38f); cubicTo(62f, 26f, 74f, 20f, 86f, 22f); cubicTo(84f, 34f, 72f, 42f, 60f, 38f); close() }
        d.drawPath(leafL, p.forest.copy(alpha = 0.25f)); d.drawPath(leafR, p.forest.copy(alpha = 0.25f))
        hatch(leafL, angle = 30f, gap = 2.6f, color = p.forest.copy(alpha = 0.6f))
        outline(leafL, 1.4f); outline(leafR, 1.4f)
        d.drawLine(ink.copy(alpha = 0.6f), Offset(58f, 45f), Offset(40f, 34f), strokeWidth = 0.7f)
        d.drawLine(ink.copy(alpha = 0.6f), Offset(62f, 37f), Offset(80f, 25f), strokeWidth = 0.7f)
    }

    fun ledger() {
        ground(92f)
        val book = Path().apply { moveTo(28f, 40f); lineTo(86f, 34f); lineTo(94f, 80f); lineTo(36f, 88f); close() }
        d.drawPath(book, p.raised)
        hatch(book, angle = 12f, gap = 3.4f, color = shade.copy(alpha = shade.alpha * 0.5f))
        outline(book)
        val spine = Path().apply { moveTo(28f, 40f); lineTo(24f, 44f); lineTo(32f, 92f); lineTo(36f, 88f) }
        d.drawPath(Path().apply { moveTo(28f, 40f); lineTo(24f, 44f); lineTo(32f, 92f); lineTo(36f, 88f); close() }, shade)
        outline(spine)
        d.drawRoundRect(p.page, Offset(48f, 50f), Size(26f, 14f), androidx.compose.ui.geometry.CornerRadius(1.5f))
        d.drawRoundRect(ink, Offset(48f, 50f), Size(26f, 14f), androidx.compose.ui.geometry.CornerRadius(1.5f), style = fine)
        d.drawLine(shade, Offset(52f, 57f), Offset(70f, 57f), strokeWidth = 0.8f)
        // the ribbon and a resting quill
        d.drawPath(Path().apply { moveTo(72f, 86f); lineTo(70f, 100f); lineTo(73f, 97f); lineTo(76f, 100f); lineTo(76f, 85f) }, p.accent.copy(alpha = 0.85f))
        val quill = Path().apply { moveTo(98f, 22f); cubicTo(86f, 26f, 76f, 36f, 70f, 50f); lineTo(73f, 51f); cubicTo(84f, 44f, 94f, 34f, 98f, 22f); close() }
        d.drawPath(quill, p.page); hatch(quill, angle = -50f, gap = 1.8f, w = 0.6f); outline(quill, 1.2f)
        d.drawLine(ink, Offset(96f, 24f), Offset(64f, 62f), strokeWidth = 1.2f, cap = StrokeCap.Round)
    }

    fun lantern() {
        ground(96f)
        val glass = Path().apply { moveTo(46f, 46f); lineTo(74f, 46f); lineTo(78f, 84f); lineTo(42f, 84f); close() }
        d.drawPath(glass, Brush.radialGradient(listOf(p.gilt.copy(alpha = 0.55f), p.gilt.copy(alpha = 0.08f)), center = Offset(60f, 68f), radius = 26f))
        outline(glass)
        d.drawLine(ink, Offset(60f, 46f), Offset(60f, 84f), strokeWidth = 0.9f)
        hatch(Path().apply { moveTo(70f, 46f); lineTo(74f, 46f); lineTo(78f, 84f); lineTo(72f, 84f); close() }, angle = 80f, gap = 1.8f)
        d.drawRoundRect(ink, Offset(40f, 84f), Size(40f, 8f), androidx.compose.ui.geometry.CornerRadius(2f), style = line)
        val cap = Path().apply { moveTo(42f, 46f); lineTo(78f, 46f); lineTo(68f, 36f); lineTo(52f, 36f); close() }
        d.drawPath(cap, p.raised); hatch(cap, angle = 0f, gap = 2.2f); outline(cap)
        d.drawArc(ink, 180f, 180f, false, Offset(52f, 22f), Size(16f, 16f), style = line)
        // flame
        val flame = Path().apply { moveTo(60f, 58f); cubicTo(66f, 66f, 64f, 74f, 60f, 76f); cubicTo(56f, 74f, 54f, 66f, 60f, 58f); close() }
        d.drawPath(flame, p.accent.copy(alpha = 0.7f)); outline(flame, 1f)
    }

    fun inkwell() {
        ground(94f)
        val well = Path().apply { moveTo(40f, 62f); cubicTo(40f, 54f, 80f, 54f, 80f, 62f); lineTo(84f, 88f); cubicTo(84f, 96f, 36f, 96f, 36f, 88f); close() }
        d.drawPath(well, p.raised)
        hatch(Path().apply { moveTo(68f, 56f); lineTo(84f, 60f); lineTo(86f, 96f); lineTo(70f, 96f); close() }, angle = 75f, gap = 2.2f)
        stipple(well, 80, 11, Offset(82f, 90f))
        outline(well)
        d.drawOval(ink, Offset(50f, 50f), Size(20f, 7f), style = line)
        d.drawOval(p.ink.copy(alpha = 0.85f), Offset(52f, 51.5f), Size(16f, 4f))
        val quill = Path().apply { moveTo(92f, 14f); cubicTo(80f, 18f, 70f, 30f, 64f, 44f); lineTo(67f, 45f); cubicTo(78f, 38f, 88f, 28f, 92f, 14f); close() }
        d.drawPath(quill, p.page); hatch(quill, angle = -50f, gap = 1.8f, w = 0.6f); outline(quill, 1.2f)
        d.drawLine(ink, Offset(90f, 16f), Offset(60f, 54f), strokeWidth = 1.3f, cap = StrokeCap.Round)
    }

    fun hourglass() {
        ground(96f)
        d.drawRoundRect(ink, Offset(36f, 24f), Size(48f, 6f), androidx.compose.ui.geometry.CornerRadius(2f), style = line)
        d.drawRoundRect(ink, Offset(36f, 86f), Size(48f, 6f), androidx.compose.ui.geometry.CornerRadius(2f), style = line)
        val glass = Path().apply { moveTo(42f, 30f); lineTo(78f, 30f); cubicTo(78f, 48f, 62f, 54f, 62f, 58f); cubicTo(62f, 62f, 78f, 68f, 78f, 86f); lineTo(42f, 86f); cubicTo(42f, 68f, 58f, 62f, 58f, 58f); cubicTo(58f, 54f, 42f, 48f, 42f, 30f); close() }
        d.drawPath(glass, p.raised.copy(alpha = 0.7f))
        val sandTop = Path().apply { moveTo(48f, 40f); lineTo(72f, 40f); cubicTo(70f, 48f, 62f, 52f, 60f, 56f); cubicTo(58f, 52f, 50f, 48f, 48f, 40f); close() }
        val sandBottom = Path().apply { moveTo(44f, 86f); cubicTo(48f, 76f, 56f, 72f, 60f, 72f); cubicTo(64f, 72f, 72f, 76f, 76f, 86f); close() }
        stipple(sandTop, 120, 5, color = p.gilt); stipple(sandBottom, 160, 9, color = p.gilt)
        d.drawLine(p.gilt, Offset(60f, 56f), Offset(60f, 72f), strokeWidth = 0.8f)
        outline(glass)
        d.drawLine(ink, Offset(40f, 30f), Offset(40f, 86f), strokeWidth = 1.4f)
        d.drawLine(ink, Offset(80f, 30f), Offset(80f, 86f), strokeWidth = 1.4f)
    }

    fun padlock() {
        ground(96f)
        // Shackle, then a brass body shaded by hatching, a keyhole, and a key hanging from a ring.
        val shackle = Path().apply { moveTo(44f, 54f); lineTo(44f, 40f); cubicTo(44f, 24f, 72f, 24f, 72f, 40f); lineTo(72f, 54f) }
        d.drawPath(shackle, ink, style = Stroke(width = 4.2f, cap = StrokeCap.Round))
        d.drawPath(shackle, p.raised, style = Stroke(width = 1.6f, cap = StrokeCap.Round))
        val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(36f, 52f, 80f, 90f, 5f, 5f)) }
        d.drawPath(body, p.gilt.copy(alpha = 0.55f))
        hatch(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(64f, 52f, 80f, 90f, 5f, 5f)) }, angle = 80f, gap = 2.2f)
        stipple(body, 70, 13, Offset(78f, 88f))
        outline(body)
        d.drawCircle(ink, 3.6f, Offset(58f, 68f))
        d.drawPath(Path().apply { moveTo(56.4f, 69f); lineTo(55f, 78f); lineTo(61f, 78f); lineTo(59.6f, 69f); close() }, ink)
        // the key, hanging
        d.drawCircle(ink, 5f, Offset(88f, 70f), style = line)
        d.drawLine(ink, Offset(88f, 75f), Offset(88f, 92f), strokeWidth = 1.8f, cap = StrokeCap.Round)
        d.drawLine(ink, Offset(88f, 86f), Offset(92f, 86f), strokeWidth = 1.6f, cap = StrokeCap.Round)
        d.drawLine(ink, Offset(88f, 90f), Offset(91f, 90f), strokeWidth = 1.6f, cap = StrokeCap.Round)
    }
}
