package com.daffyderp.rhylotic.feature.notes.garden

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import com.daffyderp.rhylotic.core.model.garden.Garden
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The Garden's palette. Fixed, never themed: the Garden keeps its daytime look in every theme.
 * Muted herbal-plate colours (Libraries 2's garden palette) under one sepia ink; the wall is
 * a pale plaster, not paper.
 */
internal object GardenColors {
    val ink = Color(0xFF2E2A23)
    val wall = Color(0xFFE3E4D8)
    val wallShade = Color(0xFFCBCDBD)
    val sap = Color(0xFF8B9A6C)
    val sapDeep = Color(0xFF6B7D55)
    val olive = Color(0xFF958B52)
    val oliveDeep = Color(0xFF736C40)
    val moss = Color(0xFF7F8448)
    val plum = Color(0xFF8E6A76)
    val ochre = Color(0xFFC8964A)
    val rust = Color(0xFFAD6542)
    val dusty = Color(0xFF6F7792)
    val rose = Color(0xFFBB8780)
    val cream = Color(0xFFE8D8B8)
    val terracotta = Color(0xFFB67E5F)
    val wood = Color(0xFF9E7A56)
    val woodDark = Color(0xFF775C42)
    val soil = Color(0xFF6A5140)
    val stone = Color(0xFFB0A189)
    val straw = Color(0xFFC6AB78)
    val floor = Color(0xFFB8956E)
    val flowers = listOf(rose, dusty, ochre, rust, plum, cream)
}

/** Line weight and colour for one drawing. */
internal class Pen(val line: Float, val season: Garden.Season) {
    val fine get() = line * 0.6f
}

internal fun mix(a: Color, b: Color, t: Float) = lerp(a, b, t.coerceIn(0f, 1f))

internal fun leafColor(deep: Boolean, olive: Boolean, season: Garden.Season, dormant: Boolean): Color {
    val c = GardenColors
    var col = if (olive) (if (deep) c.oliveDeep else c.olive) else (if (deep) c.sapDeep else c.sap)
    col = when (season) {
        Garden.Season.SPRING -> mix(col, Color(0xFFA9BE7E), 0.22f)
        Garden.Season.SUMMER -> col
        Garden.Season.AUTUMN -> mix(col, if (olive) c.ochre else c.rust, 0.42f)
        Garden.Season.WINTER -> mix(col, Color(0xFF9A9886), 0.35f)
    }
    return if (dormant) mix(col, Color(0xFF9C978A), 0.3f) else col
}

internal fun flowerColor(hue: Int): Color {
    val base = GardenColors.flowers[hue % GardenColors.flowers.size]
    return if (hue >= 6) mix(base, GardenColors.cream, 0.28f) else base
}

internal fun DrawScope.ink(path: Path, w: Float, alpha: Float = 0.85f) =
    drawPath(path, GardenColors.ink.copy(alpha = alpha), style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))

internal fun DrawScope.inkLine(a: Offset, b: Offset, w: Float, alpha: Float = 0.85f) =
    drawLine(GardenColors.ink.copy(alpha = alpha), a, b, strokeWidth = w, cap = StrokeCap.Round)

internal fun DrawScope.filled(path: Path, fill: Color, w: Float, alpha: Float = 0.85f) { drawPath(path, fill); ink(path, w, alpha) }

/** Engraver's shading: parallel diagonal strokes inside [path], on the side away from the light. */
internal fun DrawScope.hatch(path: Path, bounds: Rect, spacing: Float, w: Float, alpha: Float = 0.32f, fromRight: Float = 0.45f) {
    clipPath(path) {
        val left = bounds.left + bounds.width * (1f - fromRight)
        var x = left
        while (x < bounds.right + bounds.height) {
            drawLine(GardenColors.ink.copy(alpha = alpha), Offset(x, bounds.top), Offset(x - bounds.height * 0.6f, bounds.bottom), strokeWidth = w)
            x += spacing
        }
    }
}

private fun pt(o: Offset, len: Float, deg: Float) = Offset(o.x + len * cos(deg.rad()), o.y + len * sin(deg.rad()))
private fun Float.rad() = (this * PI / 180.0).toFloat()

/**
 * A leaf from [base] pointing at [deg] (0 = right, -90 = up). Shapes follow Libraries 2's leaf
 * names: round, oval, pointed, heart, broad, lobed, blade, fine, thick, ivy...
 */
