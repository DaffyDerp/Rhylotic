package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import com.daffyderp.rhylotic.core.model.NotePaper
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** The paper a note asked for (More → Appearance… → Paper), read by the note's [RhyScaffold]. */
val LocalNotePaper = staticCompositionLocalOf { NotePaper.NONE }

/**
 * A note's paper texture (DESIGN.md §4): marks in the theme's own ink, at most [strength] opaque, in
 * a tile computed once per paper, theme and density and repeated behind the page. Laid: fine ribs
 * every 4 dp with chain lines every 120 dp, each chain shadowed as real laid paper is. Cotton: soft
 * mottling with stray fibres. The strength is capped per theme so that ink and inkSoft text keep 4.5:1
 * over the darkest mark.
 */
object NotePaperTexture {
    /** How strong the darkest mark may be, before a theme's own cap. */
    const val BASE_STRENGTH = 0.06f

    /** The strongest mark this theme allows: [BASE_STRENGTH], or less where text would lose 4.5:1. */
    fun strength(p: RhyPalette): Float {
        var a = BASE_STRENGTH
        while (a > 0f && listOf(p.page, p.canvas).any { bg -> val mark = p.ink.copy(alpha = a).compositeOver(bg); listOf(p.ink, p.inkSoft).any { Contrast.ratio(it, mark) < Contrast.TEXT } }) a -= 0.005f
        return a.coerceAtLeast(0f)
    }

    /** The tile's size in pixels at [dp] pixels per dp. */
    fun tileSize(paper: NotePaper, dp: Float): Pair<Int, Int> = when (paper) {
        NotePaper.LAID -> (120 * dp).roundToInt().coerceAtLeast(8) to (48 * dp).roundToInt().coerceAtLeast(8)
        NotePaper.COTTON -> (128 * dp).roundToInt().coerceAtLeast(8) to (128 * dp).roundToInt().coerceAtLeast(8)
        NotePaper.NONE -> 1 to 1
    }

    /** Each pixel's share of the strongest mark, 0..1, row by row; the tile repeats seamlessly. */
    fun coverage(paper: NotePaper, dp: Float): FloatArray {
        val (w, h) = tileSize(paper, dp)
        val out = FloatArray(w * h)
        when (paper) {
            NotePaper.NONE -> Unit
            NotePaper.LAID -> laid(out, w, h, dp)
            NotePaper.COTTON -> cotton(out, w, h, dp)
        }
        return out
    }

    private fun laid(out: FloatArray, w: Int, h: Int, dp: Float) {
        val rnd = Random(7)
        val pitch = h / 12f
        // The ribs: one soft line each 4 dp, each a little stronger or weaker, as a mould leaves them.
        val ribs = FloatArray(12) { 0.38f + rnd.nextFloat() * 0.22f }
        for (y in 0 until h) {
            val pos = y / pitch
            val i = floor(pos).toInt()
            val d = minOf(pos - i, i + 1 - pos) * pitch / dp // dp from the nearest rib
            val rib = ribs[Math.floorMod(if (pos - i < 0.5f) i else i + 1, 12)]
            val ribCover = if (d < 0.6f) rib * (1f - d / 0.6f) else 0f
            for (x in 0 until w) out[y * w + x] = ribCover
        }
        // The chain line at the tile's left edge, with its faint shadow either side.
        for (x in 0 until w) {
            val d = minOf(x, w - x) / dp
            val chain = when { d < 0.7f -> 0.95f; d < 7f -> 0.22f * (1f - d / 7f); else -> 0f }
            if (chain > 0f) for (y in 0 until h) { val k = y * w + x; out[k] = maxOf(out[k], chain) }
        }
    }

    private fun cotton(out: FloatArray, w: Int, h: Int, dp: Float) {
        val rnd = Random(11)
        // Mottling: smooth value noise on a wrapping lattice, two octaves.
        fun lattice(n: Int): Array<FloatArray> = Array(n) { FloatArray(n) { rnd.nextFloat() } }
        val coarse = lattice(6)
        val fine = lattice(14)
        fun noise(g: Array<FloatArray>, u: Float, v: Float): Float {
            val n = g.size
            val x = u * n; val y = v * n
            val x0 = floor(x).toInt(); val y0 = floor(y).toInt()
            val fx = x - x0; val fy = y - y0
            fun at(i: Int, j: Int) = g[Math.floorMod(j, n)][Math.floorMod(i, n)]
            fun s(t: Float) = t * t * (3 - 2 * t)
            val a = at(x0, y0) + (at(x0 + 1, y0) - at(x0, y0)) * s(fx)
            val b = at(x0, y0 + 1) + (at(x0 + 1, y0 + 1) - at(x0, y0 + 1)) * s(fx)
            return a + (b - a) * s(fy)
        }
        for (y in 0 until h) for (x in 0 until w) {
            val u = x.toFloat() / w; val v = y.toFloat() / h
            val m = 0.65f * noise(coarse, u, v) + 0.35f * noise(fine, u, v)
            out[y * w + x] = (m - 0.45f).coerceAtLeast(0f) * 0.75f
        }
        // Fibres: short, gently curving hairs, wrapping round the tile's edges.
        repeat(46) {
            var px = rnd.nextFloat() * w
            var py = rnd.nextFloat() * h
            var angle = rnd.nextFloat() * 2 * PI.toFloat()
            val bend = (rnd.nextFloat() - 0.5f) * 0.16f
            val len = (6 + rnd.nextFloat() * 14) * dp
            val strength = 0.55f + rnd.nextFloat() * 0.45f
            var t = 0f
            while (t < len) {
                val xi = Math.floorMod(px.roundToInt(), w)
                val yi = Math.floorMod(py.roundToInt(), h)
                val k = yi * w + xi
                out[k] = maxOf(out[k], strength)
                px += cos(angle); py += sin(angle); angle += bend / dp
                t += 1f
            }
        }
    }

    private val tiles = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()

    /** The tile as a bitmap in [p]'s ink, cached. */
    fun tile(paper: NotePaper, p: RhyPalette, dp: Float): android.graphics.Bitmap = tiles.getOrPut("${paper.key}:${p.name}:${p.ink.toArgb()}:$dp") {
        val (w, h) = tileSize(paper, dp)
        val cover = coverage(paper, dp)
        val max = strength(p)
        val rgb = p.ink.toArgb() and 0xFFFFFF
        val px = IntArray(w * h) { i -> (((cover[i].coerceIn(0f, 1f) * max) * 255).roundToInt() shl 24) or rgb }
        android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888)
    }
}

/**
 * Draws the note's paper behind what follows (the page's words), when the note asked for one. The
 * node is tagged `note-paper-<key>` so tests can see which paper a note is on.
 */
fun Modifier.notePaper(paper: NotePaper, palette: RhyPalette): Modifier = if (paper == NotePaper.NONE) this else composed {
    val dp = LocalDensity.current.density
    testTag("note-paper-${paper.key}").drawWithCache {
        val bmp = NotePaperTexture.tile(paper, palette, dp).asImageBitmap()
        val brush = ShaderBrush(ImageShader(bmp, TileMode.Repeated, TileMode.Repeated))
        onDrawBehind { drawRect(brush) }
    }
}

/** For tests: the darkest a page gets under [paper] in [p] (the strongest mark over the page). */
fun NotePaperTexture.darkestPage(p: RhyPalette, bg: Color = p.page): Color = p.ink.copy(alpha = strength(p)).compositeOver(bg)
