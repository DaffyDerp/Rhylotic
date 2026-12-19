package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle

/**
 * The Rhylotic wordmark (DESIGN.md §5): the name in Literata at display size, with a small forest
 * leaf where the dot of the i would be. Drawn from live text, so it follows the font scale and
 * stays crisp at any size; TalkBack reads it as "Rhylotic".
 */
@Composable
fun RhyWordmark(modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current) {
    val p = Rhy.palette
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val leaf = remember { Path() }
    // Display sizes are already large: past 1.3× the system text size they only crowd the screen.
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, minOf(density.fontScale, 1.3f))) {
    Text(
        DOTLESS,
        style = style,
        maxLines = 1,
        onTextLayout = { layout = it },
        modifier = modifier
            .clearAndSetSemantics { contentDescription = "Rhylotic"; heading() }
            .drawWithContent {
                drawContent()
                val l = layout ?: return@drawWithContent
                val box = l.getBoundingBox(DOT_INDEX)
                val xHeightTop = l.getLineTop(0) + (l.getLineBaseline(0) - l.getLineTop(0)) * 0.30f
                val size = box.width * 0.95f
                val cx = box.center.x + size * 0.12f
                val cy = xHeightTop - size * 0.38f
                leaf.reset()
                leaf.moveTo(cx - size * 0.5f, cy + size * 0.18f)
                leaf.cubicTo(cx - size * 0.3f, cy - size * 0.35f, cx + size * 0.2f, cy - size * 0.45f, cx + size * 0.55f, cy - size * 0.30f)
                leaf.cubicTo(cx + size * 0.35f, cy + size * 0.20f, cx - size * 0.1f, cy + size * 0.35f, cx - size * 0.5f, cy + size * 0.18f)
                leaf.close()
                rotate(-8f, Offset(cx, cy)) {
                    drawPath(leaf, p.forest)
                    drawLine(
                        if (p.dark) p.canvas else p.page,
                        Offset(cx - size * 0.38f, cy + size * 0.12f), Offset(cx + size * 0.42f, cy - size * 0.25f),
                        strokeWidth = size * 0.07f,
                    )
                }
            },
    )
    }
}

/** "Rhylotic" with a dotless i, so the leaf can take the dot's place. */
private const val DOTLESS = "Rhylot\u0131c"
private const val DOT_INDEX = 6

