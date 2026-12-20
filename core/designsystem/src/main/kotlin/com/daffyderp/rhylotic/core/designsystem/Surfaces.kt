package com.daffyderp.rhylotic.core.designsystem

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.random.Random

/**
 * Paper grain (DESIGN.md §4). Luminance-only noise with a faint horizontal fibre, at the
 * palette's strength. On Android 13+ it is an AGSL shader computed on the GPU; elsewhere, and in
 * previews and screenshot tests, it is a pre-baked tile. Either way it costs one textured draw
 * per frame, well under 1 ms.
 */
fun Modifier.paperGrain(palette: RhyPalette, vignette: Boolean = true): Modifier = composed {
    val inspection = LocalInspectionMode.current
    drawWithCache {
        val brush: Brush? = if (palette.grain <= 0f) null
        else if (!inspection && Build.VERSION.SDK_INT >= 33) GrainShader.brush(palette.grain, palette.dark)
        else GrainTile.brush(palette.grain, palette.dark)
        val shade = if (vignette && palette.vignette > 0f) Brush.radialGradient(
            0f to Color.Transparent,
            0.62f to Color.Transparent,
            1f to Color.Black.copy(alpha = palette.vignette),
            center = Offset(size.width / 2f, size.height * 0.42f),
            radius = max(size.width, size.height) * 0.78f,
        ) else null
        // Lamplight: a soft pool of amber light falling from above, under the vignette.
        val lamp = if (vignette && palette.glow > 0f) Brush.radialGradient(
            0f to palette.glowColor.copy(alpha = palette.glow),
            0.45f to palette.glowColor.copy(alpha = palette.glow * 0.35f),
            1f to Color.Transparent,
            center = Offset(size.width * 0.5f, -size.height * 0.05f),
            radius = max(size.width, size.height) * 0.75f,
        ) else null
        onDrawBehind {
            if (lamp != null) drawRect(lamp)
            if (brush != null) drawRect(brush)
            if (shade != null) drawRect(shade)
        }
    }
}

/** The window canvas: background colour, grain, and the vignette and lamp glow where the theme has them. */
@Composable
fun RhyCanvas(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = Rhy.palette
    Box(modifier.background(p.canvas).paperGrain(p), content = content)
}

/**
 * A raised surface (DESIGN.md §3): in light themes a soft two-layer shadow in warm brown, in dark
 * themes a luminous top edge and a faint accent rim. Never a grey outline.
 */
fun Modifier.raisedSurface(
    palette: RhyPalette,
    shape: Shape = RhyShapes.card,
    color: Color = palette.raised,
    lifted: Boolean = false,
): Modifier = if (!palette.dark) {
    this
        .shadow(
            elevation = if (lifted) 14.dp else 6.dp,
            shape = shape,
            ambientColor = palette.shadow.copy(alpha = 0.10f),
            spotColor = palette.shadow.copy(alpha = if (lifted) 0.30f else 0.20f),
        )
        .background(color, shape)
} else {
    this
        .background(color, shape)
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                0f to palette.edgeLight.copy(alpha = palette.edgeLight.alpha * if (lifted) 1.8f else 1f),
                0.35f to palette.accent.copy(alpha = 0.06f),
                1f to palette.accent.copy(alpha = 0.03f),
            ),
            shape = shape,
        )
}

/**
 * A raised card lying on other cards (the New note fan's hand): [raisedSurface]'s look, plus what a
 * card overlapping a card needs to read as its own. A fine edge all round (warm brown in light
 * themes, never grey; the luminous top edge in dark ones) and a soft shadow drawn into the canvas
 * under it, so it shows on a tilted layer and in every renderer, where an elevation shadow can be
 * lost. Light themes get the drawn shadow instead of the elevation one, not on top of it.
 */
