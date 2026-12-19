package com.daffyderp.rhylotic.feature.notes.garden

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import com.daffyderp.rhylotic.core.data.garden.GardenData
import com.daffyderp.rhylotic.core.data.garden.GardenPlant
import com.daffyderp.rhylotic.core.model.garden.Garden
import kotlin.math.PI
import kotlin.math.sin

/** What the window shows: the real time of day, and the season and weather for today. */
data class GardenSky(val time: Garden.TimeOfDay, val season: Garden.Season, val weather: Garden.Weather) {
    val words: String get() = buildString {
        append(season.name.lowercase().replaceFirstChar { it.uppercase() })
        append(", ")
        append(when (weather) { Garden.Weather.CLEAR -> if (time == Garden.TimeOfDay.NIGHT) "a clear night" else "clear"; Garden.Weather.RAIN -> "raining"; Garden.Weather.SNOW -> "snowing" })
    }
    companion object {
        fun at(t: java.time.LocalDateTime, southern: Boolean) = GardenSky(
            Garden.timeOfDay(t.hour, t.minute), Garden.season(t.monthValue, southern), Garden.weather(t.year, t.monthValue, t.dayOfMonth, southern),
        )
    }
}

/** One plant placed in the room. */
internal class Placed(val plant: GardenPlant?, val base: Offset, val height: Float, val potWidth: Float, val potColor: Color, val onShelf: Boolean) {
    val bounds: Rect get() = plant?.let { plantBounds(it.plant, Offset(base.x, base.y - potWidth * 0.8f), height) }
        ?.let { Rect(it.left, it.top, it.right, base.y) } ?: Rect(base.x - potWidth / 2, base.y - potWidth, base.x + potWidth / 2, base.y)
}

/** Where everything in the corner sits, for a given size. Pure, so drawing and touch agree. */
internal class SceneLayout(val size: Size, data: GardenData, emptyPot: Boolean = true) {
    val w = size.width
    val h = size.height
    val floorY = h * 0.70f
    val cornerX = w * 0.055f
    // Composition: window left of centre with the cat at its right end, the shelf on the right wall,
    // and the big plants framing both rather than covering them.
    val window = Rect(w * 0.33f, h * 0.07f, w * 0.63f, h * 0.50f)
    val sill = Rect(window.left - w * 0.03f, window.bottom, window.right + w * 0.03f, window.bottom + h * 0.035f)
    val shelf = Rect(w * 0.70f, h * 0.27f, w * 0.97f, h * 0.27f + h * 0.022f)
    val cat = Rect(sill.left + sill.width * 0.56f, sill.top - window.height * 0.5f, sill.left + sill.width * 0.94f, sill.top)
    val placed: List<Placed>

    init {
        val list = ArrayList<Placed>()
        fun potColor(p: GardenPlant?) = when ((p?.plant?.hue ?: 0) % 5) { 0, 3 -> GardenColors.terracotta; 1 -> mix(GardenColors.stone, GardenColors.cream, 0.3f); 2 -> mix(GardenColors.dusty, GardenColors.cream, 0.35f); else -> mix(GardenColors.terracotta, GardenColors.rust, 0.3f) }
        // The shelf: favourites in small pots.
        val shelfN = data.shelf.size
        data.shelf.forEachIndexed { i, p ->
            val x = shelf.left + shelf.width * (0.2f + 0.6f * (if (shelfN == 1) 0.5f else i / (shelfN - 1f)))
            list += Placed(p, Offset(x, shelf.top), h * 0.20f, w * 0.06f, potColor(p), true)
        }
        // The busy corner: back row against the wall, then a middle row.
        // Crowded in the left corner, thinning out to the right.
        val back = listOf(0.08f, 0.14f, 0.20f, 0.27f, 0.64f, 0.72f)
        val mid = listOf(0.24f, 0.30f, 0.55f, 0.63f, 0.71f)
        val front = listOf(0.27f, 0.56f, 0.68f)
        val slots = back.map { Triple(it, floorY + h * 0.045f, 0.62f) } + mid.map { Triple(it, floorY + h * 0.13f, 0.8f) } + front.map { Triple(it, h * 0.985f, 1f) }
        data.corner.forEachIndexed { i, p ->
            if (i >= slots.size) return@forEachIndexed
            val (fx, y, depth) = slots[i]
            list += Placed(p, Offset(w * fx, y), h * 0.26f * depth, w * 0.075f * depth, potColor(p), false)
        }
        // The few big plants on the floor.
        // Tallest in the corner, one at the front right below the shelf, a smaller one under the window.
        val big = listOf(Triple(0.13f, 0.975f, 0.62f), Triple(0.87f, 0.985f, 0.48f), Triple(0.42f, 0.95f, 0.30f))
        data.featured.forEachIndexed { i, p ->
            val (fx, fy, fh) = big[i]
            list += Placed(p, Offset(w * fx, h * fy), h * fh, w * (0.2f - i * 0.02f), potColor(p), false)
        }
        if (data.isEmpty && emptyPot) list += Placed(null, Offset(w * 0.45f, h * 0.93f), h * 0.4f, w * 0.15f, GardenColors.terracotta, false)
        placed = list.sortedBy { it.base.y }
    }

