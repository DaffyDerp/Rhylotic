package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.model.scan

import com.daffyderp.rhylotic.core.designsystem.RhyCheckbox
import com.daffyderp.rhylotic.core.designsystem.highlightWash
import com.daffyderp.rhylotic.core.designsystem.raisedSurface
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import com.daffyderp.rhylotic.core.designsystem.imageFilter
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
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.RhyFonts
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer

/** Block-level pieces of a Markdown document, produced by [parseBlocks]. */
internal sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    /** [line] is the 0-based source line, so a checkbox tap edits exactly the line it was parsed from. */
    data class ListItem(val text: String, val depth: Int, val marker: String, val checked: Boolean?, val line: Int) : MdBlock
    data class Quote(val text: String) : MdBlock
    /** `> [!tip] Title` followed by `> body` lines (Obsidian/Libraries 2 callouts). */
    data class Callout(val kind: CalloutKind, val title: String, val text: String, val fold: String = "") : MdBlock
    /** A maths block: `$$` lines round LaTeX (or `$$…$$` on one line). */
    data class Math(val source: String) : MdBlock
    data class Code(val text: String) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
    /** Another note shown inside this one: `![[Title]]` or `![[Title#Heading]]` on its own line. */
    data class Embed(val title: String, val heading: String?) : MdBlock
    /** An image on its own line: `![alt](att:id)` or `![alt](https://…)`. */
    data class Image(val alt: String, val target: String) : MdBlock
    data object Rule : MdBlock
    /** The note's footnotes, gathered at the end like a book's notes: (number, label, text). */
    data class Footnotes(val notes: List<Triple<Int, String, String>>) : MdBlock
}

private val footDefRe = Regex("""^\[\^([^\]\s]+)]:\s?(.*)$""")
private val footRefRe = Regex("""\[\^([^\]\s]+)](?!:)""")

/** Footnote labels numbered 1, 2, 3… in the order they are first referred to in [md]. */
internal fun footnoteNumbers(md: String): Map<String, Int> {
    val out = LinkedHashMap<String, Int>()
    for (m in footRefRe.scan(md)) out.getOrPut(m.groupValues[1]) { out.size + 1 }
    return out
}

internal enum class CalloutKind { Note, Tip, Warning, Danger, Quote, Toggle, Link }

private val calloutRe = Regex("""^\[!(\w+)]([+-]?)\s*(.*)$""")

internal fun calloutKind(word: String): CalloutKind = when (word.lowercase()) {
    "tip", "hint", "success", "check", "done", "important" -> CalloutKind.Tip
    "warning", "caution", "attention", "question", "help", "faq", "todo" -> CalloutKind.Warning
    "danger", "error", "bug", "failure", "fail", "missing" -> CalloutKind.Danger
    "quote", "cite" -> CalloutKind.Quote
    "toggle", "details", "fold" -> CalloutKind.Toggle
    "link", "bookmark" -> CalloutKind.Link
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
    val defs = LinkedHashMap<String, String>()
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
            t == "$$" -> {
                flush()
                val math = StringBuilder()
                i++
                while (i < lines.size && lines[i].trim() != "$$") { math.appendLine(lines[i]); i++ }
                out += MdBlock.Math(math.toString().trim())
            }
            t.length > 4 && t.startsWith("$$") && t.endsWith("$$") -> { flush(); out += MdBlock.Math(t.substring(2, t.length - 2).trim()) }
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
                    MdBlock.Callout(calloutKind(head.groupValues[1]), head.groupValues[3].trim().ifEmpty { head.groupValues[1].replaceFirstChar { it.uppercase() } }, text, fold = head.groupValues[2])
                } else MdBlock.Quote(text)
                continue
            }
            footDefRe.matches(t) -> {
                flush()
                // The definition and any indented lines under it.
                val m = footDefRe.find(t)!!
                val body = StringBuilder(m.groupValues[2].trim())
                while (i + 1 < lines.size && lines[i + 1].isNotBlank() && (lines[i + 1].startsWith("  ") || lines[i + 1].startsWith("\t"))) { i++; body.append(' ').append(lines[i].trim()) }
                defs[m.groupValues[1]] = body.toString()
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
    if (defs.isNotEmpty()) {
        val numbers = footnoteNumbers(md)
        val ordered = defs.keys.sortedBy { numbers[it] ?: Int.MAX_VALUE }
        var next = (numbers.values.maxOrNull() ?: 0)
        out += MdBlock.Footnotes(ordered.map { k -> Triple(numbers[k] ?: ++next, k, defs.getValue(k)) })
    }
    return out
}

private val blockRefRe = Regex("""\[\[([^\]|\n#]+#\^[A-Za-z0-9-]+)]]""")

/** "Note › words…" for each unaliased `[[Note#^id]]` in [md] whose paragraph [lookup] finds. */
internal suspend fun blockRefLabels(md: String, lookup: NoteLookup?): Map<String, String> {
    lookup ?: return emptyMap()
    val out = HashMap<String, String>()
    for (m in blockRefRe.scan(md)) {
        val target = m.groupValues[1].trim()
        if (target in out) continue
        val title = target.substringBefore("#^").trim()
        val body = lookup.byTitle(title)?.body ?: continue
        val words = com.daffyderp.rhylotic.core.model.BlockRefs.block(body, target.substringAfter("#^").trim()) ?: continue
        out[target] = "$title › ${blockSnippet(words)}"
    }
    return out
}

