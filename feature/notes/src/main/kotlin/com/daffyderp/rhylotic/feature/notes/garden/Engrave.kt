package com.daffyderp.rhylotic.feature.notes.garden

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import com.daffyderp.rhylotic.core.model.garden.Garden
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Turns the Garden's drawn corner into an engraved plate (DESIGN.md, Phase 2 showpiece).
 *
 * The scene's luminance is read as relief: its gradient gives a pseudo-normal, lit from where the
 * light comes at this hour. The lit tone decides the engraving: parallel lines that run along the
 * form (perpendicular to the gradient) and swell where it is darker, a second crossing set in the
 * shadows, stipple in flat mid-tones, ink on the contours, all over a watercolour wash of the
 * scene's own colours that pools darker at edges and is tinted by the hour's light.
 *
 * The same algorithm exists twice: as an AGSL render effect (Android 13+, live, under 2 ms on the
 * GPU) and in Kotlin over a bitmap (screenshots, previews and older Android, as a still).
 */
internal data class EngraveLight(
    /** Direction the light comes from, in screen space (y down), unit length. */
    val dx: Float,
    val dy: Float,
    /** The light's colour: gold mornings, plain noon, amber evenings, cool lamplight at night. */
    val tint: Color,
) {
    companion object {
        fun at(time: Garden.TimeOfDay): EngraveLight = when (time) {
            Garden.TimeOfDay.MORNING -> EngraveLight(0.62f, -0.78f, Color(0xFFFFF4E0))
            Garden.TimeOfDay.DAY -> EngraveLight(0.15f, -0.99f, Color(0xFFFFFCF6))
            Garden.TimeOfDay.EVENING -> EngraveLight(-0.70f, -0.71f, Color(0xFFFFE6C8))
            Garden.TimeOfDay.NIGHT -> EngraveLight(-0.35f, -0.94f, Color(0xFFD9DCEA))
        }
    }
}

/** Engraving line pitch in px: about 1.25dp, fine enough to read as tone at arm's length. */
internal fun engravePitch(density: Float) = (1.25f * density).coerceAtLeast(2.2f)

internal val EngraveInk = Color(0xFF2A2219)
internal val EngravePaper = Color(0xFFF4EEDF)

@RequiresApi(33)
internal object EngraveShader {
    private const val SRC = """
        uniform shader scene;
        uniform float pitch;
        uniform float2 light;
        layout(color) uniform half4 tint;
        layout(color) uniform half4 paper;
        layout(color) uniform half4 inkC;

        float lum(half4 c) { return dot(float3(c.rgb), float3(0.299, 0.587, 0.114)); }
        float hash(float2 q) { q = fract(q * float2(123.34, 456.21)); q += dot(q, q + 45.32); return fract(q.x * q.y); }
        float noise(float2 q) {
            float2 i = floor(q); float2 f = fract(q); f = f * f * (3.0 - 2.0 * f);
            return mix(mix(hash(i), hash(i + float2(1, 0)), f.x), mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), f.x), f.y);
        }
        float band(float u, float width) {
            float d = abs(fract(u) - 0.5);
            float w = width * 0.5;
            return 1.0 - smoothstep(w - 0.09, w + 0.09, d);
        }
        half4 main(float2 xy) {
            half4 c = scene.eval(xy);
            float o = 1.5;
            float tl = lum(scene.eval(xy + float2(-o, -o))); float tc = lum(scene.eval(xy + float2(0, -o))); float tr = lum(scene.eval(xy + float2(o, -o)));
            float ml = lum(scene.eval(xy + float2(-o, 0)));                                                  float mr = lum(scene.eval(xy + float2(o, 0)));
            float bl = lum(scene.eval(xy + float2(-o, o)));  float bc = lum(scene.eval(xy + float2(0, o)));  float br = lum(scene.eval(xy + float2(o, o)));
            float gx = (tr + 2.0 * mr + br) - (tl + 2.0 * ml + bl);
            float gy = (bl + 2.0 * bc + br) - (tl + 2.0 * tc + tr);
            float mag = sqrt(gx * gx + gy * gy);
            float L = lum(c);
            float3 n = normalize(float3(-gx * 2.0, -gy * 2.0, 1.0));
            float lit = clamp(dot(n, normalize(float3(light, 0.9))), 0.0, 1.0);
            float tone = clamp(L * (0.80 + 0.32 * lit), 0.0, 1.0);

            float2 form = mag > 0.0001 ? float2(-gy, gx) / mag : float2(0.7071, -0.7071);
            float2 dir = normalize(mix(float2(0.7071, -0.7071), form, smoothstep(0.04, 0.30, mag)));
            float2 across = float2(-dir.y, dir.x);
            float wobble = noise(xy * 0.021) * 0.65;
            float dark = 1.0 - tone;
            float lines = band(dot(xy, across) / pitch + wobble, dark * 0.58) * step(0.22, dark);
            float2 dir2 = float2(dir.x * 0.342 - dir.y * 0.940, dir.x * 0.940 + dir.y * 0.342);
            float2 across2 = float2(-dir2.y, dir2.x);
            float cross = band(dot(xy, across2) / pitch + wobble * 0.7, (0.38 - tone) * 1.4) * step(tone, 0.38);

            float2 sq = xy / (pitch * 1.05);
            float h = hash(floor(sq));
            float dotR = length(fract(sq) - 0.5);
            float stipple = step(h, (0.66 - tone) * 0.6) * (1.0 - smoothstep(0.12, 0.22, dotR)) * (1.0 - smoothstep(0.03, 0.12, mag));

            float edge = smoothstep(0.28, 0.75, mag);
            float inkAmt = clamp(max(max(lines * 0.70, cross * 0.80), max(edge * 0.85, stipple * 0.5)), 0.0, 1.0);

            float3 wash = mix(float3(paper.rgb), float3(c.rgb), 0.72);
            wash *= 1.0 - 0.13 * smoothstep(0.05, 0.32, mag);
            wash = mix(wash, float3(paper.rgb), noise(xy * 0.0075) * 0.16);
            wash *= float3(tint.rgb);
            float3 outC = mix(wash, float3(inkC.rgb), inkAmt * 0.82);
            return half4(half3(outC), 1.0);
        }
    """