    /** The plant under a touch, front-most first. */
    fun hit(o: Offset): GardenPlant? = placed.asReversed().firstOrNull { it.plant != null && it.bounds.inflate(w * 0.01f).contains(o) }?.plant

    /** Plants a finger brushing from [a] to [b] passes through. */
    fun brushed(a: Offset, b: Offset): List<GardenPlant> = placed.filter { pl ->
        pl.plant != null && (0..6).any { k -> val t = k / 6f; pl.bounds.contains(Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)) }
    }.mapNotNull { it.plant }

    val windowPath: Path get() = Path().apply {
        val r = window.width / 2
        moveTo(window.left, window.bottom); lineTo(window.left, window.top + r)
        arcTo(Rect(window.left, window.top, window.right, window.top + 2 * r), 180f, 180f, false)
        lineTo(window.right, window.bottom); close()
    }
}

// --- The sky, behind the window.

private fun skyColors(sky: GardenSky): List<Color> {
    val base = when (sky.time) {
        Garden.TimeOfDay.MORNING -> listOf(0xFFC3D0D6, 0xFFD9DFDC, 0xFFECE2CC)
        Garden.TimeOfDay.DAY -> listOf(0xFFA6BCCB, 0xFFBFD0D8, 0xFFDDE3DF)
        Garden.TimeOfDay.EVENING -> listOf(0xFFB9876A, 0xFFDCA468, 0xFFEFC887)
        Garden.TimeOfDay.NIGHT -> listOf(0xFF1C2640, 0xFF26324F, 0xFF34405C)
    }.map { Color(it) }
    return if (sky.weather == Garden.Weather.CLEAR) base else base.map { mix(it, if (sky.time == Garden.TimeOfDay.NIGHT) Color(0xFF2A3038) else Color(0xFF9EA6AA), 0.45f) }
}