/** The first few words of a linked paragraph, with an ellipsis if there are more. */
internal fun blockSnippet(paragraph: String, words: Int = 5): String {
    val w = com.daffyderp.rhylotic.core.model.Markdown.preview(paragraph, 300).split(Regex("\\s+")).filter { it.isNotBlank() }
    return if (w.size <= words) w.joinToString(" ") else w.take(words).joinToString(" ").trimEnd(',', ';', ':', '.', '—', '–') + "…"
}

internal val inlineRe = Regex(
    """\[\[([^\]|\n]+)(?:\|([^\]\n]+))?]]|!?\[([^\]\n]*)]\(([^)\s]+)\)|\*\*([^*\n]+)\*\*|__([^_\n]+)__|\*([^*\n]+)\*|_([^_\n]+)_|`([^`\n]+)`|~~([^~\n]+)~~|==([^=\n]+)==|\[\^([^\]\s]+)](?!:)|<u>([^<\n]+)</u>|<mark(?:\s+class\s*=\s*"([A-Za-z]+)")?\s*>([^<\n]+)</mark>""",
)

/** Inline Markdown to an AnnotatedString with tappable wiki links and URLs. */
internal fun inline(
    text: String,
    linkColor: Color,
    codeBg: Color,
    onWikiLink: (String) -> Unit,
    openUrl: (String) -> Unit,
    /** Highlighter wash for `==marked==` words. */
    markBg: Color = Color.Unspecified,
    /** The wash for a named colour (`<mark class="green">`); the default wash when null. */
    markColor: ((String) -> Color)? = null,
    /** Footnote label → its number, from [footnoteNumbers]. */
    footnotes: Map<String, Int> = emptyMap(),
    /** `Note#^id` → "Note › words…", from [blockRefLabels]. */
    blockLabels: Map<String, String> = emptyMap(),
): AnnotatedString = buildAnnotatedString {
    var last = 0
    val linkStyle = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
    for (m in inlineRe.scan(text)) {
        append(text.substring(last, m.range.first))
        val g = m.groupValues
        when {
            g[1].isNotEmpty() -> {
                // The whole target goes to the handler (a #heading or #^block anchor included); the
                // words shown are the alias, or the title with a heading after a ›.
                val target = g[1].trim()
                val shown = g[2].ifEmpty { blockLabels[target] ?: target.substringBefore("#^").replace("#", " › ") }
                withLink(LinkAnnotation.Clickable("wiki:$target", linkStyle) { onWikiLink(target) }) { append(shown) }
            }
            g[4].isNotEmpty() -> {
                val url = g[4]
                withLink(LinkAnnotation.Clickable("url:$url", linkStyle) { openUrl(url) }) { append(g[3].ifEmpty { url }) }
            }
            g[5].isNotEmpty() || g[6].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(g[5] + g[6]) }
            g[7].isNotEmpty() || g[8].isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(g[7] + g[8]) }
            g[9].isNotEmpty() -> withStyle(SpanStyle(fontFamily = RhyFonts.PlexMono, background = codeBg)) { append(" ${g[9]} ") }
            g[10].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(g[10]) }
            g[11].isNotEmpty() -> withStyle(SpanStyle(background = markBg)) { append(g[11]) }
            // A footnote reference: a small raised figure, as in print.
            g[12].isNotEmpty() -> withStyle(SpanStyle(color = linkColor, fontSize = 0.68.em, baselineShift = androidx.compose.ui.text.style.BaselineShift(0.42f), fontFeatureSettings = "lnum")) {
                append((footnotes[g[12]] ?: g[12]).toString())
            }
            g[13].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { append(g[13]) }
            g[15].isNotEmpty() -> withStyle(SpanStyle(background = markColor?.invoke(g[14].lowercase()) ?: markBg)) { append(g[15]) }
        }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

/** The one way source is split into lines, shared by the parser and [toggleTaskAtLine]. */
internal fun sourceLines(md: String): List<String> = md.replace("\r\n", "\n").split("\n")

