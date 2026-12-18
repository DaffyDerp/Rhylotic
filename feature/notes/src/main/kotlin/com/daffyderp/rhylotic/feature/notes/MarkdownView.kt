package com.daffyderp.rhylotic.feature.notes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.RhyFonts

/** Block-level pieces of a Markdown document, produced by [parseBlocks]. */
internal sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    /** [line] is the 0-based source line, so a checkbox tap edits exactly the line it was parsed from. */
    data class ListItem(val text: String, val depth: Int, val marker: String, val checked: Boolean?, val line: Int) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val text: String) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
    /** An image on its own line: `![alt](att:id)` or `![alt](https://…)`. */
    data class Image(val alt: String, val target: String) : MdBlock
    data object Rule : MdBlock
}

private val imageLineRe = Regex("""^!\[([^\]\n]*)]\(([^)\s]+)\)$""")
private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
private val listRe = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(\\[([ xX])]\\s+)?(.*)$")

internal fun parseBlocks(md: String): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    val lines = sourceLines(md)
    var i = 0
    // Front matter (from imported notes) is metadata, not text.
    if (lines.firstOrNull()?.trim() == "---") {
        val end = lines.drop(1).indexOfFirst { it.trim() == "---" }
        if (end >= 0) i = end + 2
    }
    val para = StringBuilder()
    fun flush() { if (para.isNotBlank()) out += MdBlock.Paragraph(para.toString().trim()); para.clear() }
    while (i < lines.size) {
        val line = lines[i]
        val t = line.trim()
        when {
            t.startsWith("```") || t.startsWith("~~~") -> {
                flush()
                val fence = t.take(3)
                val code = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(fence)) { code.appendLine(lines[i]); i++ }
                out += MdBlock.Code(code.toString().trimEnd())
            }
            t.isEmpty() -> flush()
            t == "---" || t == "***" || t == "___" -> { flush(); out += MdBlock.Rule }
            headingRe.matches(t) -> {
                flush()
                val m = headingRe.find(t)!!
                out += MdBlock.Heading(m.groupValues[1].length, m.groupValues[2])
            }
            t.startsWith("|") -> {
                flush()
                val rows = mutableListOf<List<String>>()
                while (i < lines.size && lines[i].trim().startsWith("|")) {
                    val cells = lines[i].trim().trim('|').split("|").map { it.trim() }
                    if (!cells.all { it.matches(Regex(":?-{2,}:?")) }) rows += cells
                    i++
                }
                out += MdBlock.Table(rows)
                continue
            }
            listRe.matches(line) -> {
                flush()
                val m = listRe.find(line)!!
                val depth = m.groupValues[1].replace("\t", "    ").length / 2
                val box = m.groupValues[4]
                out += MdBlock.ListItem(
                    text = m.groupValues[5],
                    depth = depth,
                    marker = m.groupValues[2],
                    checked = if (m.groupValues[3].isEmpty()) null else box.equals("x", ignoreCase = true),
                    line = i,
                )
            }
            t.startsWith(">") -> { flush(); out += MdBlock.Quote(t.removePrefix(">").trim()) }
            imageLineRe.matches(t) -> {
                flush()
                val m = imageLineRe.find(t)!!
                out += MdBlock.Image(m.groupValues[1], m.groupValues[2])
            }
            else -> { if (para.isNotEmpty()) para.append(' '); para.append(t) }
        }
        i++
    }
    flush()
    return out
}

private val inlineRe = Regex(
    """\[\[([^\]|\n]+)(?:\|([^\]\n]+))?]]|!?\[([^\]\n]*)]\(([^)\s]+)\)|\*\*([^*\n]+)\*\*|__([^_\n]+)__|\*([^*\n]+)\*|_([^_\n]+)_|`([^`\n]+)`|~~([^~\n]+)~~""",
)