/** The view out of the window. [t] is seconds, for falling rain or snow. */
internal fun DrawScope.drawSky(l: SceneLayout, sky: GardenSky, t: Float, pen: Pen) {
    val win = l.window
    clipPath(l.windowPath) {
        val cols = skyColors(sky)
        drawRect(Brush.verticalGradient(cols, startY = win.top, endY = win.bottom), topLeft = win.topLeft, size = win.size)
        val night = sky.time == Garden.TimeOfDay.NIGHT
        if (sky.weather == Garden.Weather.CLEAR) {
            if (night) {
                val moon = Offset(win.left + win.width * 0.68f, win.top + win.height * 0.26f)
                val r = win.width * 0.07f
                drawCircle(Color(0xFFF2EAD2), r, moon)
                drawCircle(cols[0], r * 0.9f, Offset(moon.x + r * 0.5f, moon.y - r * 0.3f))
                for ((fx, fy) in listOf(0.2f to 0.18f, 0.35f to 0.3f, 0.5f to 0.12f, 0.82f to 0.45f, 0.27f to 0.48f, 0.58f to 0.4f)) {
                    val c = Offset(win.left + win.width * fx, win.top + win.height * fy); val s = win.width * 0.015f
                    drawLine(Color(0xFFF2EAD2), Offset(c.x - s, c.y), Offset(c.x + s, c.y), pen.fine); drawLine(Color(0xFFF2EAD2), Offset(c.x, c.y - s), Offset(c.x, c.y + s), pen.fine)
                }
            } else {
                val fy = when (sky.time) { Garden.TimeOfDay.EVENING -> 0.58f; Garden.TimeOfDay.MORNING -> 0.5f; else -> 0.22f }
                val fx = when (sky.time) { Garden.TimeOfDay.EVENING -> 0.3f; Garden.TimeOfDay.MORNING -> 0.75f; else -> 0.6f }
                val sun = Offset(win.left + win.width * fx, win.top + win.height * fy)
                drawCircle(if (sky.time == Garden.TimeOfDay.EVENING) Color(0xFFF3C27A) else Color(0xFFF6ECD2), win.width * 0.085f, sun, alpha = 0.92f)
                drawCircle(GardenColors.ink.copy(alpha = 0.35f), win.width * 0.085f, sun, style = Stroke(pen.fine))
            }
        } else {
            // Two heavy clouds, puffs outlined like an engraving.
            for ((cx, cy, sc) in listOf(Triple(0.3f, 0.28f, 1f), Triple(0.74f, 0.42f, 0.8f))) {
                val c = Offset(win.left + win.width * cx, win.top + win.height * cy)
                val r = win.width * 0.11f * sc
                val cloud = Path().apply {
                    for ((dx, dy, rr) in listOf(Triple(-1.2f, 0.2f, 0.7f), Triple(-0.5f, -0.25f, 0.95f), Triple(0.35f, -0.1f, 0.85f), Triple(1.1f, 0.25f, 0.65f), Triple(0f, 0.35f, 0.8f)))
                        addOval(Rect(c.x + dx * r - rr * r, c.y + dy * r - rr * r, c.x + dx * r + rr * r, c.y + dy * r + rr * r))
                }
                drawPath(cloud, if (night) Color(0xFF3B4558) else Color(0xFFE9ECEC).copy(alpha = 0.9f))
                drawPath(cloud, GardenColors.ink.copy(alpha = 0.3f), style = Stroke(pen.fine))
                hatch(cloud, cloud.getBounds(), pen.line * 2.2f, pen.fine, 0.14f)
            }
        }
        // Hills, coloured by season.
        val hillFar = when (sky.season) { Garden.Season.SPRING -> Color(0xFFA8B98F); Garden.Season.SUMMER -> Color(0xFF93A78A); Garden.Season.AUTUMN -> Color(0xFFB39A74); Garden.Season.WINTER -> Color(0xFFDFE3E2) }
        val hillNear = when (sky.season) { Garden.Season.SPRING -> mix(GardenColors.sap, Color(0xFFC9D79A), 0.35f); Garden.Season.SUMMER -> GardenColors.sapDeep; Garden.Season.AUTUMN -> mix(GardenColors.rust, GardenColors.ochre, 0.45f); Garden.Season.WINTER -> Color(0xFF8D9592) }
        val far = Path().apply {
            moveTo(win.left - 2, win.bottom); lineTo(win.left - 2, win.top + win.height * 0.66f)
            cubicTo(win.left + win.width * 0.3f, win.top + win.height * 0.52f, win.left + win.width * 0.55f, win.top + win.height * 0.7f, win.right + 2, win.top + win.height * 0.58f)
            lineTo(win.right + 2, win.bottom); close()
        }
        drawPath(far, if (night) Color(0xFF3A4560) else mix(hillFar, cols[2], 0.3f)); drawPath(far, GardenColors.ink.copy(alpha = 0.45f), style = Stroke(pen.fine))
        val near = Path().apply {
            moveTo(win.left - 2, win.bottom)
            var x = win.left - 2f
            while (x <= win.right + 6) { quadraticBezierTo(x + win.width * 0.025f, win.top + win.height * 0.72f - (x * 7 % 5), x + win.width * 0.05f, win.top + win.height * 0.78f); x += win.width * 0.05f }
            lineTo(win.right + 6, win.bottom); close()
        }
        drawPath(near, if (night) Color(0xFF2C3550) else mix(hillNear, cols[2], 0.2f)); drawPath(near, GardenColors.ink.copy(alpha = 0.5f), style = Stroke(pen.fine))
        when (sky.weather) {
            Garden.Weather.RAIN -> {
                val col = if (night) Color(0xFFB4C3D6) else Color(0xFF586D80)
                val step = win.width * 0.06f; val fall = (t * win.height * 0.9f) % (step * 2)
                var x = win.left - step
                while (x < win.right + step) {
                    var y = win.top - step * 2 + fall + (x * 13 % step)
                    while (y < win.bottom) { drawLine(col.copy(alpha = 0.8f), Offset(x, y), Offset(x - step * 0.22f, y + step * 0.75f), pen.line * 0.8f, cap = StrokeCap.Round); y += step * 2 }
                    x += step * 0.62f
                }
            }
            Garden.Weather.SNOW -> for (i in 0 until 26) {
                val x = win.left + (i * 37.3f) % win.width
                val y = win.top + (i * 53.1f + t * win.height * 0.12f + i * 3) % win.height
                drawCircle(Color(0xFFF6F7F5), win.width * 0.009f, Offset(x + sin(t + i) * win.width * 0.012f, y))
            }
            Garden.Weather.CLEAR -> Unit
        }
    }
}

