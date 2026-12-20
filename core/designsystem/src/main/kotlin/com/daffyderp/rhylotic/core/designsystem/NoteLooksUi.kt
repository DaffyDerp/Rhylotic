package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.NoteAppearance
import com.daffyderp.rhylotic.core.model.NoteStatus
import com.daffyderp.rhylotic.core.model.NoteTint

/**
 * A curated colour's shade in [p]: its hue, darkened (light themes) or lightened (dark themes) just
 * as far as it takes to reach 3:1 against the page, the raised card and the canvas (DESIGN.md §3:
 * marks that are not text). Worked out, not hand-picked, so every theme (and any theme added later)
 * gets a shade that reads.
 */
fun NoteTint.shade(p: RhyPalette): Color = shadeCache.getOrPut(p.name + ":" + key) {
    val base = Color(argb)
    val surfaces = listOf(p.page, p.raised, p.canvas)
    val toward = if (p.dark) Color.White else Color.Black
    var c = base
    var t = 0f
    while (t <= 1f && surfaces.any { Contrast.ratio(c, it) < TINT_CONTRAST }) { t += 0.02f; c = lerp(base, toward, t) }
    c
}

/** A soft wash of the colour for a pill or a well under ink text (ink keeps its 4.5:1 on it). */
fun NoteTint.wash(p: RhyPalette): Color = shade(p).copy(alpha = if (p.dark) 0.24f else 0.15f).compositeOver(p.raised)

/** A little over 3:1, so rounding in the arithmetic never lands a shade just under it. */
const val TINT_CONTRAST = 3.1

private val shadeCache = java.util.concurrent.ConcurrentHashMap<String, Color>()

/** The Rhylotic Line glyph for an icon name kept in a note's front matter or a folder (NoteIcons.KEYS). */
fun noteIcon(key: String?): ImageVector? = when (key) {
    "note" -> RhyIcons.Note; "folder" -> RhyIcons.Folder; "book" -> RhyIcons.Book; "quill" -> RhyIcons.Quill
    "pen" -> RhyIcons.Pen; "lightbulb" -> RhyIcons.Lightbulb; "star" -> RhyIcons.Star; "heart" -> RhyIcons.Heart
    "sprout" -> RhyIcons.Sprout; "home" -> RhyIcons.Home; "briefcase" -> RhyIcons.Briefcase; "calendar" -> RhyIcons.Calendar
    "tasks" -> RhyIcons.Tasks; "bell" -> RhyIcons.Bell; "flag" -> RhyIcons.Flag; "clock" -> RhyIcons.Clock
    "globe" -> RhyIcons.Globe; "plane" -> RhyIcons.Plane; "camera" -> RhyIcons.Camera; "image" -> RhyIcons.Image
    "music" -> RhyIcons.Music; "coffee" -> RhyIcons.Coffee; "chart" -> RhyIcons.Chart; "code" -> RhyIcons.Code
    "math" -> RhyIcons.Math; "quote" -> RhyIcons.Quote; "key" -> RhyIcons.Key; "archive" -> RhyIcons.Archive
    "collections" -> RhyIcons.Collections; "sketch" -> RhyIcons.Sketch
    else -> null
}

/** An icon name in words, for TalkBack ("Icon: lightbulb"). */
fun noteIconLabel(key: String): String = key.replaceFirstChar { it.uppercase() }

/**
 * A note's or folder's mark: its icon in its colour (ink-soft when it has only an icon), or a
 * coloured dot when it has only a colour. Nothing at all when it has neither.
 */
@Composable
fun LookMark(icon: String?, color: String?, modifier: Modifier = Modifier, size: Dp = 18.dp, fallback: ImageVector? = null) {
    val p = Rhy.palette
    val tint = NoteTint.of(color)
    val glyph = noteIcon(icon) ?: fallback
    val shade = tint?.shade(p)
    // Tagged "look:<icon>:<colour>" (what it shows), for tests and the device flows.
    val tagged = modifier.testTag("look:${if (noteIcon(icon) != null) icon else ""}:${tint?.key.orEmpty()}")
    when {
        glyph != null -> Icon(glyph, contentDescription = null, tint = shade ?: p.inkSoft, modifier = tagged.size(size))
        shade != null -> Box(tagged.size(size), contentAlignment = Alignment.Center) { Box(Modifier.size(size * 0.5f).background(shade, RhyShapes.pill)) }
    }
}

/**
 * A status label as it shows on a card: small capitals in ink on a wash of its colour, a dot of
 * the colour before it (the wash alone is too faint to tell Draft from Revising at a glance).
 */
@Composable
fun StatusPill(status: String, modifier: Modifier = Modifier) {
    val p = Rhy.palette
    val tint = remember(status) { NoteStatus.tint(status) }
    Row(
        modifier.background(tint.wash(p), RhyShapes.pill).padding(start = 7.dp, end = 9.dp, top = 2.dp, bottom = 2.dp).semantics { contentDescription = "Status: $status" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(tint.shade(p), RhyShapes.pill))
        Text(status.uppercase(), style = Rhy.type.meta, color = p.ink, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 5.dp))
    }
}

/**
 * One note's own appearance over the app's (More → Appearance): its reading face, size and line
 * spacing, how wide its page is, and the paper under it. Read and Write both draw their words from
 * [Rhy.type]`.reading` and [Rhy.spacing]`.readingWidth`, and the note's [RhyScaffold] draws
 * [LocalNotePaper], so providing them here changes both.
 */
@Composable
fun NoteAppearanceScope(appearance: NoteAppearance, content: @Composable () -> Unit) {
    // Always the same provider (with the app's own values when the note has none): switching between
    // a plain and a styled note must not change the composition's shape, or what is inside loses its state.
    val baseType = Rhy.type
    val baseSpacing = Rhy.spacing
    val type = remember(appearance, baseType) {
        if (appearance.isDefault) return@remember baseType
        val t = appearance.font?.let { rhyType(it.family()) } ?: baseType
        val k = appearance.scale
        val lines = appearance.lineSpacing?.factor ?: 1f
        t.copy(reading = t.reading.copy(fontSize = t.reading.fontSize * k, lineHeight = t.reading.lineHeight * k * lines))
    }
    // Narrow narrows the page on a phone too (where the measure is the screen): to 84% of the window.
    val screen = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
    val spacing = remember(appearance, baseSpacing, screen) {
        if (appearance.isDefault) return@remember baseSpacing
        val w = appearance.width ?: com.daffyderp.rhylotic.core.model.PageWidth.NORMAL
        val measure = if (w == com.daffyderp.rhylotic.core.model.PageWidth.NARROW) minOf(baseSpacing.readingWidth * w.factor, screen * 0.84f) else baseSpacing.readingWidth * w.factor
        baseSpacing.copy(readingWidth = measure)
    }
    CompositionLocalProvider(LocalRhyType provides type, LocalSpacing provides spacing, LocalNotePaper provides (appearance.paper ?: com.daffyderp.rhylotic.core.model.NotePaper.NONE), content = content)
}