internal fun leafPath(base: Offset, len: Float, deg: Float, shape: String): Path {
    val (wf, tipPull) = when (shape) {
        "round" -> 0.62f to 0.5f; "oval" -> 0.42f to 0.55f; "pointed" -> 0.32f to 0.8f; "heart" -> 0.55f to 0.75f
        "broad" -> 0.5f to 0.6f; "lobed" -> 0.5f to 0.55f; "blade", "wide-blade" -> (if (shape == "blade") 0.12f else 0.2f) to 0.9f
        "fine" -> 0.07f to 0.95f; "thick" -> 0.36f to 0.7f; "pointed-thick" -> 0.28f to 0.9f; "ivy" -> 0.6f to 0.7f
        else -> 0.4f to 0.6f
    }
    val tip = pt(base, len, deg)
    val w = len * wf
    val m1 = pt(pt(base, len * (1f - tipPull * 0.6f), deg), w, deg - 90)
    val m2 = pt(pt(base, len * (1f - tipPull * 0.6f), deg), w, deg + 90)
    return Path().apply {
        moveTo(base.x, base.y)
        if (shape == "heart" || shape == "ivy") {
            val n1 = pt(pt(base, len * 0.08f, deg), w * 0.6f, deg - 90)
            cubicTo(n1.x, n1.y, m1.x, m1.y, tip.x, tip.y)
            val n2 = pt(pt(base, len * 0.08f, deg), w * 0.6f, deg + 90)
            cubicTo(m2.x, m2.y, n2.x, n2.y, base.x, base.y)
        } else if (shape == "lobed") {
            val q1 = pt(pt(base, len * 0.3f, deg), w * 0.8f, deg - 90); val q2 = pt(pt(base, len * 0.62f, deg), w * 0.7f, deg - 90)
            val q3 = pt(pt(base, len * 0.62f, deg), w * 0.7f, deg + 90); val q4 = pt(pt(base, len * 0.3f, deg), w * 0.8f, deg + 90)
            val i1 = pt(pt(base, len * 0.46f, deg), w * 0.35f, deg - 90); val i2 = pt(pt(base, len * 0.46f, deg), w * 0.35f, deg + 90)
            quadraticBezierTo(q1.x, q1.y, i1.x, i1.y); quadraticBezierTo(q2.x, q2.y, tip.x, tip.y)
            quadraticBezierTo(q3.x, q3.y, i2.x, i2.y); quadraticBezierTo(q4.x, q4.y, base.x, base.y)
        } else {
            quadraticBezierTo(m1.x, m1.y, tip.x, tip.y)
            quadraticBezierTo(m2.x, m2.y, base.x, base.y)
        }
        close()
    }
}

/** A leaf with midrib and a few veins on its shaded side. */
internal fun DrawScope.leaf(base: Offset, len: Float, deg: Float, shape: String, fill: Color, pen: Pen) {
    val path = leafPath(base, len, deg, shape)
    drawPath(path, fill)
    if (len > pen.line * 6 && shape != "fine" && shape != "blade") {
        val tip = pt(base, len * 0.92f, deg)
        inkLine(base, tip, pen.fine, 0.6f)
        if (len > pen.line * 12) for (i in 1..3) {
            val o = pt(base, len * (0.2f + i * 0.2f), deg)
            inkLine(o, pt(o, len * 0.18f, deg + 40), pen.fine, 0.45f)
        }
    }
    ink(path, pen.line * 0.85f)
}

private fun DrawScope.stem(from: Offset, to: Offset, bend: Float, w: Float, color: Color = GardenColors.sapDeep): Path {
    val mid = Offset((from.x + to.x) / 2 + bend, (from.y + to.y) / 2)
    val p = Path().apply { moveTo(from.x, from.y); quadraticBezierTo(mid.x, mid.y, to.x, to.y) }
    drawPath(p, color, style = Stroke(w + 1.2f, cap = StrokeCap.Round))
    ink(p, max(0.6f, w * 0.35f), 0.7f)
    return p
}

private fun DrawScope.blossom(c: Offset, r: Float, petals: Int, color: Color, pen: Pen, open: Boolean = true, rot: Float = 0f) {
    if (!open) {
        val bud = Path().apply { addOval(Rect(c.x - r * 0.45f, c.y - r * 0.8f, c.x + r * 0.45f, c.y + r * 0.2f)) }
        filled(bud, mix(color, GardenColors.sap, 0.45f), pen.fine)
        return
    }
    for (i in 0 until petals) {
        val a = rot + i * 360f / petals
        val petal = leafPath(c, r, a, "oval")
        filled(petal, color, pen.fine)
    }
    val eye = Path().apply { addOval(Rect(c.x - r * 0.28f, c.y - r * 0.28f, c.x + r * 0.28f, c.y + r * 0.28f)) }
    filled(eye, GardenColors.ochre, pen.fine)
}

private fun DrawScope.bud(c: Offset, r: Float, pen: Pen) {
    val p = Path().apply { addOval(Rect(c.x - r * 0.5f, c.y - r, c.x + r * 0.5f, c.y + r * 0.3f)) }
    filled(p, mix(GardenColors.sap, GardenColors.cream, 0.35f), pen.fine)
}