// --- The room.

/**
 * Which part of the room to draw. The living view draws [Backdrop] in a layer of its own that
 * reads no animated state, so it is recorded once and reused; only [Plants] (pots and the swaying
 * plants) redraws each frame. Stills draw [All].
 */
internal enum class RoomPart { All, Backdrop, Plants }

/** [grow] 0..1 brings the plants up from their pots when the Garden opens; staggered by depth. */
internal fun DrawScope.drawRoom(l: SceneLayout, sky: GardenSky, pen: Pen, sway: (String) -> Float, grow: Float = 1f, part: RoomPart = RoomPart.All) {
    if (part != RoomPart.Plants) drawBackdrop(l, sky, pen)
    if (part != RoomPart.Backdrop) drawPlants(l, pen, sway, grow)
}

private fun DrawScope.drawBackdrop(l: SceneLayout, sky: GardenSky, pen: Pen) {
    val (w, h) = l.w to l.h
    // Wall, with the window cut out so the sky shows through.
    clipPath(l.windowPath, clipOp = ClipOp.Difference) {
        drawRect(GardenColors.wall, size = Size(w, l.floorY))
        // Plaster engraved in fine horizontal lines, denser toward the corner's shadow.
        var y = pen.line * 3
        while (y < l.floorY) { drawLine(GardenColors.ink.copy(alpha = 0.05f), Offset(0f, y), Offset(w, y), pen.fine); y += pen.line * 4.5f }
        drawRect(GardenColors.wallShade, size = Size(l.cornerX, l.floorY))
        clipRect(right = l.cornerX) { var x = -l.floorY; while (x < l.cornerX) { drawLine(GardenColors.ink.copy(alpha = 0.18f), Offset(x, l.floorY), Offset(x + l.floorY * 0.4f, 0f), pen.fine); x += pen.line * 2.4f } }
        drawLine(GardenColors.ink.copy(alpha = 0.6f), Offset(l.cornerX, 0f), Offset(l.cornerX, l.floorY), pen.line)
        // Light through the window falls on the wall below it.
        if (sky.time != Garden.TimeOfDay.NIGHT) {
            val glow = if (sky.time == Garden.TimeOfDay.EVENING) Color(0xFFF0A952) else Color(0xFFF6D9A0)
            drawRect(Brush.verticalGradient(listOf(glow.copy(alpha = 0.18f), Color.Transparent), startY = l.sill.bottom, endY = l.floorY), Offset(l.window.left, l.sill.bottom), Size(l.window.width, l.floorY - l.sill.bottom))
        }
    }
    // Skirting board and floorboards.
    drawRect(GardenColors.floor, Offset(0f, l.floorY), Size(w, h - l.floorY))
    var y = l.floorY; var gap = h * 0.035f; var row = 0
    while (y < h) {
        drawLine(GardenColors.ink.copy(alpha = 0.45f), Offset(0f, y), Offset(w, y), pen.fine)
        var x = (row * 37f) % (w * 0.3f)
        while (x < w) { drawLine(GardenColors.ink.copy(alpha = 0.35f), Offset(x, y), Offset(x, y + gap), pen.fine); x += w * 0.3f }
        for (k in 0..2) drawLine(GardenColors.woodDark.copy(alpha = 0.25f), Offset(0f, y + gap * (0.3f + k * 0.2f)), Offset(w, y + gap * (0.3f + k * 0.2f)), pen.fine * 0.7f)
        y += gap; gap *= 1.18f; row++
    }
    val skirting = Rect(0f, l.floorY - h * 0.03f, w, l.floorY)
    drawRect(mix(GardenColors.wood, GardenColors.cream, 0.25f), skirting.topLeft, skirting.size)
    drawLine(GardenColors.ink.copy(alpha = 0.7f), skirting.topLeft, skirting.topRight, pen.line)
    drawLine(GardenColors.ink.copy(alpha = 0.7f), skirting.bottomLeft, skirting.bottomRight, pen.line)
    // A patch of window light on the floor.
    if (sky.time != Garden.TimeOfDay.NIGHT) {
        val patch = Path().apply {
            moveTo(l.window.left + l.window.width * 0.05f, l.floorY + h * 0.01f); lineTo(l.window.right, l.floorY + h * 0.01f)
            lineTo(l.window.right - w * 0.06f, h); lineTo(l.window.left - w * 0.12f, h); close()
        }
        drawPath(patch, (if (sky.time == Garden.TimeOfDay.EVENING) Color(0xFFF0A952) else Color(0xFFF6E6BE)).copy(alpha = if (sky.weather == Garden.Weather.CLEAR) 0.28f else 0.12f))
    }
    // The plate's edge, as on an engraving.
    drawLine(GardenColors.ink.copy(alpha = 0.7f), Offset(0f, h - pen.line / 2), Offset(w, h - pen.line / 2), pen.line)
    windowFrame(l, sky, pen)
    shelf(l, pen)
}

