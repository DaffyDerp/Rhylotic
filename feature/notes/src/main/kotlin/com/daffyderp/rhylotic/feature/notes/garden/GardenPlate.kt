package com.daffyderp.rhylotic.feature.notes.garden

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.paperGrain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sin

/**
 * The Garden's corner as a mounted plate: a deckled sheet of rag paper with a gilt rule around
 * the print. On the dark themes it hangs in a pool of lamplight, never a hard rectangle on the
 * dark ground (DESIGN.md, Phase 2).
 */
@Composable
internal fun GardenPlate(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = Rhy.palette
    val deckle = remember { DeckleShape }
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind {
                if (p.dark) drawRect(Brush.radialGradient(
                    listOf(p.gilt.copy(alpha = 0.20f), p.gilt.copy(alpha = 0.06f), Color.Transparent),
                    center = Offset(size.width / 2, size.height * 0.45f), radius = size.maxDimension * 0.75f,
                ))
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .shadow(if (p.dark) 18.dp else 8.dp, deckle, ambientColor = Color.Black.copy(alpha = 0.25f), spotColor = Color.Black.copy(alpha = if (p.dark) 0.7f else 0.25f))
                .clip(deckle)
                .background(EngravePaper)
                .paperGrain(com.daffyderp.rhylotic.core.designsystem.PaperPalette, vignette = false)
                .padding(11.dp),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        // The gilt rule just outside the print, then a hairline inside it.
                        drawRect(GardenGilt, topLeft = Offset(-4.dp.toPx(), -4.dp.toPx()), size = Size(size.width + 8.dp.toPx(), size.height + 8.dp.toPx()), style = Stroke(1.2.dp.toPx()))
                    },
                content = content,
            )
        }
    }
}

private val GardenGilt = Color(0xFFA27A32)

/** Rag paper torn, not cut: each edge wanders a little, the same way every time. */
private val DeckleShape = GenericShape { size, _ ->
    val step = 6f
    fun wobble(i: Int, seed: Float) = (sin(i * 1.7f + seed) * 0.9f + sin(i * 0.53f + seed * 2f) * 0.8f + sin(i * 3.1f + seed) * 0.3f)
    moveTo(0f, 0f)
    var x = 0f; var i = 0
    while (x < size.width) { lineTo(x, wobble(i++, 1f)); x += step }
    var y = 0f; i = 0
    while (y < size.height) { lineTo(size.width - 1.5f - wobble(i++, 2f), y); y += step }
    x = size.width; i = 0
    while (x > 0f) { lineTo(x, size.height - 1.5f - wobble(i++, 3f)); x -= step }
    y = size.height; i = 0
    while (y > 0f) { lineTo(wobble(i++, 4f), y); y -= step }
    close()
}

/**
 * The scene, engraved. Live on the GPU where it can be; elsewhere drawn once to a bitmap and
 * engraved on the CPU (synchronously in previews and screenshots, in the background on a phone).
 */
@Composable
internal fun EngravedScene(
    size: Size,
    light: EngraveLight,
    stillKey: Any,
    modifier: Modifier = Modifier,
    drawStill: DrawScope.() -> Unit,
    live: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val pitch = engravePitch(density.density)
    if (gpuEngraving) {
        val effect = remember(pitch, light) { EngraveShader.effect(pitch, light).asComposeRenderEffect() }
        Box(modifier.fillMaxSize().graphicsLayer { renderEffect = effect; clip = true }, content = live)
        return
    }
    val inspection = LocalInspectionMode.current
    val still: ImageBitmap? = if (inspection) remember(size, light, stillKey) { renderEngraved(size, density, pitch, light, drawStill) }
    else {
        val state by produceState<ImageBitmap?>(null, size, light, stillKey) {
            value = withContext(Dispatchers.Default) { renderEngraved(size, density, pitch, light, drawStill) }
        }
        state
    }
    if (still != null) Image(still, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = modifier.fillMaxSize())
    else Box(modifier.fillMaxSize(), content = live)
}

private fun renderEngraved(size: Size, density: Density, pitch: Float, light: EngraveLight, draw: DrawScope.() -> Unit): ImageBitmap? {
    val w = size.width.toInt(); val h = size.height.toInt()
    if (w <= 0 || h <= 0) return null
    val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = androidx.compose.ui.graphics.Canvas(bmp.asImageBitmap())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, canvas, size) { draw() }
    return engraveBitmap(bmp, pitch, light)
}
