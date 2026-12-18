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

/** Block-level pieces of a Markdown document, produced by [parseBlocks]. */
internal sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class ListItem(val text: String, val depth: Int, val marker: String, val checked: Boolean?) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class Code(val text: String) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
    data object Rule : MdBlock
}

private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
private val listRe = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(\\[([ xX])]\\s+)?(.*)$")

internal fun parseBlocks(md: String): List<MdBlock> {
    val out = mutableListOf<MdBlock>()
    val lines = md.replace("\r\n", "\n").lines()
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
                )
            }
            t.startsWith(">") -> { flush(); out += MdBlock.Quote(t.removePrefix(">").trim()) }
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
            g[9].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) { append(" ${g[9]} ") }
            g[10].isNotEmpty() -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { append(g[10]) }
        }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

@Composable
internal fun MarkdownView(
    md: String,
    onWikiLink: (String) -> Unit,
    onToggleTask: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val blocks = remember(md) { parseBlocks(md) }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val uri = LocalUriHandler.current
    val open: (String) -> Unit = { url -> runCatching { uri.openUri(url) } }
    fun ann(t: String) = inline(t, colors.primary, colors.surfaceContainerHigh, onWikiLink, open)
    var taskIndex = 0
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
                    val idx = if (b.checked != null) taskIndex++ else -1
                    Row(Modifier.padding(start = (b.depth * 18).dp), verticalAlignment = Alignment.Top) {
                        if (b.checked != null) {
                            androidx.compose.material3.Checkbox(
                                checked = b.checked,
                                onCheckedChange = { onToggleTask(idx) },
                                modifier = Modifier.size(28.dp).padding(end = 4.dp),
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
                    style = type.bodyMedium.copy(fontFamily = FontFamily.Monospace),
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
            }
        }
    }
}

private val taskRe = Regex("""^(\s*(?:[-*+]|\d+[.)])\s+\[)([ xX])(])""", RegexOption.MULTILINE)

/** Flips the [index]th checkbox in the Markdown source. */
internal fun toggleTask(md: String, index: Int): String {
    var n = 0
    return taskRe.replace(md) { m ->
        if (n++ == index) m.groupValues[1] + (if (m.groupValues[2] == " ") "x" else " ") + m.groupValues[3] else m.value
    }
}