private fun DrawScope.drawPlants(l: SceneLayout, pen: Pen, sway: (String) -> Float, grow: Float) {
    for ((k, p) in l.placed.withIndex()) {
        val soil = pot(p.base, p.potWidth, pen, p.potColor)
        val g = if (grow >= 1f) 1f else ((grow * 1.4f - k * 0.02f).coerceIn(0f, 1f))
        p.plant?.let { gp -> if (g > 0.02f) drawPlant(gp.plant, soil, p.height * (0.35f + 0.65f * g), pen, sway(gp.id)) }
        if (p.plant == null) {
            // The empty garden: a seed-tray label stuck in the soil.
            inkLine(soil, Offset(soil.x + p.potWidth * 0.1f, soil.y - p.potWidth * 0.45f), pen.line, 0.7f)
            val tag = Path().apply { addRect(Rect(soil.x - p.potWidth * 0.05f, soil.y - p.potWidth * 0.62f, soil.x + p.potWidth * 0.3f, soil.y - p.potWidth * 0.42f)) }
            filled(tag, GardenColors.cream, pen.fine)
        }
    }
}

private fun DrawScope.windowFrame(l: SceneLayout, sky: GardenSky, pen: Pen) {
    val win = l.window
    val r = win.width / 2
    val surround = Path().apply {
        val pad = win.width * 0.07f
        moveTo(win.left - pad, win.bottom); lineTo(win.left - pad, win.top + r)
        arcTo(Rect(win.left - pad, win.top - pad, win.right + pad, win.top + 2 * r + pad), 180f, 180f, false)
        lineTo(win.right + pad, win.bottom); lineTo(win.right, win.bottom); lineTo(win.right, win.top + r)
        arcTo(Rect(win.left, win.top, win.right, win.top + 2 * r), 0f, -180f, false)
        lineTo(win.left, win.bottom); close()
    }
    filled(surround, mix(GardenColors.stone, GardenColors.cream, 0.15f), pen.line * 1.4f)
    hatch(surround, surround.getBounds(), pen.line * 2.6f, pen.fine, 0.22f)
    // Glazing bars.
    val bars = Path().apply { moveTo(win.center.x, win.top + 2); lineTo(win.center.x, win.bottom); moveTo(win.left, win.top + win.height * 0.55f); lineTo(win.right, win.top + win.height * 0.55f) }
    drawPath(bars, GardenColors.ink.copy(alpha = 0.85f), style = Stroke(pen.line * 3.2f))
    drawPath(bars, GardenColors.woodDark, style = Stroke(pen.line * 1.8f))
    // The sill.
    val sill = l.sill
    val top = Path().apply { addRect(sill) }
    filled(top, mix(GardenColors.stone, GardenColors.cream, 0.3f), pen.line)
    hatch(top, sill, pen.line * 2f, pen.fine, 0.25f, fromRight = 1f)
    drawRect(GardenColors.ink.copy(alpha = 0.08f), Offset(sill.left + pen.line * 3, sill.bottom), Size(sill.width, sill.height * 0.6f))
    if (sky.season == Garden.Season.WINTER) {
        // Frost gathers in the bottom corners of the panes.
        for (cx in listOf(win.left, win.center.x)) drawPath(Path().apply { moveTo(cx, win.bottom); quadraticBezierTo(cx + win.width * 0.12f, win.bottom - win.height * 0.04f, cx + win.width * 0.22f, win.bottom); close() }, Color.White.copy(alpha = 0.55f))
    }
    if (sky.weather == Garden.Weather.RAIN) for (i in 0..5) {
        val c = Offset(sill.left + sill.width * (0.5f + i * 0.08f), sill.top + sill.height * 0.3f)
        drawOval(mix(GardenColors.dusty, GardenColors.cream, 0.5f), Offset(c.x - sill.height * 0.25f, c.y - sill.height * 0.12f), Size(sill.height * 0.5f, sill.height * 0.24f))
    }
}

