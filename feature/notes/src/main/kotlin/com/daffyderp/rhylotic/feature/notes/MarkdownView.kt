package com.daffyderp.rhylotic.feature.notes

import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
    /** `> [!tip] Title` followed by `> body` lines (Obsidian/Libraries 2 callouts). */
    data class Callout(val kind: CalloutKind, val title: String, val text: String) : MdBlock
    data class Code(val text: String) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
    /** Another note shown inside this one: `![[Title]]` or `![[Title#Heading]]` on its own line. */
    data class Embed(val title: String, val heading: String?) : MdBlock
    /** An image on its own line: `![alt](att:id)` or `![alt](https://…)`. */
    data class Image(val alt: String, val target: String) : MdBlock
    data object Rule : MdBlock
}

internal enum class CalloutKind { Note, Tip, Warning, Danger, Quote }

private val calloutRe = Regex("""^\[!(\w+)][+-]?\s*(.*)$""")

internal fun calloutKind(word: String): CalloutKind = when (word.lowercase()) {
    "tip", "hint", "success", "check", "done", "important" -> CalloutKind.Tip
    "warning", "caution", "attention", "question", "help", "faq", "todo" -> CalloutKind.Warning
    "danger", "error", "bug", "failure", "fail", "missing" -> CalloutKind.Danger
    "quote", "cite" -> CalloutKind.Quote
    else -> CalloutKind.Note
}

private val embedLineRe = Regex("""^!\[\[([^\]|#\n]+)(?:#([^\]|\n]*))?(?:\|[^\]\n]*)?]]$""")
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
            t.startsWith(">") -> {
                flush()
                // Consecutive "> " lines are one quote; an empty "> " line starts a new paragraph inside it.
                val parts = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) { parts += lines[i].trim().removePrefix(">").trim(); i++ }
                val head = calloutRe.find(parts.first())
                val text = parts.drop(if (head != null) 1 else 0)
                    .joinToString("\n").replace(Regex("\n{2,}"), "\u0000").replace("\n", " ").replace("\u0000", "\n\n").trim()
                out += if (head != null) {
                    MdBlock.Callout(calloutKind(head.groupValues[1]), head.groupValues[2].trim().ifEmpty { head.groupValues[1].replaceFirstChar { it.uppercase() } }, text)
                } else MdBlock.Quote(text)
                continue
            }
            embedLineRe.matches(t) -> {
                flush()
                val m = embedLineRe.find(t)!!
                out += MdBlock.Embed(m.groupValues[1].trim(), m.groupValues[2].trim().ifEmpty { null })
            }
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