@Composable
internal fun rememberMarkdownBlocks(
    md: String,
    onWikiLink: (String) -> Unit,
    /** Called with the source line of the tapped checkbox. */
    onToggleTask: (Int) -> Unit,
    /** How many embeds deep this view is; embeds stop at [MAX_EMBED_DEPTH] so A→B→A can't loop. */
    embedDepth: Int = 0,
    /** Open the first paragraph with a drop cap, as a book chapter does. */
    dropCap: Boolean = false,
    /** The note's title, shown above: an opening heading that repeats it is not drawn again. */
    title: String? = null,
): MarkdownBlocks {
    val blocks = remember(md, title) { withoutRepeatedTitle(parseBlocks(md), title) }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val pal = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    val rhyType = com.daffyderp.rhylotic.core.designsystem.Rhy.type
    val reading = rhyType.reading.copy(color = pal.ink)
    // The paragraph that may get the drop cap: the first one, if it opens the note (after its
    // heading and any epigraph, as a book chapter's does). DropCapParagraph sets it plainly when it is
    // too short to wrap three lines or doesn't open with a letter.
    val capIndex = remember(blocks, dropCap) {
        if (!dropCap || embedDepth > 0) -1
        else blocks.indexOfFirst { it is MdBlock.Paragraph }.takeIf { i ->
            i >= 0 && blocks.take(i).none { it is MdBlock.Paragraph || it is MdBlock.ListItem }
        } ?: -1
    }
    // Quotes before the first paragraph are epigraphs: set smaller, with their attribution apart.
    val firstParagraph = remember(blocks) { blocks.indexOfFirst { it is MdBlock.Paragraph || it is MdBlock.ListItem }.let { if (it < 0) blocks.size else it } }
    val uri = LocalUriHandler.current
    val attachments = LocalAttachments.current
    val open: (String) -> Unit = { url ->
        if (url.startsWith("att:")) attachments?.open(url.removePrefix("att:")) else runCatching { uri.openUri(url) }
    }
    val noteNumbers = remember(md) { footnoteNumbers(md) }
    // A block reference reads "Note › words…": the linked paragraph's opening words, looked up.
    val lookup = LocalNoteLookup.current
    val inspecting = androidx.compose.ui.platform.LocalInspectionMode.current
    val firstLabels = remember(md, lookup) { if (inspecting && lookup != null) kotlinx.coroutines.runBlocking { blockRefLabels(md, lookup) } else emptyMap() }
    val blockLabels by androidx.compose.runtime.produceState(firstLabels, md, lookup) { value = blockRefLabels(md, lookup) }
    fun ann(t: String) = inline(t, pal.accent, pal.sunken, onWikiLink, open, markBg = pal.highlightWash("yellow"), markColor = { pal.highlightWash(it) }, footnotes = noteNumbers, blockLabels = blockLabels)
    // Outline: headings in the main note can fold their section (until the next heading of the same or higher level).
    var collapsed by androidx.compose.runtime.saveable.rememberSaveable(md) { androidx.compose.runtime.mutableStateOf(listOf<Int>()) }
    val visible = remember(blocks, collapsed) { visibleBlocks(blocks, collapsed) }
    val render: @Composable (Int) -> Unit = { index ->
            when (val b = blocks[index]) {
                is MdBlock.Heading -> {
                    val folded = index in collapsed
                    // An editorial scale: two Literata sizes, then small capitals, then italic.
                    val style = when (b.level) {
                        1 -> type.headlineMedium
                        2 -> type.headlineSmall
                        3 -> rhyType.meta.copy(fontSize = 14.5.sp, letterSpacing = 0.08.em)
                        else -> rhyType.caption.copy(fontSize = 16.sp, lineHeight = 22.sp)
                    }.copy(color = pal.ink)
                    if (embedDepth > 0) {
                        Text(ann(b.text), style = style, modifier = Modifier.semantics { heading() })
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = if (b.level <= 2) 14.dp else 6.dp)
                                .clickable(onClickLabel = if (folded) "Unfold section" else "Fold section") {
                                    collapsed = if (folded) collapsed - index else collapsed + index
                                }
                                .semantics { heading() },
                        ) {
                            Text(ann(b.text), style = style, modifier = Modifier.weight(1f))
                            androidx.compose.material3.Icon(
                                if (folded) RhyIcons.ChevronRight else RhyIcons.ChevronDown,
                                contentDescription = if (folded) "Folded" else null,
                                tint = pal.inkFaint.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                is MdBlock.Paragraph -> if (index == capIndex) DropCapParagraph(ann(b.text), reading) else Text(ann(b.text), style = reading)
                // A run of list items is one list: its rows step at 1.3x the leading (as Write's do), not
                // at the space between blocks. The run is drawn at its first item.
                is MdBlock.ListItem -> if (blocks.getOrNull(index - 1) !is MdBlock.ListItem) {
                    val run = blocks.drop(index).takeWhile { it is MdBlock.ListItem }.filterIsInstance<MdBlock.ListItem>()
                    Column(Modifier.fillMaxWidth()) { for (item in run) ListRow(item, reading, ::ann, onToggleTask) }
                }
                is MdBlock.Callout -> when {
                    b.kind == CalloutKind.Link -> LinkCard(b, ::ann)
                    b.fold.isNotEmpty() -> FoldingCallout(b, ::ann)
                    else -> CalloutCard(b, ::ann)
                }
                is MdBlock.Math -> MathBlock(b)
                // A block quote set in italic, its opening mark hung in its indent like a book's (Write draws the same).
                is MdBlock.Quote -> {
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val indent = with(density) { (reading.fontSize * com.daffyderp.rhylotic.feature.notes.editor.QUOTE_INDENT_EM).toDp() }
                    Box(Modifier.fillMaxWidth().padding(start = indent, end = 8.dp, top = 4.dp, bottom = 4.dp).testTag("read-quote")) {
                    val epigraph = index < firstParagraph && embedDepth == 0
                    val (words, attribution) = if (epigraph) Epigraphs.split(b.text) else b.text to null
                    // An epigraph is set a little smaller than the text, as books set them.
                    val quoteStyle = reading.copy(fontStyle = FontStyle.Italic, color = pal.inkSoft).let { if (epigraph) it.copy(fontSize = it.fontSize * EPIGRAPH_SCALE, lineHeight = it.lineHeight * EPIGRAPH_SCALE) else it }
                    val markSize = reading.fontSize * com.daffyderp.rhylotic.feature.notes.editor.QUOTE_MARK_EM
                    Column {
                    HangingQuoteText(
                        ann(words), quoteStyle,
                        markStyle = rhyType.display.copy(fontSize = markSize, lineHeight = markSize),
                        markColor = pal.accent.copy(alpha = 0.55f),
                        // The mark hangs within the indent, as Write's does (whose text can't draw in the page margin).
                        roomPx = with(density) { indent.toPx() + 12.dp.toPx() },
                        gapPx = with(density) { (reading.fontSize * com.daffyderp.rhylotic.feature.notes.editor.QUOTE_GAP_EM).toPx() },
                    )
                    // The attribution on its own line, ranged right, in small caps.
                    attribution?.let { a ->
                        Text(a, style = rhyType.meta.copy(color = pal.inkSoft), textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("epigraph-attribution"))
                    }
                    }
                    }
                }
                // Code in a recessed well, Plex Mono, with a thin accent margin rule like a ledger.
                is MdBlock.Code -> Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(pal.sunken)
                        .drawBehind { drawRect(pal.accent.copy(alpha = 0.5f), size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height)) },
                ) {
                    Text(
                        b.text,
                        style = rhyType.mono.copy(color = pal.ink),
                        softWrap = false,
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
                    )
                }
                is MdBlock.Table -> BookTable(b.rows, ::ann)
                // A section break: an asterism, centred, as between a book's scenes.
                MdBlock.Rule -> Text(
                    "\u2042", style = rhyType.display.copy(fontSize = 22.sp, lineHeight = 28.sp, color = pal.inkFaint), // faint-ok: ornament
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics { contentDescription = "Section break" },
                )
                is MdBlock.Image -> NoteImage(b, attachments)
                is MdBlock.Embed -> EmbeddedNote(b, embedDepth, onWikiLink)
                is MdBlock.Footnotes -> FootnotesBlock(b, ::ann)
            }
    }
    return MarkdownBlocks(visible, render)
}