fun Modifier.stackedCardSurface(
    palette: RhyPalette,
    shape: Shape = RhyShapes.card,
    color: Color = palette.raised,
): Modifier {
    val shadowed = this.drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val path = androidx.compose.ui.graphics.Path().apply { addOutline(outline) }.asAndroidPath()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            val shade = if (palette.dark) palette.shadow.copy(alpha = 0.55f) else palette.shadow.copy(alpha = 0.26f)
            setShadowLayer(StackedShadowBlur.toPx(), 0f, StackedShadowDrop.toPx(), shade.toArgb())
        }
        onDrawBehind { drawIntoCanvas { it.nativeCanvas.drawPath(path, paint) } }
    }
    return if (!palette.dark) {
        shadowed
            .background(color, shape)
            .border(StackedEdge, palette.shadow.copy(alpha = 0.24f), shape)
    } else {
        shadowed.raisedSurface(palette, shape, color, lifted = true)
    }
}

/** A stacked card's edge, its shadow's softness and how far the shadow falls. */
private val StackedEdge = 0.75.dp
private val StackedShadowBlur = 9.dp
private val StackedShadowDrop = 2.dp

/** A recessed well for fields, tracks and unselected chips. */
fun Modifier.sunkenSurface(palette: RhyPalette, shape: Shape = RhyShapes.control): Modifier =
    background(palette.sunken, shape)

@RequiresApi(33)
private object GrainShader {
    private const val SRC = """
        uniform float amount;
        uniform float darkTheme;
        float hash(float2 p) {
            p = fract(p * float2(443.897, 441.423));
            p += dot(p, p.yx + 19.19);
            return fract((p.x + p.y) * p.x);
        }
        half4 main(float2 xy) {
            float n = hash(floor(xy)) * 0.86 + hash(floor(xy * float2(0.02, 1.0))) * 0.14;
            float v = (n - 0.5) * 2.0;
            float a = abs(v) * amount * (darkTheme > 0.5 ? 1.2 : 1.0);
            half3 c = v > 0.0 ? half3(1.0) : half3(0.0);
            return half4(c * a, a);
        }
    """
    private val cache = HashMap<Pair<Float, Boolean>, ShaderBrush>()

    /** Compiling AGSL takes tens of ms; [RhyWarmup] does it off the main thread at launch. */
    @Volatile private var compiled: RuntimeShader? = null
    fun compile(): RuntimeShader = compiled ?: synchronized(this) { compiled ?: RuntimeShader(SRC).also { compiled = it } }

    fun brush(amount: Float, dark: Boolean): ShaderBrush = synchronized(cache) { cache.getOrPut(amount to dark) {
        // Each strength needs its own uniforms; the first is the warmed shader itself.
        val shader = (if (cache.isEmpty()) compile() else RuntimeShader(SRC)).apply {
            setFloatUniform("amount", amount * 1.6f)
            setFloatUniform("darkTheme", if (dark) 1f else 0f)
        }
        ShaderBrush(shader)
    } }
}

@androidx.annotation.RequiresApi(33)
internal fun warmGrain() { GrainShader.compile() }

/** A 128px noise tile, generated once per strength, repeated across the surface. */
private object GrainTile {
    private const val SIZE = 128
    private val cache = HashMap<Pair<Float, Boolean>, ShaderBrush>()

    fun brush(amount: Float, dark: Boolean): ShaderBrush = cache.getOrPut(amount to dark) {
        ShaderBrush(ImageShader(tile(amount, dark), TileMode.Repeated, TileMode.Repeated))
    }

    private fun tile(amount: Float, dark: Boolean): ImageBitmap {
        val rnd = Random(0x5eed)
        val fibre = FloatArray(SIZE) { rnd.nextFloat() }
        val px = IntArray(SIZE * SIZE)
        val strength = amount * 1.6f * if (dark) 1.2f else 1f
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val n = rnd.nextFloat() * 0.86f + fibre[(y + x / 48) % SIZE] * 0.14f
            val v = (n - 0.5f) * 2f
            val a = (kotlin.math.abs(v) * strength * 255f).toInt().coerceIn(0, 255)
            val c = if (v > 0f) 0xFFFFFF else 0x000000
            px[y * SIZE + x] = (a shl 24) or c
        }
        val bmp = android.graphics.Bitmap.createBitmap(px, SIZE, SIZE, android.graphics.Bitmap.Config.ARGB_8888)
        return bmp.asImageBitmap()
    }
}