internal val inlineRe = Regex(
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
    /** How many embeds deep this view is; embeds stop at [MAX_EMBED_DEPTH] so A→B→A can't loop. */
    embedDepth: Int = 0,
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
    // Outline: headings in the main note can fold their section (until the next heading of the same or higher level).
    var collapsed by androidx.compose.runtime.saveable.rememberSaveable(md) { androidx.compose.runtime.mutableStateOf(listOf<Int>()) }
    var hideBelow: Int? = null
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((index, b) in blocks.withIndex()) {
            if (b is MdBlock.Heading && hideBelow != null && b.level <= hideBelow!!) hideBelow = null
            if (hideBelow != null) continue
            when (b) {
                is MdBlock.Heading -> {
                    val folded = index in collapsed
                    val style = when (b.level) { 1 -> type.headlineMedium; 2 -> type.headlineSmall; 3 -> type.titleLarge; else -> type.titleMedium }
                    if (embedDepth > 0) {
                        Text(ann(b.text), style = style, modifier = Modifier.semantics { heading() })
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = if (b.level <= 2) 8.dp else 4.dp)
                                .clickable(onClickLabel = if (folded) "Unfold section" else "Fold section") {
                                    collapsed = if (folded) collapsed - index else collapsed + index
                                }
                                .semantics { heading() },
                        ) {
                            Text(ann(b.text), style = style, modifier = Modifier.weight(1f))
                            androidx.compose.material3.Icon(
                                if (folded) Icons.AutoMirrored.Outlined.KeyboardArrowRight else Icons.Outlined.ExpandMore,
                                contentDescription = if (folded) "Folded" else null,
                                tint = colors.outline,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (folded) hideBelow = b.level
                }
                is MdBlock.Paragraph -> Text(ann(b.text), style = type.bodyLarge)
                is MdBlock.ListItem -> {
                    Row(Modifier.padding(start = (b.depth * 18).dp), verticalAlignment = if (b.checked != null) Alignment.CenterVertically else Alignment.Top) {
                        if (b.checked != null) {
                            // Default Checkbox keeps its 48dp touch target; it is not shrunk.
                            // TalkBack says the task itself, not just "checkbox, checked".
                            val spoken = remember(b.text) { spokenText(b.text) }
                            androidx.compose.material3.Checkbox(
                                checked = b.checked,
                                onCheckedChange = { onToggleTask(b.line) },
                                modifier = Modifier.semantics { contentDescription = spoken },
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
                is MdBlock.Callout -> CalloutCard(b, ::ann)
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
                is MdBlock.Embed -> EmbeddedNote(b, embedDepth, onWikiLink)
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

internal fun decodeSampled(file: java.io.File, maxPx: Int = IMAGE_MAX_PX): androidx.compose.ui.graphics.ImageBitmap? {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxPx) sample *= 2
    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    return android.graphics.BitmapFactory.decodeFile(file.path, opts)?.asImageBitmap()
}


/** Finds notes by title for embeds; provided by the editor. */
fun interface NoteLookup {
    suspend fun byTitle(title: String): EmbeddedNoteText?
}

data class EmbeddedNoteText(val title: String, val body: String)

val LocalNoteLookup = androidx.compose.runtime.staticCompositionLocalOf<NoteLookup?> { null }

private sealed interface EmbedLoad {
    data object Loading : EmbedLoad
    data class Found(val note: EmbeddedNoteText) : EmbedLoad
    data object Missing : EmbedLoad
}

/** Two levels is enough to quote a quote; deeper embeds show as a link. */
const val MAX_EMBED_DEPTH = 2

/** Just the part of [md] under [heading], down to the next heading of the same or a higher level. */
internal fun sectionOf(md: String, heading: String): String? {
    val lines = sourceLines(md)
    val start = lines.indexOfFirst { l -> headingRe.find(l.trim())?.groupValues?.get(2)?.trim().equals(heading.trim(), ignoreCase = true) }
    if (start < 0) return null
    val level = headingRe.find(lines[start].trim())!!.groupValues[1].length
    val end = (start + 1 until lines.size).firstOrNull { i -> headingRe.find(lines[i].trim())?.groupValues?.get(1)?.length?.let { it <= level } == true } ?: lines.size
    return lines.subList(start + 1, end).joinToString("\n").trim()
}

@Composable
private fun EmbeddedNote(block: MdBlock.Embed, depth: Int, onWikiLink: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val lookup = LocalNoteLookup.current
    val inspection = androidx.compose.ui.platform.LocalInspectionMode.current
    // Loading / found / missing; previews and screenshots resolve at once so they show the real card.
    val initial: EmbedLoad = if (inspection || lookup == null) {
        lookup?.let { kotlinx.coroutines.runBlocking { it.byTitle(block.title) } }?.let { EmbedLoad.Found(it) } ?: EmbedLoad.Missing
    } else EmbedLoad.Loading
    val load = androidx.compose.runtime.produceState(initial, block.title) {
        if (value == EmbedLoad.Loading) value = lookup?.byTitle(block.title)?.let { EmbedLoad.Found(it) } ?: EmbedLoad.Missing
    }.value
    val label = block.title + (block.heading?.let { " › $it" } ?: "")
    Column(
        Modifier.fillMaxWidth()
            .border(1.dp, colors.outlineVariant, MaterialTheme.shapes.medium)
            .background(colors.surfaceContainerLow, MaterialTheme.shapes.medium)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = colors.primary,
            modifier = Modifier.heightIn(min = 48.dp).padding(vertical = 14.dp)
                .clickable(onClickLabel = "Open ${block.title}") { onWikiLink(block.title) },
        )
        when (load) {
            EmbedLoad.Loading -> Unit
            EmbedLoad.Missing -> Text(
                "No note called “${block.title}” yet. Tap the name to create it.",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
            )
            is EmbedLoad.Found -> if (depth >= MAX_EMBED_DEPTH) {
                Text("Embedded too deeply to show here.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            } else {
                val note = load.note
                val text = block.heading?.let { sectionOf(note.body, it) } ?: note.body
                if (block.heading != null && sectionOf(note.body, block.heading) == null) {
                    Text("“${block.heading}” isn't a heading in that note.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                } else {
                    MarkdownView(md = text, onWikiLink = onWikiLink, onToggleTask = {}, embedDepth = depth + 1)
                }
            }
        }
    }
}


/** The note's cover picture, cropped to a calm 16:9 band above the title. */
@Composable
internal fun CoverImage(target: String, modifier: Modifier = Modifier) {
    val attachments = LocalAttachments.current
    val id = target.removePrefix("att:")
    val inspection = androidx.compose.ui.platform.LocalInspectionMode.current
    fun load() = attachments?.file(id)?.let(::decodeSampled)
    val bitmap = androidx.compose.runtime.produceState(if (inspection) load() else null, id) {
        if (value == null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { load() }
    }.value ?: return
    androidx.compose.foundation.Image(
        bitmap = bitmap,
        contentDescription = "Cover picture",
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        modifier = modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large),
    )
}

/** Markdown inline marks removed, for reading aloud: `**Buy** [[Seeds|seeds]]` → "Buy seeds". */
internal fun spokenText(md: String): String = md
    .replace(Regex("""\[\[([^\]|]+)\|([^\]]+)]]"""), "$2")
    .replace(Regex("""\[\[([^\]]+)]]"""), "$1")
    .replace(Regex("""\[([^\]]+)]\([^)]*\)"""), "$1")
    .replace(Regex("""[*_~`]+"""), "")
    .trim()

@Composable
private fun CalloutCard(b: MdBlock.Callout, ann: (String) -> AnnotatedString) {
    val c = MaterialTheme.colorScheme
    val (bg, fg, icon) = when (b.kind) {
        CalloutKind.Note -> Triple(c.secondaryContainer, c.onSecondaryContainer, Icons.Outlined.Info)
        CalloutKind.Tip -> Triple(c.primaryContainer, c.onPrimaryContainer, Icons.Outlined.Lightbulb)
        CalloutKind.Warning -> Triple(c.tertiaryContainer, c.onTertiaryContainer, Icons.Outlined.WarningAmber)
        CalloutKind.Danger -> Triple(c.errorContainer, c.onErrorContainer, Icons.Outlined.ErrorOutline)
        CalloutKind.Quote -> Triple(c.surfaceContainerHigh, c.onSurfaceVariant, Icons.Outlined.FormatQuote)
    }
    androidx.compose.material3.Surface(color = bg.copy(alpha = 0.55f), contentColor = fg, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(ann(b.title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp))
            }
            if (b.text.isNotEmpty()) {
                Text(ann(b.text), style = MaterialTheme.typography.bodyMedium, color = c.onSurface, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}