/**
 * A note's blocks ready to draw: which are shown (a folded section's are not, nor the rows of a list
 * after its first, which draws the whole run) and how to draw one. [MarkdownView] stacks them in a
 * column; the editor's Read view hands them to a lazy list, so a 100,000-word manuscript composes
 * only the paragraphs on screen.
 */
internal class MarkdownBlocks(val visible: List<Int>, val render: @Composable (Int) -> Unit)

/** The blocks drawn: those outside folded sections, and only the first row of each run of list items. */
internal fun visibleBlocks(blocks: List<MdBlock>, collapsed: List<Int>): List<Int> {
    val out = ArrayList<Int>(blocks.size)
    var hideBelow: Int? = null
    for ((index, b) in blocks.withIndex()) {
        if (b is MdBlock.Heading && hideBelow != null && b.level <= hideBelow) hideBelow = null
        if (hideBelow != null) continue
        if (b is MdBlock.ListItem && blocks.getOrNull(index - 1) is MdBlock.ListItem) continue
        out += index
        if (b is MdBlock.Heading && index in collapsed) hideBelow = b.level
    }
    return out
}

/** A note set as a book page, all its blocks in one column (embeds, the research pane, previews). */
@Composable
internal fun MarkdownView(
    md: String,
    onWikiLink: (String) -> Unit,
    onToggleTask: (Int) -> Unit,
    modifier: Modifier = Modifier,
    embedDepth: Int = 0,
    dropCap: Boolean = false,
    title: String? = null,
) {
    val blocks = rememberMarkdownBlocks(md, onWikiLink, onToggleTask, embedDepth, dropCap, title)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MARKDOWN_BLOCK_GAP)) {
        for (i in blocks.visible) blocks.render(i)
    }
}

/** The space between a note's blocks in Read. */
internal val MARKDOWN_BLOCK_GAP = 12.dp

/**
 * One list row, as Write draws it: half of [com.daffyderp.rhylotic.feature.notes.editor.LIST_ROW_EXTRA]
 * of the leading above and below, so rows step at 1.3x the leading; a task's box is Write's (the
 * design system's checkbox at [com.daffyderp.rhylotic.feature.notes.editor.TASK_BOX_EM] of the body)
 * at the margin, halfway up the first line's capitals, its words
 * [com.daffyderp.rhylotic.feature.notes.editor.TASK_TEXT_EM] of the body in. The box's touch target
 * is still 48 dp: Compose widens a small target's touch bounds without taking layout room.
 */
@Composable
private fun ListRow(b: MdBlock.ListItem, readingStyle: TextStyle, ann: (String) -> AnnotatedString, onToggleTask: (Int) -> Unit) {
    // Every line a full leading tall (not trimmed at the top and foot, as Compose trims by default), as Write's lines are.
    val reading = readingStyle.copy(lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.None))
    val pal = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    val density = androidx.compose.ui.platform.LocalDensity.current
    val pad = with(density) { (reading.lineHeight * (com.daffyderp.rhylotic.feature.notes.editor.LIST_ROW_EXTRA / 2f)).toDp() }
    var firstBaseline by remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    Row(Modifier.fillMaxWidth().padding(start = (b.depth * 18).dp, top = pad, bottom = pad).testTag("list-row-${b.line}"), verticalAlignment = Alignment.Top) {
        if (b.checked != null) {
            val resolver = androidx.compose.ui.platform.LocalFontFamilyResolver.current
            val fontPx = with(density) { reading.fontSize.toPx() }
            val capPx = remember(reading, resolver, fontPx) { capHeightRatio(resolveTypeface(resolver, reading.fontFamily, reading.fontWeight, reading.fontStyle)) * fontPx }
            val boxPx = fontPx * com.daffyderp.rhylotic.feature.notes.editor.TASK_BOX_EM
            // TalkBack says the task itself, not just "checkbox, checked".
            val spoken = remember(b.text) { spokenText(b.text) }
            Box(Modifier.width(with(density) { (fontPx * com.daffyderp.rhylotic.feature.notes.editor.TASK_TEXT_EM).toDp() })) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 0.dp) {
                    RhyCheckbox(
                        checked = b.checked,
                        onCheckedChange = { onToggleTask(b.line) },
                        boxSize = with(density) { boxPx.toDp() },
                        modifier = Modifier
                            .offset { androidx.compose.ui.unit.IntOffset(0, kotlin.math.round((firstBaseline ?: (fontPx * 1.2f)) - capPx / 2f - boxPx / 2f).toInt()) }
                            .semantics { contentDescription = spoken }
                            .testTag("task-box-${b.line}"),
                    )
                }
            }
        } else {
            Text(
                // The same bullet as Write's (a round dot in the accent), so a list doesn't change shape between views.
                if (b.marker.first().isDigit()) b.marker else com.daffyderp.rhylotic.feature.notes.editor.LIST_BULLET,
                style = reading.copy(color = pal.accent, fontFeatureSettings = "onum"),
                modifier = Modifier.width(24.dp),
            )
        }
        Text(
            ann(b.text),
            style = reading.let { if (b.checked == true) it.copy(color = pal.inkSoft, textDecoration = TextDecoration.LineThrough) else it },
            onTextLayout = { firstBaseline = it.firstBaseline },
            modifier = Modifier.weight(1f),
        )
    }
}