/** Inline Markdown to an AnnotatedString with tappable wiki links and URLs. */
internal fun inline(
    text: String,
    linkColor: Color,
    codeBg: Color,
    onWikiLink: (String) -> Unit,
    openUrl: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    var last = 0
    val linkStyle = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
    for (m in inlineRe.findAll(text)) {
        append(text.substring(last, m.range.first))
        val g = m.groupValues
        when {
            g[1].isNotEmpty() -> {
                val target = g[1].substringBefore('#').trim()
                withLink(LinkAnnotation.Clickable("wiki:$target", linkStyle) { onWikiLink(target) }) {
                    append(g[2].ifEmpty { g[1] })
                }
            }
            g[4].isNotEmpty() -> {
                val url = g[4]
                withLink(LinkAnnotation.Clickable("url:$url", linkStyle) { openUrl(url) }) { append(g[3].ifEmpty { url }) }
            }
            g[5].isNotEmpty() || g[6].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g[5] + g[6]) }
            g[7].isNotEmpty() || g[8].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[7] + g[8]) }
            g[9].isNotEmpty() -> withStyle(SpanStyle(fontFamily = RhyFonts.PlexMono, background = codeBg)) { append(" ${g[9]} ") }
            g[10].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(g[10]) }
        }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

/** The one way source is split into lines, shared by the parser and [toggleTaskAtLine]. */
internal fun sourceLines(md: String): List<String> = md.replace("\r\n", "\n").split("\n")