private fun DrawScope.shelf(l: SceneLayout, pen: Pen) {
    val s = l.shelf
    val plank = Path().apply { addRect(s) }
    filled(plank, GardenColors.wood, pen.line)
    hatch(plank, s, pen.line * 1.6f, pen.fine, 0.3f, fromRight = 1f)
    for (fx in listOf(0.15f, 0.85f)) {
        val x = s.left + s.width * fx
        val bracket = Path().apply { moveTo(x, s.bottom); lineTo(x, s.bottom + s.height * 3.2f); lineTo(x + s.height * 2.2f * (if (fx < 0.5f) 1 else -1), s.bottom); close() }
        filled(bracket, GardenColors.woodDark, pen.fine)
    }
    // Books lean at the end so even a shelf without favourites feels lived in.
    val bx = s.right - s.width * 0.08f
    for (i in 0..2) {
        val bw = s.height * 1.1f; val bh = s.height * (5f - i * 0.6f)
        val book = Path().apply { addRect(Rect(bx - (i + 1) * bw, s.top - bh, bx - i * bw, s.top)) }
        filled(book, listOf(GardenColors.dusty, GardenColors.rust, GardenColors.olive)[i], pen.fine)
        inkLine(Offset(bx - (i + 0.5f) * bw, s.top - bh * 0.8f), Offset(bx - (i + 0.5f) * bw, s.top - bh * 0.6f), pen.fine, 0.5f)
    }
}

// --- The cat.

/**
 * The resident cat on the sill: sitting and watching the sky by day, curled asleep at night.
 * [t] seconds drives the tail and breathing; [pet] 0–1 is how much it is enjoying being touched.
 */