/** Space between a block quote's mark and its first line's text, in dp. */
internal const val QUOTE_MARK_GAP_DP = 5f

/**
 * Where a block quote's opening mark goes, in pixels from the text's top left: its ink top on line
 * 1's cap height (so it reads as “ hanging beside the first line, not as a low „ dropping below it)
 * and its ink right [QUOTE_MARK_GAP_DP] short of the text. [markInk] is the mark's ink at [markLayout]'s
 * size with its origin on the baseline.
 */
internal fun quoteMarkOrigin(markLayout: TextLayoutResult, markInk: android.graphics.RectF, firstBaseline: Float, bodyCapHeight: Float, gapPx: Float): Offset {
    val baseline = firstBaseline - bodyCapHeight - markInk.top
    return Offset(-gapPx - markInk.right, baseline - markLayout.firstBaseline)
}

/**
 * Text with a large opening quotation mark hung to its left, top-aligned with line 1's capitals. The
 * mark shrinks below [markStyle]'s size if its ink would come nearer than 12dp to the screen's edge
 * ([roomPx] is the distance from the text to that edge). TalkBack reads the text only.
 */
@Composable
internal fun HangingQuoteText(text: AnnotatedString, style: TextStyle, markStyle: TextStyle, markColor: Color, roomPx: Float, gapPx: Float = QUOTE_MARK_GAP_DP * androidx.compose.ui.platform.LocalDensity.current.density) {
    val measurer = rememberTextMeasurer()
    val resolver = androidx.compose.ui.platform.LocalFontFamilyResolver.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val markFace = remember(markStyle, resolver) { resolveTypeface(resolver, markStyle.fontFamily, markStyle.fontWeight, markStyle.fontStyle) }
    val bodyCapHeight = remember(style, resolver, density) {
        capHeightRatio(resolveTypeface(resolver, style.fontFamily, style.fontWeight, style.fontStyle)) * with(density) { style.fontSize.toPx() }
    }
    val mark = remember(markStyle, markFace, density, roomPx) {
        // Ink per pixel of size, measured at 1000px.
        val unit = inkBounds(markFace, "\u201C")
        val room = roomPx - gapPx - 12f * density.density
        val px = with(density) { markStyle.fontSize.toPx() }.let { if (unit.width() > 0f) minOf(it, room / (unit.width() / 1000f)) else it }.coerceAtLeast(1f)
        val laid = measurer.measure(
            "\u201C", markStyle.copy(fontSize = (px / density.density).sp, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
            density = androidx.compose.ui.unit.Density(density.density, 1f),
        )
        val k = px / 1000f
        laid to android.graphics.RectF(unit.left * k, unit.top * k, unit.right * k, unit.bottom * k)
    }
    var firstBaseline by remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    Text(
        text, style = style, onTextLayout = { firstBaseline = it.firstBaseline },
        modifier = Modifier.drawBehind {
            val b1 = firstBaseline ?: return@drawBehind
            val origin = quoteMarkOrigin(mark.first, mark.second, b1, bodyCapHeight, gapPx)
            drawText(mark.first, color = markColor, topLeft = origin)
        },
    )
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

private sealed interface ImageLoad {
    data object Loading : ImageLoad
    data class Loaded(val bitmap: androidx.compose.ui.graphics.ImageBitmap) : ImageLoad
    data object Missing : ImageLoad
}

@Composable
private fun NoteImage(block: MdBlock.Image, attachments: AttachmentResolver?) = androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val colors = MaterialTheme.colorScheme
    val id = block.target.removePrefix("att:").takeIf { block.target.startsWith("att:") }
    // Decoded for the page's width (as in Write, sharing its cache), never larger.
    val page = constraints.maxWidth.takeIf { it != androidx.compose.ui.unit.Constraints.Infinity && it > 0 } ?: androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics.widthPixels
    fun cached(): ImageLoad? = id?.let { com.daffyderp.rhylotic.feature.notes.editor.Pictures.cached(block.target, page) }?.let { ImageLoad.Loaded(it.asImageBitmap()) }
    fun load(): ImageLoad = id?.let { attachments?.file(it) }?.let { com.daffyderp.rhylotic.feature.notes.editor.Pictures.load(block.target, it, page) }?.let { ImageLoad.Loaded(it.asImageBitmap()) } ?: ImageLoad.Missing
    // Previews and screenshots decode at once so they show the real picture; the app decodes off the main thread.
    val inspection = androidx.compose.ui.platform.LocalInspectionMode.current
    val state = androidx.compose.runtime.produceState(initialValue = cached() ?: if (inspection) load() else ImageLoad.Loading, id, page) {
        if (value == ImageLoad.Loading) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { load() }
    }.value
    val (caption, width) = com.daffyderp.rhylotic.core.model.ImageMarkup.splitAlt(block.alt)
    val opener = LocalSketchOpener.current
    val sketch = remember(id, attachments) { id != null && attachments?.file(id + com.daffyderp.rhylotic.core.model.Sketch.STROKES) != null }
    when (state) {
        ImageLoad.Loading -> Unit // nothing yet: avoids flashing the "missing" placeholder
        // As wide as asked, centred, with the caption set under it like a plate in a book.
        is ImageLoad.Loaded -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.Image(
                bitmap = state.bitmap,
                contentDescription = caption.ifBlank { if (sketch) "Sketch" else "Image" },
                contentScale = androidx.compose.ui.layout.ContentScale.FillWidth,
                // Under Lamplight, a little dimmer, as in Write, so a white page doesn't glare.
                colorFilter = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.imageFilter(),
                modifier = Modifier.fillMaxWidth((width ?: 100) / 100f).clip(MaterialTheme.shapes.medium)
                    // A sketch opens again for drawing when tapped.
                    .then(if (sketch && opener != null && id != null) Modifier.clickable(onClickLabel = "Edit sketch") { opener(id) }.testTag("read-sketch") else Modifier),
            )
            if (caption.isNotBlank()) Text(
                caption, style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.caption, color = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.inkSoft,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth((width ?: 100) / 100f).padding(top = 6.dp).clearAndSetSemantics { },
            )
        }
        // Missing file, or a web image (Rhylotic never loads from the network).
        ImageLoad.Missing -> Text(
            "🖼 " + caption.ifBlank { if (id == null) block.target else "Image" },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().background(colors.surfaceContainer, MaterialTheme.shapes.small).padding(12.dp),
        )
    }
}