@Composable
internal fun MarkdownView(
    md: String,
    onWikiLink: (String) -> Unit,
    /** Called with the source line of the tapped checkbox. */
    onToggleTask: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(md) { parseBlocks(md) }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val uri = LocalUriHandler.current
    val attachments = LocalAttachments.current
    val open: (String) -> Unit = { url ->
        if (url.startsWith("att:")) attachments?.open(url.removePrefix("att:")) else runCatching { uri.openUri(url) }
    }
    fun ann(t: String) = inline(t, colors.primary, colors.surfaceContainerHigh, onWikiLink, open)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (b in blocks) {
            when (b) {
                is MdBlock.Heading -> Text(
                    ann(b.text),
                    style = when (b.level) { 1 -> type.headlineMedium; 2 -> type.headlineSmall; 3 -> type.titleLarge; else -> type.titleMedium },
                    modifier = Modifier.padding(top = if (b.level <= 2) 8.dp else 4.dp).semantics { heading() },
                )
                is MdBlock.Paragraph -> Text(ann(b.text), style = type.bodyLarge)
                is MdBlock.ListItem -> {
                    Row(Modifier.padding(start = (b.depth * 18).dp), verticalAlignment = if (b.checked != null) Alignment.CenterVertically else Alignment.Top) {
                        if (b.checked != null) {
                            // Default Checkbox keeps its 48dp touch target; it is not shrunk.
                            androidx.compose.material3.Checkbox(
                                checked = b.checked,
                                onCheckedChange = { onToggleTask(b.line) },
                            )
                        } else {
                            Text(
                                if (b.marker.first().isDigit()) b.marker else "•",
                                style = type.bodyLarge,
                                color = colors.secondary,
                                modifier = Modifier.width(22.dp),
                            )
                        }
                        Text(
                            ann(b.text),
                            style = type.bodyLarge.let { if (b.checked == true) it.copy(color = colors.onSurfaceVariant, textDecoration = TextDecoration.LineThrough) else it },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MdBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(colors.tertiary, MaterialTheme.shapes.extraSmall))
                    Text(ann(b.text), style = type.bodyLarge.copy(fontStyle = FontStyle.Italic), color = colors.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp))
                }
                is MdBlock.Code -> Text(
                    b.text,
                    style = type.bodyMedium.copy(fontFamily = RhyFonts.PlexMono),
                    modifier = Modifier.fillMaxWidth().background(colors.surfaceContainerHigh, MaterialTheme.shapes.small)
                        .horizontalScroll(rememberScrollState()).padding(12.dp),
                )
                is MdBlock.Table -> Column(
                    Modifier.horizontalScroll(rememberScrollState())
                        .clip(MaterialTheme.shapes.small)
                        .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.small),
                ) {
                    b.rows.forEachIndexed { r, row ->
                        Row(Modifier.background(if (r == 0) colors.surfaceContainer else Color.Transparent)) {
                            row.forEach { cell ->
                                Text(
                                    ann(cell),
                                    style = if (r == 0) type.titleSmall else type.bodyMedium,
                                    modifier = Modifier.widthIn(min = 96.dp, max = 220.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                        if (r < b.rows.lastIndex) HorizontalDivider(color = colors.outlineVariant)
                    }
                }
                MdBlock.Rule -> HorizontalDivider(Modifier.padding(vertical = 8.dp), color = colors.outlineVariant)
                is MdBlock.Image -> NoteImage(b, attachments)
            }
        }
    }
}

private val taskLineRe = Regex("""^(\s*(?:[-*+]|\d+[.)])\s+\[)([ xX])(])""")

/**
 * Flips the checkbox on source [line] (as reported by [MdBlock.ListItem.line]).
 * Because the line comes from the same parse that drew the checkbox, a tap can
 * never hit a checkbox-like line inside code or front matter.
 */
internal fun toggleTaskAtLine(md: String, line: Int): String {
    val lines = sourceLines(md).toMutableList()
    if (line !in lines.indices) return md
    val m = taskLineRe.find(lines[line]) ?: return md
    lines[line] = m.groupValues[1] + (if (m.groupValues[2] == " ") "x" else " ") + m.groupValues[3] + lines[line].substring(m.range.last + 1)
    return lines.joinToString("\n")
}


/** Lets the renderer reach attachment files without depending on the data layer. */
interface AttachmentResolver {
    fun file(id: String): java.io.File?
    fun open(id: String)
}

val LocalAttachments = androidx.compose.runtime.staticCompositionLocalOf<AttachmentResolver?> { null }

/**
 * Largest edge an attachment image is decoded at: sharp on any phone screen
 * while keeping one decoded picture well under 10 MB of memory.
 */
private const val IMAGE_MAX_PX = 1600

private sealed interface ImageLoad {
    data object Loading : ImageLoad
    data class Loaded(val bitmap: androidx.compose.ui.graphics.ImageBitmap) : ImageLoad
    data object Missing : ImageLoad
}

@Composable
private fun NoteImage(block: MdBlock.Image, attachments: AttachmentResolver?) {
    val colors = MaterialTheme.colorScheme
    val id = block.target.removePrefix("att:").takeIf { block.target.startsWith("att:") }
    fun load(): ImageLoad = id?.let { attachments?.file(it) }?.let(::decodeSampled)?.let { ImageLoad.Loaded(it) } ?: ImageLoad.Missing
    // Previews and screenshots decode at once so they show the real picture; the app decodes off the main thread.
    val inspection = androidx.compose.ui.platform.LocalInspectionMode.current
    val state = androidx.compose.runtime.produceState(initialValue = if (inspection) load() else ImageLoad.Loading, id) {
        if (value == ImageLoad.Loading) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { load() }
    }.value
    when (state) {
        ImageLoad.Loading -> Unit // nothing yet: avoids flashing the "missing" placeholder
        is ImageLoad.Loaded -> androidx.compose.foundation.Image(
            bitmap = state.bitmap,
            contentDescription = block.alt.ifBlank { "Image" },
            contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium),
        )
        // Missing file, or a web image (Rhylotic never loads from the network).
        ImageLoad.Missing -> Text(
            "🖼 " + block.alt.ifBlank { if (id == null) block.target else "Image" },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().background(colors.surfaceContainer, MaterialTheme.shapes.small).padding(12.dp),
        )
    }
}

private fun decodeSampled(file: java.io.File): androidx.compose.ui.graphics.ImageBitmap? {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= IMAGE_MAX_PX) sample *= 2
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    return android.graphics.BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap()
}