internal fun DrawScope.drawCat(l: SceneLayout, sky: GardenSky, t: Float, pet: Float, pen: Pen) {
    val box = l.cat
    val s = box.height
    val coat = mix(GardenColors.stone, GardenColors.woodDark, 0.35f)
    val belly = mix(GardenColors.cream, GardenColors.stone, 0.3f)
    val base = Offset(box.left + box.width * 0.45f, box.bottom)
    val breathe = 1f + sin(t * 1.6f) * 0.012f
    if (sky.time == Garden.TimeOfDay.NIGHT) {
        // Curled loaf, head tucked, tail wrapped round.
        val body = Path().apply { addOval(Rect(base.x - s * 0.42f, base.y - s * 0.36f * breathe, base.x + s * 0.42f, base.y)) }
        filled(body, coat, pen.line)
        hatch(body, body.getBounds(), pen.line * 2.2f, pen.fine, 0.3f)
        val head = Path().apply { addOval(Rect(base.x - s * 0.46f, base.y - s * 0.3f, base.x - s * 0.12f, base.y - s * 0.02f)) }
        filled(head, coat, pen.line)
        for (dx in listOf(-0.42f, -0.24f)) {
            val ear = Path().apply { moveTo(base.x + s * dx, base.y - s * 0.24f); lineTo(base.x + s * (dx + 0.04f), base.y - s * (0.36f + pet * 0.04f)); lineTo(base.x + s * (dx + 0.1f), base.y - s * 0.26f); close() }
            filled(ear, coat, pen.fine)
        }
        inkLine(Offset(base.x - s * 0.36f, base.y - s * 0.16f), Offset(base.x - s * 0.3f, base.y - s * 0.15f), pen.fine)
        val tail = Path().apply { moveTo(base.x + s * 0.38f, base.y - s * 0.08f); quadraticBezierTo(base.x + s * 0.1f, base.y + s * 0.04f, base.x - s * (0.2f + pet * 0.05f), base.y - s * 0.03f) }
        drawPath(tail, coat, style = Stroke(s * 0.08f, cap = StrokeCap.Round)); ink(tail, pen.fine)
        if (pet > 0.05f) zzz(Offset(base.x - s * 0.5f, base.y - s * 0.45f), s, pet, pen) else zzz(Offset(base.x - s * 0.5f, base.y - s * 0.45f), s, 0.4f + 0.2f * sin(t * 0.8f), pen)
        return
    }
    // Sitting in profile, facing the window.
    val swish = sin(t * 0.9f) * 10f + pet * sin(t * 6f) * 12f
    val tail = Path().apply {
        val start = Offset(base.x + s * 0.22f, base.y - s * 0.06f)
        moveTo(start.x, start.y)
        cubicTo(start.x + s * 0.2f, start.y + s * 0.05f, start.x + s * 0.18f + swish * s * 0.004f, start.y + s * 0.35f, start.x + s * 0.06f + swish * s * 0.01f, start.y + s * 0.5f)
    }
    drawPath(tail, coat, style = Stroke(s * 0.075f, cap = StrokeCap.Round)); ink(tail, pen.fine)
    val body = Path().apply {
        moveTo(base.x - s * 0.24f, base.y)
        cubicTo(base.x - s * 0.3f, base.y - s * 0.45f * breathe, base.x - s * 0.05f, base.y - s * 0.72f, base.x + s * 0.06f, base.y - s * 0.66f)
        cubicTo(base.x + s * 0.24f, base.y - s * 0.55f, base.x + s * 0.32f, base.y - s * 0.2f, base.x + s * 0.26f, base.y)
        close()
    }
    filled(body, coat, pen.line)
    hatch(body, body.getBounds(), pen.line * 2.2f, pen.fine, 0.3f)
    // Tabby stripes.
    for (i in 0..3) {
        val y = base.y - s * (0.18f + i * 0.12f)
        val stripe = Path().apply { moveTo(base.x + s * 0.04f, y); quadraticBezierTo(base.x + s * 0.2f, y + s * 0.03f, base.x + s * 0.26f - i * s * 0.02f, y + s * 0.08f) }
        ink(stripe, pen.line * 0.9f, 0.55f)
    }
    val chest = Path().apply { moveTo(base.x - s * 0.24f, base.y); quadraticBezierTo(base.x - s * 0.3f, base.y - s * 0.32f, base.x - s * 0.14f, base.y - s * 0.55f); lineTo(base.x - s * 0.08f, base.y); close() }
    drawPath(chest, belly)
    // Head, turned up toward the sky; pet makes it tilt and close its eyes.
    val tilt = pet * 8f
    val hc = Offset(base.x - s * 0.14f, base.y - s * 0.78f)
    val hr = s * 0.17f
    rotate(-12f + tilt, pivot = hc) {
        for (dx in listOf(-0.7f, 0.25f)) {
            val ear = Path().apply { moveTo(hc.x + hr * dx, hc.y - hr * 0.6f); lineTo(hc.x + hr * (dx + 0.2f), hc.y - hr * (1.5f + pet * 0.15f)); lineTo(hc.x + hr * (dx + 0.55f), hc.y - hr * 0.75f); close() }
            filled(ear, coat, pen.line * 0.9f)
            drawPath(Path().apply { moveTo(hc.x + hr * (dx + 0.15f), hc.y - hr * 0.75f); lineTo(hc.x + hr * (dx + 0.22f), hc.y - hr * 1.25f); lineTo(hc.x + hr * (dx + 0.4f), hc.y - hr * 0.8f); close() }, GardenColors.rose.copy(alpha = 0.6f))
        }
        val head = Path().apply { addOval(Rect(hc.x - hr, hc.y - hr * 0.85f, hc.x + hr, hc.y + hr * 0.85f)) }
        filled(head, coat, pen.line)
        val muzzle = Path().apply { addOval(Rect(hc.x - hr * 1.15f, hc.y - hr * 0.05f, hc.x - hr * 0.45f, hc.y + hr * 0.55f)) }
        drawPath(muzzle, belly); ink(muzzle, pen.fine, 0.5f)
        drawCircle(GardenColors.rose, hr * 0.1f, Offset(hc.x - hr * 1.05f, hc.y + hr * 0.12f))
        // Closed while being petted, and a slow blink every few seconds.
        val blink = t > 0f && (t % 4.7f) < 0.16f
        if (pet > 0.3f || blink) inkLine(Offset(hc.x - hr * 0.55f, hc.y - hr * 0.2f), Offset(hc.x - hr * 0.25f, hc.y - hr * 0.25f), pen.line)
        else { drawCircle(GardenColors.ink, hr * 0.11f, Offset(hc.x - hr * 0.4f, hc.y - hr * 0.22f)); drawCircle(GardenColors.olive, hr * 0.05f, Offset(hc.x - hr * 0.43f, hc.y - hr * 0.25f)) }
        for (k in 0..2) inkLine(Offset(hc.x - hr * 0.9f, hc.y + hr * 0.3f), Offset(hc.x - hr * 1.6f, hc.y + hr * (0.15f + k * 0.15f)), pen.fine * 0.8f, 0.55f)
    }
    if (pet > 0.05f) purr(Offset(hc.x + hr * 1.4f, hc.y), s, pet, t, pen)
}

