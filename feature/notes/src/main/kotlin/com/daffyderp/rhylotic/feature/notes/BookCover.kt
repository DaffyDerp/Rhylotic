package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyFonts
import com.daffyderp.rhylotic.core.designsystem.paperGrain

/**
 * A typographic book jacket for an item with no picture (DESIGN.md, Phase 2). The title chooses,
 * the same way every time, one of four jackets set in Literata: a banded paperback, gilt on cloth,
 * a modernist geometric, or a herbarium label. Never a single letter on a tint.
 */
@Composable
internal fun BookCover(title: String, byline: String?, modifier: Modifier = Modifier, corner: Dp = 4.dp) {
    val seed = title.trim().lowercase().hashCode()
    val cloth = Cloths[seed.mod(Cloths.size)]
    val style = (seed ushr 8).mod(4)
    val shape = RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = corner, bottomEnd = corner)
    // The jacket is artwork; its title is also set below it in real text that follows the font
    // size. So the lettering on the jacket keeps its designed size and never breaks mid-word.
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, 1f)) {
    BoxWithConstraints(
        modifier
            .shadow(5.dp, shape, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.3f))
            .clip(shape)
            .clearAndSetSemantics { },
    ) {
        val small = maxWidth < 90.dp
        // A thumbnail's jacket is all design and no words: text that small would only be noise.
        val tiny = maxWidth < 64.dp
        val name = title.trim().ifEmpty { "Untitled" }
        // Shorter titles set larger; long ones step down so they always fit.
        val size = (if (small) 11f else 21f - (name.length - 10).coerceIn(0, 30) * 0.28f).sp
        val shown = if (tiny) "" else name
        when (style) {
            0 -> Banded(shown, byline, cloth, size, small)
            1 -> GiltCloth(shown, byline, cloth, size, small)
            2 -> Modernist(shown, byline, cloth, size, small, seed)
            else -> Herbarium(shown, byline, cloth, size, small)
        }
        // The spine's crease and a faint sheen across the board, so it reads as an object.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent), endX = size.toPx() * 0 + this.size.width * 0.07f))
            drawRect(Color.White.copy(alpha = 0.10f), topLeft = Offset(this.size.width * 0.07f, 0f), size = Size(1.2f, this.size.height))
            drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.07f), Color.Transparent, Color.Black.copy(alpha = 0.06f)), start = Offset.Zero, end = Offset(this.size.width, this.size.height)))
        }
    }
    }
}

private val Cream = Color(0xFFF2EADA)
private val Gilt = Color(0xFFC9A45C)

/** Bookcloth colours: deep, slightly dusty, like a library's bindings. */
private val Cloths = listOf(
    Color(0xFF6E2A2E), Color(0xFF2E4A3B), Color(0xFF2F3E56), Color(0xFF9A7436),
    Color(0xFF5B3752), Color(0xFF2C5A5A), Color(0xFF3A3530), Color(0xFF8C4B2E),
)