/** [file] decoded no wider than [widthPx] (see [com.daffyderp.rhylotic.feature.notes.editor.Pictures.decode]); call off the main thread. */
internal fun decodeSampled(file: java.io.File, widthPx: Int): androidx.compose.ui.graphics.ImageBitmap? =
    com.daffyderp.rhylotic.feature.notes.editor.Pictures.decode(file, widthPx)?.asImageBitmap()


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
    // `^id` names one block rather than a heading's section.
    if (heading.startsWith("^")) return com.daffyderp.rhylotic.core.model.BlockRefs.block(md, heading.drop(1))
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
    // As wide as the screen at most (the cover spans the page), from the cache Write and Read share.
    val page = androidx.compose.ui.platform.LocalContext.current.resources.displayMetrics.widthPixels
    fun load() = attachments?.file(id)?.let { com.daffyderp.rhylotic.feature.notes.editor.Pictures.load(target, it, page) }?.asImageBitmap()
    val bitmap = androidx.compose.runtime.produceState(com.daffyderp.rhylotic.feature.notes.editor.Pictures.cached(target, page)?.asImageBitmap() ?: if (inspection) load() else null, id, page) {
        if (value == null) value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { load() }
    }.value ?: return
    androidx.compose.foundation.Image(
        bitmap = bitmap,
        contentDescription = "Cover picture",
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        // Dimmed under Lamplight, as the note's other pictures are.
        colorFilter = com.daffyderp.rhylotic.core.designsystem.Rhy.palette.imageFilter(),
        modifier = modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.large).testTag("cover-picture"),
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
    val p = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    val t = com.daffyderp.rhylotic.core.designsystem.Rhy.type
    val (wash, ink, icon) = when (b.kind) {
        CalloutKind.Note -> Triple(p.forestWash, p.forest, RhyIcons.Info)
        CalloutKind.Tip -> Triple(p.giltWash, p.gilt, RhyIcons.Lightbulb)
        CalloutKind.Warning -> Triple(p.accentWash, p.accent, RhyIcons.Warning)
        CalloutKind.Danger -> Triple(p.dangerWash, p.danger, RhyIcons.Error)
        CalloutKind.Quote, CalloutKind.Toggle, CalloutKind.Link -> Triple(p.sunken, p.inkSoft, RhyIcons.Quote)
    }
    // A marginal note: a wash with an inked edge, its kind in small capitals.
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(wash.copy(alpha = if (p.dark) 0.7f else 0.6f))
            .drawBehind { drawRect(ink, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) }
            .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
            Text(ann(b.title), style = t.meta.copy(color = ink), modifier = Modifier.padding(start = 8.dp))
        }
        if (b.text.isNotEmpty()) {
            Text(ann(b.text), style = MaterialTheme.typography.bodyMedium.copy(color = p.ink), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/**
 * A collapsible section (`> [!toggle]- Title`, or any callout with `-` or `+` after its kind):
 * its title on a row with a chevron, the text under it shown or folded by a tap. `-` starts folded
 * (Obsidian's meaning), `+` open. A toggle is quiet (no wash, a hairline at its left); another kind
 * keeps its callout colours.
 */
@Composable
private fun FoldingCallout(b: MdBlock.Callout, ann: (String) -> AnnotatedString) {
    val p = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    var open by androidx.compose.runtime.saveable.rememberSaveable(b.title, b.text) { androidx.compose.runtime.mutableStateOf(b.fold == "+") }
    val quiet = b.kind == CalloutKind.Toggle
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (quiet) Color.Transparent else p.sunken.copy(alpha = 0.7f))
            .drawBehind { drawRect(p.inkFaint.copy(alpha = 0.6f), size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height)) } // faint-ok: the section's edge, not text
            .testTag("read-toggle"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(onClickLabel = if (open) "Fold section" else "Unfold section") { open = !open }
                .padding(start = 12.dp, end = 12.dp),
        ) {
            androidx.compose.material3.Icon(
                if (open) RhyIcons.ChevronDown else RhyIcons.ChevronRight, contentDescription = if (open) "Open" else "Folded",
                tint = p.inkSoft, modifier = Modifier.size(18.dp),
            )
            Text(ann(b.title), style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.reading.copy(color = p.ink, fontWeight = FontWeight.Medium), modifier = Modifier.padding(start = 8.dp).weight(1f))
        }
        if (open && b.text.isNotEmpty()) {
            Text(ann(b.text), style = com.daffyderp.rhylotic.core.designsystem.Rhy.type.reading.copy(color = p.ink), modifier = Modifier.padding(start = 38.dp, end = 12.dp, bottom = 12.dp))
        }
    }
}