private fun DrawScope.purr(c: Offset, s: Float, pet: Float, t: Float, pen: Pen) {
    for (i in 0..2) {
        val r = s * (0.06f + i * 0.05f) * (0.8f + 0.2f * sin(t * 8f + i))
        drawArc(GardenColors.ink.copy(alpha = 0.45f * pet), -40f, 80f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(pen.fine))
    }
}

private fun DrawScope.zzz(c: Offset, s: Float, a: Float, pen: Pen) {
    for (i in 0..2) {
        val o = Offset(c.x - i * s * 0.08f, c.y - i * s * 0.1f); val z = s * (0.05f + i * 0.015f)
        val p = Path().apply { moveTo(o.x, o.y); lineTo(o.x + z, o.y); lineTo(o.x, o.y + z); lineTo(o.x + z, o.y + z) }
        drawPath(p, GardenColors.ink.copy(alpha = 0.5f * a.coerceIn(0f, 1f)), style = Stroke(pen.fine, cap = StrokeCap.Round))
    }
}

/** A sway that rings down like a stem let go: degrees at [t] seconds after a touch. */
internal fun swayAt(t: Float, strength: Float = 9f): Float = if (t < 0f || t > 2.4f) 0f else (strength * kotlin.math.exp(-t * 2.2f) * sin(t * 2 * PI.toFloat() * 1.6f))