@Composable
private fun Banded(title: String, byline: String?, cloth: Color, size: androidx.compose.ui.unit.TextUnit, small: Boolean) {
    Column(Modifier.fillMaxSize().background(cloth)) {
        Box(Modifier.fillMaxWidth().weight(0.22f))
        Column(
            Modifier.fillMaxWidth().weight(0.56f).background(Cream).paperGrain(com.daffyderp.rhylotic.core.designsystem.PaperPalette, vignette = false)
                .padding(horizontal = if (small) 4.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (small) 2.dp else 6.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (title.isNotEmpty()) CoverTitle(title, style = Rhy.type.display.copy(fontSize = size, lineHeight = size * 1.12f, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal, letterSpacing = (-0.01).em),
                color = Color(0xFF1D1A15), textAlign = TextAlign.Center, maxLines = if (small) 3 else 4, overflow = TextOverflow.Ellipsis)
            if (!small && !byline.isNullOrBlank()) Text(byline, style = Rhy.type.meta.copy(fontSize = 9.5.sp), color = cloth, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.fillMaxWidth().weight(0.22f), contentAlignment = Alignment.Center) {
            if (!small) Leaf(Cream.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun GiltCloth(title: String, byline: String?, cloth: Color, size: androidx.compose.ui.unit.TextUnit, small: Boolean) {
    Box(
        Modifier.fillMaxSize().background(cloth).drawWithContent {
            // Bookcloth weave, then a gilt double rule inset from the edge.
            var x = -size.toPx() * 0 - this.size.height
            val step = 3.dp.toPx()
            while (x < this.size.width) { drawLine(Color.Black.copy(alpha = 0.07f), Offset(x, this.size.height), Offset(x + this.size.height, 0f), 1f); x += step }
            val i = (if (small) 4 else 8).dp.toPx()
            drawRect(Gilt, Offset(i, i), Size(this.size.width - 2 * i, this.size.height - 2 * i), style = Stroke(1.2.dp.toPx()))
            val j = i + 3.dp.toPx()
            drawRect(Gilt.copy(alpha = 0.7f), Offset(j, j), Size(this.size.width - 2 * j, this.size.height - 2 * j), style = Stroke(0.5.dp.toPx()))
            drawContent()
        }.padding(horizontal = if (small) 7.dp else 16.dp, vertical = if (small) 8.dp else 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (small) 2.dp else 8.dp)) {
            if (title.isNotEmpty()) CoverTitle(title.uppercase(), style = Rhy.type.display.copy(fontSize = size * 0.78f, lineHeight = size * 0.95f, fontWeight = FontWeight.Normal, letterSpacing = 0.08.em),
                color = Gilt, textAlign = TextAlign.Center, maxLines = if (small) 3 else 5, overflow = TextOverflow.Ellipsis)
            if (!small) Text("\u2766", style = Rhy.type.display.copy(fontSize = 14.sp, lineHeight = 16.sp), color = Gilt)
            if (!small && !byline.isNullOrBlank()) Text(byline, style = Rhy.type.caption.copy(fontSize = 11.sp, lineHeight = 14.sp), color = Gilt.copy(alpha = 0.85f), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Modernist(title: String, byline: String?, cloth: Color, size: androidx.compose.ui.unit.TextUnit, small: Boolean, seed: Int) {
    val accent = lerp(cloth, Cream, 0.15f)
    Box(
        Modifier.fillMaxSize().background(Cream).paperGrain(com.daffyderp.rhylotic.core.designsystem.PaperPalette, vignette = false).drawWithContent {
            val w = this.size.width; val h = this.size.height
            when ((seed ushr 12).mod(3)) {
                0 -> drawCircle(accent, w * 0.42f, Offset(w * 0.62f, h * 0.34f))
                1 -> for (k in 0 until 5) drawRect(accent.copy(alpha = 1f - k * 0.16f), Offset(0f, h * (0.08f + k * 0.1f)), Size(w * (0.9f - k * 0.12f), h * 0.055f))
                else -> { drawArc(accent, 180f, 180f, true, Offset(-w * 0.2f, h * 0.05f), Size(w * 1.4f, w * 1.4f)); drawCircle(Color(0xFF1D1A15), w * 0.06f, Offset(w * 0.74f, h * 0.2f)) }
            }
            drawContent()
        }.padding(if (small) 5.dp else 12.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (title.isNotEmpty()) CoverTitle(title, style = Rhy.type.display.copy(fontSize = size, lineHeight = size * 1.05f, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em, fontFamily = RhyFonts.LiterataTitle),
                color = Color(0xFF1D1A15), maxLines = if (small) 3 else 4, overflow = TextOverflow.Ellipsis)
            if (!small && !byline.isNullOrBlank()) Text(byline, style = Rhy.type.meta.copy(fontSize = 9.5.sp), color = cloth, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Herbarium(title: String, byline: String?, cloth: Color, size: androidx.compose.ui.unit.TextUnit, small: Boolean) {
    val board = lerp(cloth, Cream, 0.78f)
    Box(Modifier.fillMaxSize().background(board).paperGrain(com.daffyderp.rhylotic.core.designsystem.PaperPalette, vignette = false), contentAlignment = Alignment.Center) {
        // A pressed sprig above a pasted label, as on a herbarium sheet.
        if (!small) Box(Modifier.fillMaxSize().padding(top = 14.dp), contentAlignment = Alignment.TopCenter) { Sprig(lerp(cloth, Color.Black, 0.1f)) }
        if (title.isNotEmpty()) Column(
            Modifier.fillMaxWidth().padding(horizontal = if (small) 4.dp else 10.dp).padding(top = if (small) 0.dp else 46.dp)
                .background(Cream, RoundedCornerShape(2.dp)).drawWithContent { drawContent(); drawRect(cloth.copy(alpha = 0.6f), style = Stroke(0.8.dp.toPx())) }
                .padding(horizontal = 6.dp, vertical = if (small) 3.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (title.isNotEmpty()) CoverTitle(title, style = Rhy.type.caption.copy(fontSize = size * 0.8f, lineHeight = size * 0.98f), color = Color(0xFF1D1A15), textAlign = TextAlign.Center, maxLines = if (small) 3 else 3, overflow = TextOverflow.Ellipsis)
            if (!small && !byline.isNullOrBlank()) Text(byline, style = Rhy.type.meta.copy(fontSize = 9.sp), color = cloth, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun Leaf(color: Color) {
    Canvas(Modifier.padding(4.dp).fillMaxWidth(0.16f).fillMaxSize(0.5f)) {
        val w = size.width; val h = size.height
        val p = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.1f, h * 0.7f); cubicTo(w * 0.2f, h * 0.1f, w * 0.7f, h * 0.0f, w * 0.95f, h * 0.2f)
            cubicTo(w * 0.8f, h * 0.75f, w * 0.4f, h * 0.95f, w * 0.1f, h * 0.7f); close()
        }
        drawPath(p, color)
    }
}

@Composable
private fun Sprig(color: Color) {
    Canvas(Modifier.fillMaxWidth(0.5f).fillMaxSize(0.3f)) {
        val w = size.width; val h = size.height
        drawLine(color, Offset(w * 0.5f, h), Offset(w * 0.5f, h * 0.05f), 1.4f)
        for (k in 0 until 4) {
            val y = h * (0.82f - k * 0.2f)
            for (side in listOf(-1f, 1f)) {
                val p = androidx.compose.ui.graphics.Path().apply {
                    moveTo(w * 0.5f, y); cubicTo(w * (0.5f + side * 0.12f), y - h * 0.18f, w * (0.5f + side * 0.32f), y - h * 0.14f, w * (0.5f + side * 0.36f), y - h * 0.06f)
                    cubicTo(w * (0.5f + side * 0.26f), y + h * 0.02f, w * (0.5f + side * 0.1f), y + h * 0.02f, w * 0.5f, y); close()
                }
                drawPath(p, color.copy(alpha = 0.85f))
            }
        }
    }
}


/**
 * A cover's title: shrunk (to no less than 55%) until its longest word fits the cover's width, so a
 * word is never broken across lines ("MIDDLEMAR / CH"); only then may the words wrap.
 */
@Composable
private fun CoverTitle(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    color: Color,
    textAlign: TextAlign = TextAlign.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    modifier: Modifier = Modifier,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val room = constraints.maxWidth
        val fitted = androidx.compose.runtime.remember(text, style, room) { fitLongestWord(text, style, room) { s -> measurer.measure(s.first, style = s.second, maxLines = 1, softWrap = false).size.width } }
        Text(text, style = fitted, color = color, textAlign = textAlign, maxLines = maxLines, overflow = overflow)
    }
}

/** [style] scaled down just enough that the widest word of [text] is at most [room] px wide (floor 55%). */
internal fun fitLongestWord(text: String, style: androidx.compose.ui.text.TextStyle, room: Int, widthOf: (Pair<String, androidx.compose.ui.text.TextStyle>) -> Int): androidx.compose.ui.text.TextStyle {
    if (room <= 0 || room == androidx.compose.ui.unit.Constraints.Infinity) return style
    val longest = text.split(Regex("\\s+")).filter { it.isNotEmpty() }.maxByOrNull { widthOf(it to style) } ?: return style
    val w = widthOf(longest to style)
    if (w <= room) return style
    val k = (room.toFloat() / w * 0.98f).coerceAtLeast(0.55f)
    return style.copy(fontSize = style.fontSize * k, lineHeight = if (style.lineHeight != androidx.compose.ui.unit.TextUnit.Unspecified) style.lineHeight * k else style.lineHeight)
}