private fun DrawScope.berry(c: Offset, r: Float, color: Color, pen: Pen) {
    val p = Path().apply { addOval(Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }
    filled(p, color, pen.fine)
    drawCircle(Color.White.copy(alpha = 0.5f), r * 0.3f, Offset(c.x - r * 0.35f, c.y - r * 0.35f))
}

/**
 * Draws one plant standing at [base], [h] pixels tall at full size (it is drawn at [h] × scale).
 * [sway] adds degrees of lean, for touch reactions.
 */
internal fun DrawScope.drawPlant(p: Garden.Plant, base: Offset, h: Float, pen: Pen, sway: Float = 0f) {
    val size = h * p.scale.toFloat()
    rotate(p.lean.toFloat() + sway, pivot = base) {
        if (p.stage == Garden.Stage.SPROUT) { sprout(p, base, size, pen); return@rotate }
        val full = p.stage == Garden.Stage.MATURE
        when (p.species.id) {
            "fern" -> fern(p, base, size, pen, full)
            "tulip" -> tulip(p, base, size, pen, full)
            "sunflower" -> sunflower(p, base, size, pen, full)
            "shrub" -> shrub(p, base, size, pen, full)
            "tree" -> tree(p, base, size, pen, full)
            "vine" -> vine(p, base, size, pen, full)
            "succulent" -> rosette(p, base, size, pen, full)
            "grass" -> grass(p, base, size, pen, full)
            "daisy" -> daisy(p, base, size, pen, full)
            "lavender" -> spike(p, base, size, pen, full)
            "mushroom" -> mushrooms(p, base, size, pen, full)
            else -> bellflower(p, base, size, pen, full)
        }
    }
}

private fun leafFill(p: Garden.Plant, pen: Pen, deep: Boolean = false) = leafColor(deep, p.hue % 2 == 1, pen.season, p.dormant)

private fun DrawScope.sprout(p: Garden.Plant, b: Offset, s: Float, pen: Pen) {
    val top = Offset(b.x, b.y - s * 0.55f)
    stem(b, top, s * 0.04f, pen.line * 1.2f)
    leaf(top, s * 0.32f, -150f, "oval", leafFill(p, pen), pen)
    leaf(top, s * 0.32f, -30f, "oval", leafFill(p, pen, true), pen)
    if (p.buds > 0) bud(Offset(top.x, top.y - s * 0.06f), s * 0.08f, pen)
}

private fun DrawScope.fern(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val fronds = if (full) 7 else 5
    val lacy = p.leaf == "lacy"
    for (i in 0 until fronds) {
        val a = -90f + (i - (fronds - 1) / 2f) * (if (full) 22f else 26f)
        val len = s * (0.8f - kotlin.math.abs(a + 90f) / 260f)
        val curl = if (p.dormant) 0.55f else 1f
        val tip = pt(b, len * curl, a + (a + 90f) * 0.35f)
        val ctrl = pt(b, len * 0.55f, a - (a + 90f) * 0.1f)
        val frond = Path().apply { moveTo(b.x, b.y); quadraticBezierTo(ctrl.x, ctrl.y, tip.x, tip.y) }
        drawPath(frond, leafFill(p, pen, true), style = Stroke(pen.line * 1.4f, cap = StrokeCap.Round))
        ink(frond, pen.fine)
        val n = if (lacy) 9 else 6
        for (k in 1..n) {
            val t = k / (n + 1f)
            val q = quad(b, ctrl, tip, t)
            val dir = quadAngle(b, ctrl, tip, t)
            val l = len * 0.2f * (1f - t * 0.6f)
            leaf(q, l, dir - 70f, if (lacy) "pointed" else "oval", leafFill(p, pen, k % 2 == 0), pen)
            leaf(q, l, dir + 70f, if (lacy) "pointed" else "oval", leafFill(p, pen, k % 2 == 1), pen)
        }
        if (p.bloom && i % 2 == 0) {
            val c = Path().apply { addOval(Rect(tip.x - s * 0.04f, tip.y - s * 0.04f, tip.x + s * 0.04f, tip.y + s * 0.04f)) }
            filled(c, mix(GardenColors.sap, Color(0xFFC9D79A), 0.6f), pen.fine)
        }
    }
    repeat(min(p.fruit, 6)) { k -> drawCircle(GardenColors.rust.copy(alpha = 0.8f), s * 0.012f, Offset(b.x - s * 0.15f + k * s * 0.06f, b.y - s * 0.18f)) }
    repeat(p.buds) { k -> val c = Offset(b.x - s * 0.12f + k * s * 0.05f, b.y - s * 0.1f); spiral(c, s * 0.035f, pen) }
}

private fun DrawScope.spiral(c: Offset, r: Float, pen: Pen) {
    val path = Path().apply {
        moveTo(c.x + r, c.y)
        for (i in 1..14) { val a = i * 0.7f; val rr = r * (1f - i / 16f); lineTo(c.x + rr * cos(a), c.y + rr * sin(a)) }
    }
    drawPath(path, GardenColors.sap, style = Stroke(pen.line * 1.2f, cap = StrokeCap.Round)); ink(path, pen.fine)
}

private fun DrawScope.tulip(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val leaves = if (full) 3 else 2
    for (i in 0 until leaves) leaf(b, s * (0.5f + i * 0.08f), -90f + (i - (leaves - 1) / 2f) * 28f, p.leaf, leafFill(p, pen, i % 2 == 0), pen)
    val top = Offset(b.x + s * 0.03f, b.y - s * 0.82f)
    stem(b, top, s * 0.05f, pen.line * 1.3f)
    val col = flowerColor(p.hue)
    val r = s * 0.13f
    if (p.bloom && !p.dormant) {
        val cup = Path().apply {
            moveTo(top.x - r, top.y - r * 1.3f)
            quadraticBezierTo(top.x - r * 1.1f, top.y + r * 0.6f, top.x, top.y + r * 0.35f)
            quadraticBezierTo(top.x + r * 1.1f, top.y + r * 0.6f, top.x + r, top.y - r * 1.3f)
            lineTo(top.x + r * 0.45f, top.y - r * 0.7f); lineTo(top.x, top.y - r * 1.45f); lineTo(top.x - r * 0.45f, top.y - r * 0.7f); close()
        }
        filled(cup, col, pen.line * 0.85f)
        hatch(cup, Rect(top.x - r, top.y - r * 1.5f, top.x + r, top.y + r * 0.6f), pen.line * 2.2f, pen.fine)
    } else {
        val closed = Path().apply { addOval(Rect(top.x - r * 0.55f, top.y - r * 1.4f, top.x + r * 0.55f, top.y + r * 0.2f)) }
        filled(closed, mix(col, GardenColors.sap, if (p.dormant) 0.6f else 0.35f), pen.line * 0.85f)
    }
    if (p.fruit > 0 && !p.bloom) drawCircle(GardenColors.straw, s * 0.04f, Offset(top.x + s * 0.12f, top.y + s * 0.1f))
    repeat(p.buds) { k -> bud(Offset(b.x + (k - p.buds / 2f) * s * 0.09f, b.y - s * 0.35f), s * 0.05f, pen) }
}

private fun DrawScope.sunflower(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val top = Offset(b.x + s * 0.04f, b.y - s * 0.9f)
    stem(b, top, -s * 0.05f, pen.line * (1.6f + p.sturdy * 0.4f))
    val pairs = if (full) 3 else 2
    for (i in 0 until pairs) {
        val y = b.y - s * (0.22f + i * 0.2f)
        leaf(Offset(b.x, y), s * 0.24f, -160f + i * 6f, p.leaf, leafFill(p, pen), pen)
        leaf(Offset(b.x + s * 0.01f, y - s * 0.05f), s * 0.24f, -20f - i * 6f, p.leaf, leafFill(p, pen, true), pen)
    }
    val r = s * 0.15f
    val head = if (p.dormant) Offset(top.x + r * 0.6f, top.y + r * 0.5f) else top
    if (p.bloom || full) {
        for (i in 0 until p.petals) {
            val a = i * 360f / p.petals
            filled(leafPath(head, r * (if (p.dormant) 0.9f else 1.55f), a, "pointed"), if (p.dormant) mix(GardenColors.ochre, GardenColors.stone, 0.5f) else GardenColors.ochre, pen.fine)
        }
    }
    val disk = Path().apply { addOval(Rect(head.x - r * 0.7f, head.y - r * 0.7f, head.x + r * 0.7f, head.y + r * 0.7f)) }
    filled(disk, GardenColors.woodDark, pen.line * 0.85f)
    // Seed spiral dots, more as seed pods ripen.
    val dots = 10 + p.fruit * 4
    for (i in 0 until dots) {
        val a = i * 137.5f; val rr = r * 0.62f * kotlin.math.sqrt(i / dots.toFloat())
        drawCircle(GardenColors.ochre.copy(alpha = 0.8f), pen.fine * 0.7f, pt(head, rr, a))
    }
    repeat(p.buds) { k -> bud(Offset(b.x + s * 0.06f, b.y - s * (0.3f + k * 0.1f)), s * 0.045f, pen) }
}

private fun DrawScope.shrub(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val rng = Garden.Rng(p.layoutState)
    val branches = if (full) 5 else 3
    for (i in 0 until branches) {
        val a = -90f + (i - (branches - 1) / 2f) * 24f
        stem(b, pt(b, s * 0.45f, a), s * 0.02f, pen.line * (1.1f + p.sturdy * 0.3f), GardenColors.woodDark)
    }
    val n = if (full) 34 else 20
    val cx = b.x; val cy = b.y - s * 0.45f
    for (i in 0 until n) {
        val ang = rng.range(0.0, 360.0).toFloat(); val rr = (rng.float() * 0.36 * s).toFloat()
        val o = Offset(cx + rr * cos(ang.rad()) * 1.15f, cy + rr * sin(ang.rad()) * 0.85f)
        leaf(o, s * 0.13f, ang - 20f, p.leaf, leafFill(p, pen, i % 3 == 0), pen)
    }
    if (p.bloom) for (i in 0 until 7) {
        val ang = rng.range(0.0, 360.0).toFloat(); val rr = (rng.float() * 0.34 * s).toFloat()
        blossom(Offset(cx + rr * cos(ang.rad()), cy + rr * sin(ang.rad()) * 0.8f), s * 0.05f, 5, flowerColor(p.hue), pen)
    }
    for (i in 0 until p.fruit) berry(Offset(cx - s * 0.2f + i * s * 0.08f, cy + s * 0.12f - (i % 2) * s * 0.05f), s * 0.025f, GardenColors.rust, pen)
    for (i in 0 until p.buds) bud(Offset(cx - s * 0.15f + i * s * 0.07f, cy - s * 0.3f), s * 0.04f, pen)
}

private fun DrawScope.tree(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val rng = Garden.Rng(p.layoutState)
    val top = Offset(b.x, b.y - s * 0.55f)
    val trunk = Path().apply {
        val w = s * (0.035f + p.sturdy * 0.01f)
        moveTo(b.x - w * 1.6f, b.y); quadraticBezierTo(b.x - w, b.y - s * 0.3f, top.x - w * 0.6f, top.y)
        lineTo(top.x + w * 0.6f, top.y); quadraticBezierTo(b.x + w, b.y - s * 0.3f, b.x + w * 1.6f, b.y); close()
    }
    filled(trunk, GardenColors.wood, pen.line * 0.85f)
    hatch(trunk, Rect(b.x - s * 0.08f, top.y, b.x + s * 0.08f, b.y), pen.line * 1.6f, pen.fine, 0.4f)
    for (i in 0..2) inkLine(top, pt(top, s * 0.16f, -150f + i * 60f), pen.line * 1.2f, 0.7f)
    // Canopy: overlapping leaf masses, darker below.
    val blobs = if (full) 7 else 5
    val canopyC = Offset(top.x, top.y - s * 0.16f)
    for (i in 0 until blobs) {
        val a = i * 360f / blobs + rng.range(-15.0, 15.0).toFloat()
        val c = pt(canopyC, s * 0.15f, a)
        val r = s * (0.14f + rng.float().toFloat() * 0.04f)
        val blob = Path().apply { addOval(Rect(c.x - r * 1.1f, c.y - r * (if (p.dormant) 0.7f else 0.85f), c.x + r * 1.1f, c.y + r * 0.85f)) }
        filled(blob, leafFill(p, pen, c.y > canopyC.y), pen.line * 0.8f)
        hatch(blob, blob.getBounds(), pen.line * 2.4f, pen.fine, 0.25f)
    }
    val center = Path().apply { addOval(Rect(canopyC.x - s * 0.16f, canopyC.y - s * 0.14f, canopyC.x + s * 0.16f, canopyC.y + s * 0.12f)) }
    filled(center, leafFill(p, pen), pen.line * 0.7f)
    if (p.bloom) repeat(9) { val o = pt(canopyC, (rng.float() * s * 0.26f).toFloat(), rng.range(0.0, 360.0).toFloat()); blossom(o, s * 0.03f, 5, mix(flowerColor(p.hue), GardenColors.cream, 0.4f), pen) }
    repeat(p.fruit) { k -> berry(pt(canopyC, s * 0.2f, 40f + k * 22f), s * 0.03f, if (p.hue % 2 == 0) GardenColors.rust else GardenColors.ochre, pen) }
    repeat(p.buds) { k -> bud(pt(canopyC, s * 0.24f, -150f + k * 25f), s * 0.035f, pen) }
}

private fun DrawScope.vine(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    // A cane to climb, then the vine winding up it.
    val top = Offset(b.x, b.y - s * 0.95f)
    inkLine(b, top, pen.line * 1.6f, 0.7f)
    drawLine(GardenColors.straw, b, top, strokeWidth = pen.line * 0.9f)
    val turns = if (full) 4 else 3
    val path = Path().apply {
        moveTo(b.x, b.y)
        for (i in 1..turns * 8) {
            val t = i / (turns * 8f)
            lineTo(b.x + sin(t * turns * 2 * PI.toFloat()) * s * 0.12f, b.y - t * s * 0.9f)
        }
    }
    drawPath(path, leafFill(p, pen, true), style = Stroke(pen.line * 1.3f, cap = StrokeCap.Round)); ink(path, pen.fine, 0.6f)
    val leaves = if (full) 10 else 6
    for (i in 1..leaves) {
        val t = i / (leaves + 1f)
        val x = b.x + sin(t * turns * 2 * PI.toFloat()) * s * 0.12f
        leaf(Offset(x, b.y - t * s * 0.9f), s * 0.14f, if (i % 2 == 0) -20f else -160f, p.leaf, leafFill(p, pen, i % 2 == 0), pen)
    }
    if (p.bloom) for (i in 0 until 3) {
        val c = Offset(b.x + (i - 1) * s * 0.12f, b.y - s * (0.55f + i * 0.13f))
        val trumpet = Path().apply {
            moveTo(c.x, c.y); lineTo(c.x - s * 0.06f, c.y - s * 0.12f); quadraticBezierTo(c.x, c.y - s * 0.15f, c.x + s * 0.06f, c.y - s * 0.12f); close()
        }
        filled(trumpet, flowerColor(p.hue), pen.fine)
    }
    repeat(p.fruit) { k -> berry(Offset(b.x + s * 0.1f + (k % 3) * s * 0.03f, b.y - s * 0.35f + (k / 3) * s * 0.03f), s * 0.018f, GardenColors.plum, pen) }
    repeat(p.buds) { k -> bud(Offset(b.x - s * 0.1f, b.y - s * (0.3f + k * 0.08f)), s * 0.035f, pen) }
}

private fun DrawScope.rosette(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val n = if (full) p.petals else max(5, p.petals - 2)
    val c = Offset(b.x, b.y - s * 0.12f)
    // Back leaves first, then the front, each fleshy and banded.
    for (layer in 0..1) for (i in 0 until n) {
        val a = -180f + (i + 0.5f * layer) * 180f / (n - 1).coerceAtLeast(1)
        val len = s * (if (layer == 0) 0.34f else 0.26f) * (if (p.dormant) 0.75f else 1f)
        leaf(c, len, a, p.leaf, leafFill(p, pen, layer == 1), pen)
    }
    if (p.bloom) {
        val top = Offset(c.x + s * 0.02f, c.y - s * 0.6f)
        stem(c, top, s * 0.04f, pen.line)
        for (i in 0..3) blossom(Offset(top.x + (i % 2) * s * 0.04f, top.y + i * s * 0.05f), s * 0.035f, 5, flowerColor(p.hue), pen)
    } else if (p.buds > 0) {
        val top = Offset(c.x, c.y - s * 0.32f); stem(c, top, 0f, pen.line); bud(top, s * 0.05f, pen)
    }
    repeat(p.fruit) { k -> val o = Offset(b.x + (if (k % 2 == 0) -1 else 1) * s * (0.26f + k / 2 * 0.07f), b.y - s * 0.02f); leaf(o, s * 0.07f, -90f, "thick", leafFill(p, pen), pen) }
}

private fun DrawScope.grass(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val n = if (full) p.petals + 3 else p.petals
    for (i in 0 until n) {
        val a = -90f + (i - (n - 1) / 2f) * (if (p.dormant) 5f else 9f)
        val len = s * (0.6f + ((i * 7) % 5) * 0.06f)
        val tip = pt(b, len, a + (a + 90f) * 0.5f)
        val ctrl = pt(b, len * 0.6f, a)
        val blade = Path().apply { moveTo(b.x - s * 0.01f, b.y); quadraticBezierTo(ctrl.x, ctrl.y, tip.x, tip.y); quadraticBezierTo(ctrl.x + s * 0.02f, ctrl.y, b.x + s * 0.01f, b.y); close() }
        filled(blade, leafFill(p, pen, i % 2 == 0), pen.fine)
        if (p.bloom && i % 3 == 1) {
            // Feathery plume at the tip.
            for (k in 0..5) inkLine(tip, pt(tip, s * 0.06f, a - 30f + k * 12f), pen.fine, 0.55f)
            drawCircle(GardenColors.straw.copy(alpha = 0.7f), s * 0.03f, tip)
        }
    }
    repeat(p.fruit) { k -> drawCircle(GardenColors.straw, s * 0.012f, Offset(b.x - s * 0.1f + k * s * 0.04f, b.y - s * 0.62f)) }
    repeat(p.buds) { k -> bud(Offset(b.x + (k - p.buds / 2f) * s * 0.06f, b.y - s * 0.66f), s * 0.03f, pen) }
}

private fun DrawScope.daisy(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val stems = if (full) 5 else 3
    for (i in 0 until 4) leaf(b, s * 0.22f, -170f + i * 50f, p.leaf, leafFill(p, pen, i % 2 == 0), pen)
    for (i in 0 until stems) {
        val a = -90f + (i - (stems - 1) / 2f) * 16f
        val top = pt(b, s * (0.62f + (i % 2) * 0.14f), a)
        stem(b, top, (i - stems / 2f) * s * 0.03f, pen.line)
        if (p.dormant) bud(top, s * 0.05f, pen)
        else blossom(top, s * 0.085f, p.petals, if (p.hue % 3 == 0) GardenColors.cream else flowerColor(p.hue), pen, open = p.bloom || full, rot = i * 13f)
    }
    repeat(p.fruit) { k -> drawCircle(Color.White.copy(alpha = 0.85f), s * 0.035f, Offset(b.x - s * 0.18f + k * s * 0.07f, b.y - s * 0.45f)); }
    repeat(p.buds) { k -> bud(Offset(b.x + s * 0.15f, b.y - s * (0.3f + k * 0.08f)), s * 0.04f, pen) }
}

private fun DrawScope.spike(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    for (i in 0 until 4) leaf(b, s * 0.26f, -165f + i * 50f, p.leaf, leafFill(p, pen, i % 2 == 1), pen)
    val spikes = if (full) p.petals + 1 else p.petals
    for (i in 0 until spikes) {
        val a = -90f + (i - (spikes - 1) / 2f) * 9f
        val top = pt(b, s * (0.8f + (i % 2) * 0.1f), a)
        stem(b, top, 0f, pen.line * 0.9f)
        val col = if (p.dormant) mix(flowerColor(p.hue), GardenColors.stone, 0.5f) else mix(GardenColors.plum, flowerColor(p.hue), 0.35f)
        for (k in 0 until 7) {
            val t = 0.62f + k * 0.055f
            val c = Offset(b.x + (top.x - b.x) * t, b.y + (top.y - b.y) * t)
            val r = s * 0.028f * (1f - k * 0.08f)
            val bell = Path().apply { addOval(Rect(c.x - r, c.y - r * 1.2f, c.x + r, c.y + r * 0.6f)) }
            filled(bell, if (p.bloom || full) col else mix(col, GardenColors.sap, 0.5f), pen.fine * 0.8f)
        }
    }
    repeat(p.fruit) { k -> drawCircle(GardenColors.straw, s * 0.015f, Offset(b.x + s * 0.14f, b.y - s * (0.4f + k * 0.04f))) }
    repeat(p.buds) { k -> bud(Offset(b.x - s * 0.14f, b.y - s * (0.35f + k * 0.06f)), s * 0.03f, pen) }
}

private fun DrawScope.mushrooms(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val n = if (full) p.petals else max(2, p.petals - 1)
    val flat = p.leaf == "flat-cap"
    for (i in 0 until n) {
        val x = b.x + (i - (n - 1) / 2f) * s * 0.17f
        val hgt = s * (0.32f + ((i * 5) % 3) * 0.12f)
        val w = s * (0.18f - ((i * 3) % 3) * 0.02f)
        val stalk = Path().apply { addRect(Rect(x - w * 0.18f, b.y - hgt, x + w * 0.18f, b.y)) }
        filled(stalk, GardenColors.cream, pen.fine)
        val open = p.bloom || full
        val cap = Path().apply {
            val top = b.y - hgt - (if (flat) w * 0.3f else w * (if (open) 0.6f else 0.85f))
            moveTo(x - w * (if (open) 1f else 0.6f), b.y - hgt)
            quadraticBezierTo(x, top - w * 0.2f, x + w * (if (open) 1f else 0.6f), b.y - hgt); close()
        }
        val capCol = if (p.dormant) mix(GardenColors.rust, GardenColors.stone, 0.5f) else if (p.hue % 2 == 0) GardenColors.rust else GardenColors.ochre
        filled(cap, capCol, pen.line * 0.85f)
        hatch(cap, cap.getBounds(), pen.line * 2f, pen.fine, 0.3f)
        if (p.bloom) for (k in 0..2) drawCircle(GardenColors.cream, w * 0.09f, Offset(x - w * 0.4f + k * w * 0.4f, b.y - hgt - w * 0.25f - (k % 2) * w * 0.12f))
    }
    repeat(p.fruit) { k -> val c = Offset(b.x + s * (0.28f + k * 0.05f), b.y - s * 0.03f); filled(Path().apply { addOval(Rect(c.x - s * 0.025f, c.y - s * 0.025f, c.x + s * 0.025f, c.y + s * 0.025f)) }, GardenColors.cream, pen.fine) }
    repeat(p.buds) { k -> val c = Offset(b.x - s * (0.28f + k * 0.05f), b.y - s * 0.04f); filled(Path().apply { addOval(Rect(c.x - s * 0.02f, c.y - s * 0.04f, c.x + s * 0.02f, c.y)) }, GardenColors.straw, pen.fine) }
}

private fun DrawScope.bellflower(p: Garden.Plant, b: Offset, s: Float, pen: Pen, full: Boolean) {
    val stems = if (full) 3 else 2
    for (i in 0 until 3) leaf(b, s * 0.22f, -160f + i * 70f, p.leaf, leafFill(p, pen, i % 2 == 0), pen)
    for (i in 0 until stems) {
        val dir = if (i % 2 == 0) 1 else -1
        val top = Offset(b.x + dir * s * (0.2f + i * 0.05f), b.y - s * (0.72f + i * 0.06f))
        val ctrl = Offset(b.x - dir * s * 0.05f, b.y - s * 0.75f)
        val path = Path().apply { moveTo(b.x, b.y); quadraticBezierTo(ctrl.x, ctrl.y, top.x, top.y) }
        drawPath(path, GardenColors.sapDeep, style = Stroke(pen.line * 1.3f, cap = StrokeCap.Round)); ink(path, pen.fine, 0.6f)
        for (k in 0 until 3) {
            val c = quad(b, ctrl, top, 0.55f + k * 0.2f)
            val r = s * 0.06f
            val hang = Offset(c.x, c.y + r * 0.6f)
            inkLine(c, hang, pen.fine, 0.6f)
            val bell = Path().apply {
                if (p.bloom || full) {
                    moveTo(hang.x - r * 0.5f, hang.y); quadraticBezierTo(hang.x - r * 0.6f, hang.y + r * 1.2f, hang.x - r * 0.9f, hang.y + r * 1.5f)
                    lineTo(hang.x + r * 0.9f, hang.y + r * 1.5f); quadraticBezierTo(hang.x + r * 0.6f, hang.y + r * 1.2f, hang.x + r * 0.5f, hang.y); close()
                } else addOval(Rect(hang.x - r * 0.4f, hang.y, hang.x + r * 0.4f, hang.y + r * 1.2f))
            }
            filled(bell, if (p.dormant) mix(flowerColor(p.hue + 1), GardenColors.stone, 0.5f) else flowerColor(p.hue + 1), pen.fine)
        }
    }
    repeat(p.fruit) { k -> drawCircle(GardenColors.straw, s * 0.02f, Offset(b.x - s * 0.1f + k * s * 0.04f, b.y - s * 0.3f)) }
    repeat(p.buds) { k -> bud(Offset(b.x + s * 0.08f, b.y - s * (0.35f + k * 0.07f)), s * 0.035f, pen) }
}

private fun quad(a: Offset, c: Offset, b: Offset, t: Float): Offset {
    val u = 1 - t
    return Offset(u * u * a.x + 2 * u * t * c.x + t * t * b.x, u * u * a.y + 2 * u * t * c.y + t * t * b.y)
}

private fun quadAngle(a: Offset, c: Offset, b: Offset, t: Float): Float {
    val dx = 2 * (1 - t) * (c.x - a.x) + 2 * t * (b.x - c.x)
    val dy = 2 * (1 - t) * (c.y - a.y) + 2 * t * (b.y - c.y)
    return (kotlin.math.atan2(dy, dx) * 180 / PI).toFloat()
}

// --- Containers

/** A terracotta pot with a rim; the plant stands at the returned soil point. */
internal fun DrawScope.pot(center: Offset, width: Float, pen: Pen, color: Color = GardenColors.terracotta): Offset {
    val h = width * 0.82f
    val rimH = width * 0.18f
    val body = Path().apply {
        moveTo(center.x - width * 0.42f, center.y - h + rimH); lineTo(center.x + width * 0.42f, center.y - h + rimH)
        lineTo(center.x + width * 0.32f, center.y); lineTo(center.x - width * 0.32f, center.y); close()
    }
    filled(body, color, pen.line)
    hatch(body, body.getBounds(), pen.line * 2f, pen.fine, 0.35f)
    val rim = Path().apply { addRect(Rect(center.x - width * 0.5f, center.y - h, center.x + width * 0.5f, center.y - h + rimH)) }
    filled(rim, mix(color, GardenColors.cream, 0.18f), pen.line)
    val soil = Path().apply { addOval(Rect(center.x - width * 0.44f, center.y - h - rimH * 0.25f, center.x + width * 0.44f, center.y - h + rimH * 0.35f)) }
    drawPath(soil, GardenColors.soil)
    return Offset(center.x, center.y - h + rimH * 0.05f)
}

/** A low mound of soil with a few strokes of texture. */
internal fun DrawScope.mound(base: Offset, width: Float, pen: Pen) {
    val p = Path().apply {
        moveTo(base.x - width / 2, base.y); quadraticBezierTo(base.x, base.y - width * 0.22f, base.x + width / 2, base.y); close()
    }
    filled(p, GardenColors.soil, pen.fine, 0.6f)
    for (i in 0..3) inkLine(Offset(base.x - width * 0.3f + i * width * 0.18f, base.y - width * 0.04f), Offset(base.x - width * 0.26f + i * width * 0.18f, base.y - width * 0.02f), pen.fine, 0.4f)
}

/** Where a plant drawn by [drawPlant] reaches, for hit testing (generous, as fingers are). */
internal fun plantBounds(p: Garden.Plant, base: Offset, h: Float): Rect {
    val s = h * p.scale.toFloat()
    return Rect(base.x - s * 0.45f, base.y - s * 1.0f, base.x + s * 0.45f, base.y + s * 0.05f)
}

internal fun Size.minDim() = min(width, height)