/**
 * A link card (`> [!link] [Title](url)` and a description under it): a raised card with the page's
 * title in the accent, its description in two lines of body, and its site in small caps; the whole
 * card opens the page.
 */
@Composable
private fun LinkCard(b: MdBlock.Callout, ann: (String) -> AnnotatedString) {
    val p = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    val t = com.daffyderp.rhylotic.core.designsystem.Rhy.type
    val m = Regex("""^\[([^\]]*)]\(([^)\s]+)\)$""").find(b.title.trim())
    val title = m?.groupValues?.get(1)?.ifBlank { null } ?: b.title
    val url = m?.groupValues?.get(2)
    val uri = LocalUriHandler.current
    val site = url?.substringAfter("://")?.substringBefore('/')?.removePrefix("www.")
    Row(
        Modifier.fillMaxWidth()
            .raisedSurface(p, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .then(if (url != null) Modifier.clickable(onClickLabel = "Open the page") { runCatching { uri.openUri(url) } } else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("read-link-card"),
        verticalAlignment = Alignment.Top,
    ) {
        androidx.compose.material3.Icon(RhyIcons.Globe, contentDescription = null, tint = p.inkSoft, modifier = Modifier.padding(top = 3.dp).size(20.dp))
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(title, style = t.reading.copy(color = p.accent, fontWeight = FontWeight.Medium, lineHeight = 24.sp), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (b.text.isNotBlank()) Text(ann(b.text), style = MaterialTheme.typography.bodyMedium.copy(color = p.inkSoft), maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            if (site != null) Text(site.uppercase(), style = t.meta.copy(color = p.inkSoft), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/**
 * A maths block, typeset on the phone ([MathText]) and centred like a book's displayed equation in
 * the reading face; what the typesetter can't set is shown as its LaTeX in a code well, labelled.
 */
@Composable
private fun MathBlock(b: MdBlock.Math) {
    val p = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    val t = com.daffyderp.rhylotic.core.designsystem.Rhy.type
    val set = remember(b.source) { MathText.typeset(b.source) }
    if (set != null && b.source.isNotBlank()) {
        Text(
            set, style = t.reading.copy(color = p.ink, fontSize = t.reading.fontSize * 1.1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics { contentDescription = "Equation: " + b.source }.testTag("read-math"),
        )
    } else {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.sunken)
                .padding(start = 18.dp, end = 16.dp, top = 10.dp, bottom = 14.dp).testTag("read-math-source"),
        ) {
            Text("LATEX", style = t.meta.copy(color = p.inkSoft))
            Text(b.source.ifBlank { " " }, style = t.mono.copy(color = p.ink), modifier = Modifier.padding(top = 4.dp))
        }
    }
}

/**
 * A table set like a book's: no box, a header in small capitals over a single rule, rows parted
 * by space, figures tabular and right-aligned, a hairline under the last row. It fits the page:
 * long cells wrap between words; only a table whose words can't all fit scrolls, its edge fading.
 */
@Composable
private fun BookTable(rows: List<List<String>>, ann: (String) -> AnnotatedString) {
    val p = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    val t = com.daffyderp.rhylotic.core.designsystem.Rhy.type
    val numeric = remember(rows) {
        val cols = rows.maxOfOrNull { it.size } ?: 0
        BooleanArray(cols) { c -> rows.drop(1).mapNotNull { it.getOrNull(c)?.trim() }.filter { it.isNotEmpty() }.let { v -> v.isNotEmpty() && v.all { it.matches(Regex("""[-+]?[$£€]?\d[\d.,]*\s*(%|cm|mm|m|kg|g)?""")) } } }
    }
    val headStyle = t.meta.copy(color = p.inkSoft)
    val bodyBase = MaterialTheme.typography.bodyMedium
    fun cellStyle(c: Int) = bodyBase.copy(color = p.ink, fontFeatureSettings = if (numeric.getOrElse(c) { false }) "tnum, lnum" else "onum")
    val bodyStyles = (0 until (rows.maxOfOrNull { it.size } ?: 0)).map { cellStyle(it) }
    // Each column's natural width (its widest cell on one line) and its longest word, measured once
    // per table; the columns then share the page (TableFit), so the columns line up from row to row,
    // the rules run exactly under them, and long cells wrap between words instead of running off.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val measured = remember(rows, headStyle, bodyStyles, density) {
        val natural = ArrayList<Float>(); val word = ArrayList<Float>()
        for (c in bodyStyles.indices) {
            var wide = 0; var longest = 0
            rows.forEachIndexed { r, row ->
                val cell = row.getOrNull(c) ?: return@forEachIndexed
                val text = ann(cell)
                val style = if (r == 0) headStyle else bodyStyles[c]
                wide = maxOf(wide, measurer.measure(text, style = style, maxLines = 1, softWrap = false).size.width)
                for (m in TABLE_WORD.scan(text.text)) {
                    longest = maxOf(longest, measurer.measure(text.subSequence(m.range.first, m.range.last + 1), style = style, maxLines = 1, softWrap = false).size.width)
                }
            }
            // A pixel's slack each, so rounding never leaves a word a hair too wide for its column.
            natural += wide / density.density + 1f; word += longest / density.density + 1f
        }
        natural to word
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
    val fit = remember(measured, maxWidth) {
        // A little short of the page, so the columns' rounding never pushes the last one past it.
        TableFit.fit(measured.first, measured.second, maxWidth.value - 2f, TABLE_COL_GAP.value, TABLE_MIN_COL.value, TABLE_MAX_COL.value, TABLE_SQUEEZE_MIN.value)
    }
    val widths = fit.widths.mapIndexed { c, w -> w.dp + if (c == fit.widths.lastIndex) 0.dp else TABLE_COL_GAP }
    val total = fit.total.dp + TABLE_COL_GAP * (widths.size - 1).coerceAtLeast(0)
    val scroll = rememberScrollState()
    // Only a table whose words can't all fit scrolls, and then its edge fades (as the table editor's does).
    MoreEdge(scroll, p.canvas, Modifier.fillMaxWidth(), tag = "table-more-edge", scrolls = fit.scrolls) {
    Column((if (fit.scrolls) Modifier.horizontalScroll(scroll) else Modifier).padding(vertical = 4.dp).testTag("book-table")) {
        rows.forEachIndexed { r, row ->
            Row(Modifier.padding(vertical = if (r == 0) 0.dp else 5.dp)) {
                widths.forEachIndexed { c, w ->
                    Text(
                        ann(row.getOrNull(c).orEmpty()),
                        style = if (r == 0) headStyle else bodyStyles[c],
                        textAlign = if (numeric.getOrElse(c) { false }) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start,
                        modifier = Modifier.width(w).padding(end = if (c == widths.lastIndex) 0.dp else TABLE_COL_GAP, bottom = if (r == 0) 6.dp else 0.dp).testTag("table-cell-$r-$c"),
                    )
                }
            }
            if (r == 0) Box(Modifier.padding(bottom = 4.dp).height(1.dp).width(total).background(p.ink.copy(alpha = 0.55f)).testTag("table-head-rule"))
        }
        Box(Modifier.padding(top = 6.dp).height(0.6.dp).width(total).background(p.inkFaint.copy(alpha = 0.5f))) // faint-ok: a rule
    }
    }
    }
}

/** A column's width when the table has room: within these (a longer cell wraps at the widest). */
private val TABLE_MIN_COL = 84.dp
private val TABLE_MAX_COL = 220.dp
/** When space is short a column may go this narrow, or down to its longest word if that is wider. */
private val TABLE_SQUEEZE_MIN = 48.dp
/** The words of a cell, for its longest: a column never goes narrower than that. */
private val TABLE_WORD = Regex("""\S+""")
/** The gap after every column but the last. */
private val TABLE_COL_GAP = 18.dp


/** How much smaller an epigraph is than the text it opens. */
private const val EPIGRAPH_SCALE = 0.9f

internal object Epigraphs {
    private val dash = Regex("""^\s*(—|–|--|―)\s*""")
    /** The quote's words and its attribution (a last line or sentence opening with a dash), if it has one. */
    fun split(text: String): Pair<String, String?> {
        val lines = text.trimEnd().lines()
        val last = lines.lastOrNull() ?: return text to null
        if (lines.size > 1 && dash.containsMatchIn(last)) return lines.dropLast(1).joinToString("\n").trimEnd() to "— " + last.replace(dash, "")
        // "Words. — Author" on one line.
        val m = Regex("""^(.*\S)\s+(—|–|--)\s*([^—–]+)$""").find(text.trim())
        // Only a short name-like tail counts (a capital, six words at most): "the ferry — late again — left at
        // six" is a sentence with dashes, not an attribution.
        val who = m?.groupValues?.get(3)?.trim()
        if (m != null && who != null && who.first().isUpperCase() && who.split(Regex("\\s+")).size <= 6) return m.groupValues[1] to "— $who"
        return text to null
    }
}

/** Notes at the end of the chapter: a short rule, then each note with its figure hung in the margin. */
@Composable
private fun FootnotesBlock(b: MdBlock.Footnotes, ann: (String) -> AnnotatedString) {
    val pal = com.daffyderp.rhylotic.core.designsystem.Rhy.palette
    val t = com.daffyderp.rhylotic.core.designsystem.Rhy.type
    Column(Modifier.fillMaxWidth().padding(top = 16.dp).semantics { contentDescription = "Notes" }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth(0.28f).height(1.dp).background(pal.inkFaint))
        for ((n, _, text) in b.notes) {
            Row(Modifier.fillMaxWidth()) {
                Text(
                    n.toString(), style = t.reading.copy(fontSize = 13.sp, color = pal.accent, fontFeatureSettings = "lnum, tnum"),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    modifier = Modifier.width(22.dp).padding(end = 6.dp),
                )
                Text(ann(text), style = t.reading.copy(fontSize = 14.sp, lineHeight = 21.sp, color = pal.inkSoft), modifier = Modifier.weight(1f))
            }
        }
    }
}