    fun effect(pitch: Float, light: EngraveLight): RenderEffect {
        val shader = RuntimeShader(SRC).apply {
            setFloatUniform("pitch", pitch)
            setFloatUniform("light", light.dx, light.dy)
            setColorUniform("tint", light.tint.toArgb())
            setColorUniform("paper", EngravePaper.toArgb())
            setColorUniform("inkC", EngraveInk.toArgb())
        }
        return RenderEffect.createRuntimeShaderEffect(shader, "scene")
    }
}

/** True where the live GPU engraving can run. */
internal val gpuEngraving: Boolean get() = Build.VERSION.SDK_INT >= 33 && Build.FINGERPRINT != "robolectric"

/** The same engraving on the CPU, for a still. Mirrors [EngraveShader] step for step. */
internal fun engraveBitmap(src: android.graphics.Bitmap, pitch: Float, light: EngraveLight): ImageBitmap {
    val w = src.width; val h = src.height
    val px = IntArray(w * h)
    src.getPixels(px, 0, w, 0, 0, w, h)
    val lum = FloatArray(w * h)
    for (i in px.indices) {
        val c = px[i]
        lum[i] = (((c shr 16) and 255) * 0.299f + ((c shr 8) and 255) * 0.587f + (c and 255) * 0.114f) / 255f
    }
    fun l(x: Int, y: Int) = lum[y.coerceIn(0, h - 1) * w + x.coerceIn(0, w - 1)]
    val out = IntArray(w * h)
    val paper = EngravePaper; val ink = EngraveInk; val tint = light.tint
    val ln = sqrt(light.dx * light.dx + light.dy * light.dy + 0.81f)
    val lx = light.dx / ln; val ly = light.dy / ln; val lz = 0.9f / ln
    for (y in 0 until h) for (x in 0 until w) {
        // The shader samples 1.5px away; on the CPU the nearest pixels stand in.
        val tl = l(x - 1, y - 1); val tc = l(x, y - 1); val tr = l(x + 1, y - 1)
        val ml = l(x - 1, y); val mr = l(x + 1, y)
        val bl = l(x - 1, y + 1); val bc = l(x, y + 1); val br = l(x + 1, y + 1)
        val gx = ((tr + 2 * mr + br) - (tl + 2 * ml + bl)) * 1.5f
        val gy = ((bl + 2 * bc + br) - (tl + 2 * tc + tr)) * 1.5f
        val mag = sqrt(gx * gx + gy * gy)
        val L = lum[y * w + x]
        var nx = -gx * 2f; var ny = -gy * 2f; var nz = 1f
        val nl = sqrt(nx * nx + ny * ny + nz * nz); nx /= nl; ny /= nl; nz /= nl
        val lit = (nx * lx + ny * ly + nz * lz).coerceIn(0f, 1f)
        val tone = (L * (0.80f + 0.32f * lit)).coerceIn(0f, 1f)

        val fx = if (mag > 0.0001f) -gy / mag else 0.7071f
        val fy = if (mag > 0.0001f) gx / mag else -0.7071f
        val k = smooth(0.04f, 0.30f, mag)
        var dx = 0.7071f + (fx - 0.7071f) * k; var dy = -0.7071f + (fy + 0.7071f) * k
        val dl = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f); dx /= dl; dy /= dl
        val ax = -dy; val ay = dx
        val xf = x.toFloat(); val yf = y.toFloat()
        val wobble = noise(xf * 0.021f, yf * 0.021f) * 0.65f
        val dark = 1f - tone
        val lines = band((xf * ax + yf * ay) / pitch + wobble, dark * 0.58f) * (if (dark >= 0.22f) 1f else 0f)
        val d2x = dx * 0.342f - dy * 0.940f; val d2y = dx * 0.940f + dy * 0.342f
        val cross = if (tone <= 0.38f) band((xf * -d2y + yf * d2x) / pitch + wobble * 0.7f, (0.38f - tone) * 1.4f) else 0f

        val sx = xf / (pitch * 1.05f); val sy = yf / (pitch * 1.05f)
        val hsh = hash(floor(sx), floor(sy))
        val fxx = sx - floor(sx) - 0.5f; val fyy = sy - floor(sy) - 0.5f
        val dotR = sqrt(fxx * fxx + fyy * fyy)
        val stipple = (if (hsh <= (0.66f - tone) * 0.6f) 1f else 0f) * (1f - smooth(0.12f, 0.22f, dotR)) * (1f - smooth(0.03f, 0.12f, mag))

        val edge = smooth(0.28f, 0.75f, mag)
        val inkAmt = maxOf(maxOf(lines * 0.70f, cross * 0.80f), maxOf(edge * 0.85f, stipple * 0.5f)).coerceIn(0f, 1f)

        val c = px[y * w + x]
        val cr = ((c shr 16) and 255) / 255f; val cg = ((c shr 8) and 255) / 255f; val cb = (c and 255) / 255f
        val pool = 1f - 0.13f * smooth(0.05f, 0.32f, mag)
        val blot = noise(xf * 0.0075f, yf * 0.0075f) * 0.16f
        fun channel(p: Float, s: Float, t: Float, i: Float): Int {
            var v = (p + (s - p) * 0.72f) * pool
            v += (p - v) * blot
            v *= t
            v += (i - v) * inkAmt * 0.82f
            return (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt()
        }
        out[y * w + x] = (255 shl 24) or (channel(paper.red, cr, tint.red, ink.red) shl 16) or
            (channel(paper.green, cg, tint.green, ink.green) shl 8) or channel(paper.blue, cb, tint.blue, ink.blue)
    }
    return android.graphics.Bitmap.createBitmap(out, w, h, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun smooth(e0: Float, e1: Float, x: Float): Float { val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }
private fun fract(v: Float) = v - floor(v)
private fun hash(x: Float, y: Float): Float {
    var qx = fract(x * 123.34f); var qy = fract(y * 456.21f)
    val d = qx * (qx + 45.32f) + qy * (qy + 45.32f)
    qx += d; qy += d
    return fract(qx * qy)
}
private fun noise(x: Float, y: Float): Float {
    val ix = floor(x); val iy = floor(y)
    var fx = x - ix; var fy = y - iy
    fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy)
    val a = hash(ix, iy); val b = hash(ix + 1, iy); val c = hash(ix, iy + 1); val d = hash(ix + 1, iy + 1)
    return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy
}
private fun band(u: Float, width: Float): Float {
    val d = abs(fract(u) - 0.5f)
    val w = width * 0.5f
    return 1f - smooth(w - 0.09f, w + 0.09f, d)
}
