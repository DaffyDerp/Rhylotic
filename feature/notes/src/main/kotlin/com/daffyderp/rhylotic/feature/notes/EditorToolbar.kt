package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyActionChip
import com.daffyderp.rhylotic.core.designsystem.RhyRule
import com.daffyderp.rhylotic.core.designsystem.highlightWash
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.model.Highlights
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The format bar, docked above the keyboard while writing: the Insert button (+) at its start, then
 * every formatting tool in one row that scrolls sideways, in three groups (the words: headings,
 * emphasis, highlight, code; the blocks: quote, lists, indent; things to put in: divider, links,
 * table, callout, code block, footnote, date), its end fading while more lies past the edge. When a
 * `[[` link is being typed, matching note titles appear above the tools; when Highlight is chosen,
 * its colours.
 */
@Composable
internal fun EditorToolbar(
    linkQuery: String?,
    suggestions: List<String>,
    onPickSuggestion: (String) -> Unit,
    onAction: (ToolbarAction) -> Unit,
    modifier: Modifier = Modifier,
    /** The + button: the Insert menu. Null hides it. */
    onInsert: (() -> Unit)? = null,
    insertOpen: Boolean = false,
    /** The highlight colours are showing (Highlight was tapped): pick one, or None. */
    highlightOpen: Boolean = false,
    onHighlight: (String?) -> Unit = {},
) {
    // The tools on the dock's paper, the full width, under the text rather than floating over it.
    val p = Rhy.palette
    // The tools' words (H1, HIGHLIGHT, None, titles) grow with the text only to 1.3x, as the view
    // switch's do, so the bar keeps its row of 48 dp tools at 2.0x on a 360 dp phone.
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, density.fontScale.coerceAtMost(TOOLBAR_MAX_FONT_SCALE)),
    ) {
    Box(modifier.fillMaxWidth().testTag("editor-toolbar")) {
        Column(Modifier.fillMaxWidth()) {
            if (linkQuery != null) {
                // Whole titles, never cut short: the row scrolls, its end fading while more lie past it.
                val scroll = rememberScrollState()
                MoreEdge(scroll, p.page, Modifier.readingColumn(), tag = "link-suggestions-more") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 4.dp).testTag("link-suggestions"),
                ) {
                    if (suggestions.isEmpty()) {
                        Text(
                            if (linkQuery.isBlank()) "Type a note's name" else "No note called “$linkQuery” yet; it will be created when you tap the link",
                            style = Rhy.type.caption,
                            color = p.inkSoft,
                            modifier = Modifier.heightIn(min = 48.dp).padding(vertical = 14.dp),
                        )
                    }
                    suggestions.forEach { title ->
                        RhyActionChip(
                            onClick = { onPickSuggestion(title) },
                            label = { Text(title, maxLines = 1, softWrap = false) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                }
                RhyRule()
            }
            if (highlightOpen) {
                HighlightRow(onHighlight)
                RhyRule()
            }
            // As wide as the text column at most, and centred under it: on a tablet the tools stay
            // together under the words; the strip they sit on runs the full width.
            Row(Modifier.readingColumn().testTag("format-tools"), verticalAlignment = Alignment.CenterVertically) {
                if (onInsert != null) {
                    // Insert stays put while the tools scroll beside it: the way in to pictures, sketches, tables…
                    IconButton(onClick = onInsert, modifier = Modifier.padding(start = 2.dp).semantics { selected = insertOpen }.testTag("insert-button")) {
                        Box(
                            Modifier.size(32.dp).background(if (insertOpen) p.accentWash else p.sunken, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Icon(RhyIcons.Add, contentDescription = if (insertOpen) "Close the Insert menu" else "Insert", tint = if (insertOpen) p.accentDeep else p.ink, modifier = Modifier.size(20.dp)) }
                    }
                }
                val scroll = rememberScrollState()
                MoreEdge(scroll, p.page, Modifier.weight(1f), tag = "format-tools-more") {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 4.dp).testTag("format-tools-row"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        var group: ToolbarGroup? = null
                        // The tools as the person arranged them in Settings → Customise (all of them, in
                        // their groups, until they change it).
                        val layout = LocalToolbarLayout.current
                        val tools = remember(layout) { layout.arrange(ToolbarAction.entries) { it.name } }
                        tools.forEach { a ->
                            // A short hairline between groups, as a rule between sections of a page.
                            if (group != null && a.group != group) GroupRule()
                            group = a.group
                            ToolButton(a, selected = a == ToolbarAction.HIGHLIGHT && highlightOpen, onClick = { onAction(a) })
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }
    }
}
}

/** The format bar's words stop growing with the system text size here. */
private const val TOOLBAR_MAX_FONT_SCALE = 1.3f

/** One tool: its Rhylotic Line icon, or for headings the level set in small capitals ("H1"). */
@Composable
private fun ToolButton(a: ToolbarAction, selected: Boolean, onClick: () -> Unit) {
    val p = Rhy.palette
    IconButton(onClick = onClick, modifier = Modifier.semantics { if (selected) this.selected = true }) {
        val ink = if (selected) p.accent else p.ink
        when {
            a.icon != null -> Icon(a.icon, contentDescription = a.label, tint = ink)
            else -> Text(
                a.glyph.orEmpty(),
                style = Rhy.type.meta.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                color = ink,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.semantics { contentDescription = a.label },
            )
        }
    }
}

@Composable
private fun GroupRule() {
    val p = Rhy.palette
    Box(Modifier.padding(horizontal = 4.dp).width(1.dp).height(22.dp).background(p.inkFaint.copy(alpha = 0.45f))) // faint-ok: a hairline between groups, not text
}

/** The highlight colours: a swatch for each (its wash, as the words will wear it), then None. */
@Composable
private fun HighlightRow(onPick: (String?) -> Unit) {
    val p = Rhy.palette
    val scroll = rememberScrollState()
    MoreEdge(scroll, p.page, Modifier.readingColumn(), tag = "highlight-colours-more") {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(scroll).padding(horizontal = 12.dp, vertical = 2.dp).testTag("highlight-colours"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("HIGHLIGHT", style = Rhy.type.overline, color = p.inkSoft, maxLines = 1, softWrap = false, modifier = Modifier.padding(end = 4.dp))
            for (name in Highlights.NAMES) {
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = "Highlight") { onPick(name) }
                        .semantics { contentDescription = "Highlight ${Highlights.label(name).lowercase()}" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(28.dp).background(p.highlightWash(name), CircleShape).border(1.dp, p.inkFaint.copy(alpha = 0.5f), CircleShape)) // faint-ok: the swatch's edge, not text
                }
            }
            Box(
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { onPick(null) }.padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text("None", style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = p.ink, maxLines = 1, softWrap = false) }
        }
    }
}

/**
 * The selection menu's Format, in the dock over the format bar: FORMAT in small caps, then the
 * emphasis tools by name (Bold, Italic, Underline, Strikethrough, Highlight, Code) as chips that
 * act on the words still selected; the row scrolls, its end fading, rather than wrap.
 */
@Composable
internal fun FormatSlip(onAction: (ToolbarAction) -> Unit, onClose: () -> Unit) {
    val p = Rhy.palette
    val scroll = rememberScrollState()
    val tools = listOf(ToolbarAction.BOLD, ToolbarAction.ITALIC, ToolbarAction.UNDERLINE, ToolbarAction.STRIKE, ToolbarAction.HIGHLIGHT, ToolbarAction.CODE)
    Row(Modifier.readingColumn().testTag("format-slip"), verticalAlignment = Alignment.CenterVertically) {
        MoreEdge(scroll, p.page, Modifier.weight(1f), tag = "format-slip-more") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(scroll).padding(start = 12.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("FORMAT", style = Rhy.type.overline, color = p.inkSoft, maxLines = 1, softWrap = false, modifier = Modifier.padding(end = 4.dp))
                for (a in tools) RhyActionChip(
                    onClick = { onAction(a) },
                    label = { Text(if (a == ToolbarAction.CODE) "Code" else a.label, maxLines = 1, softWrap = false) },
                    leadingIcon = a.icon?.let { icon -> { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) } },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        IconButton(onClick = onClose) { Icon(RhyIcons.Close, contentDescription = "Close Format", tint = p.ink) }
    }
}

/** The format bar's groups, in order. */
enum class ToolbarGroup { TEXT, BLOCKS, INSERT }

/**
 * The format bar's tools. Most change the text as a pure function ([apply]: one edit, so one undo
 * step); Table and Highlight need more than the text (the table editor, a colour) and are handled
 * by the screen, so [apply] returns null for them.
 */
enum class ToolbarAction(val label: String, val icon: ImageVector?, val group: ToolbarGroup, val glyph: String? = null) {
    H1("Heading 1", null, ToolbarGroup.TEXT, "H1"),
    H2("Heading 2", null, ToolbarGroup.TEXT, "H2"),
    H3("Heading 3", null, ToolbarGroup.TEXT, "H3"),
    BOLD("Bold", RhyIcons.Bold, ToolbarGroup.TEXT),
    ITALIC("Italic", RhyIcons.Italic, ToolbarGroup.TEXT),
    UNDERLINE("Underline", RhyIcons.Underline, ToolbarGroup.TEXT),
    STRIKE("Strikethrough", RhyIcons.Strike, ToolbarGroup.TEXT),
    HIGHLIGHT("Highlight", RhyIcons.Highlight, ToolbarGroup.TEXT),
    CODE("Inline code", RhyIcons.Code, ToolbarGroup.TEXT),
    QUOTE("Quote", RhyIcons.Quote, ToolbarGroup.BLOCKS),
    BULLETS("Bulleted list", RhyIcons.List, ToolbarGroup.BLOCKS),
    NUMBERED("Numbered list", RhyIcons.NumberedList, ToolbarGroup.BLOCKS),
    TASK("Checklist", RhyIcons.Checkbox, ToolbarGroup.BLOCKS),
    INDENT("Indent", RhyIcons.Indent, ToolbarGroup.BLOCKS),
    OUTDENT("Outdent", RhyIcons.Outdent, ToolbarGroup.BLOCKS),
    LINK("Link to a note", RhyIcons.Link, ToolbarGroup.INSERT),
    WEB_LINK("Web link", RhyIcons.Globe, ToolbarGroup.INSERT),
    DIVIDER("Divider", RhyIcons.Divider, ToolbarGroup.INSERT),
    TABLE("Table", RhyIcons.Table, ToolbarGroup.INSERT),
    CALLOUT("Callout", RhyIcons.Callout, ToolbarGroup.INSERT),
    CODE_BLOCK("Code block", RhyIcons.CodeBlock, ToolbarGroup.INSERT),
    FOOTNOTE("Footnote", RhyIcons.Footnote, ToolbarGroup.INSERT),
    TIMESTAMP("Date and time", RhyIcons.Clock, ToolbarGroup.INSERT),
    TAG("Tag", RhyIcons.Tag, ToolbarGroup.INSERT),
    ;

    fun apply(e: Edit, now: java.time.LocalDateTime = java.time.LocalDateTime.now()): Edit? = when (this) {
        H1 -> MarkdownEditing.heading(e, 1)
        H2 -> MarkdownEditing.heading(e, 2)
        H3 -> MarkdownEditing.heading(e, 3)
        BOLD -> MarkdownEditing.wrap(e, "**")
        ITALIC -> MarkdownEditing.wrap(e, "_")
        UNDERLINE -> MarkdownEditing.wrapPair(e, "<u>", "</u>")
        STRIKE -> MarkdownEditing.wrap(e, "~~")
        HIGHLIGHT -> null
        CODE -> MarkdownEditing.wrap(e, "`")
        QUOTE -> MarkdownEditing.toggleQuote(e)
        BULLETS -> MarkdownEditing.toggleList(e, "- ")
        NUMBERED -> MarkdownEditing.toggleNumbered(e)
        TASK -> MarkdownEditing.toggleList(e, "- [ ] ")
        INDENT -> MarkdownEditing.indent(e)
        OUTDENT -> MarkdownEditing.outdent(e)
        LINK -> MarkdownEditing.link(e)
        WEB_LINK -> MarkdownEditing.webLink(e)
        DIVIDER -> MarkdownEditing.divider(e)
        TABLE -> null
        CALLOUT -> MarkdownEditing.callout(e)
        CODE_BLOCK -> MarkdownEditing.codeBlock(e)
        FOOTNOTE -> MarkdownEditing.footnote(e)
        TIMESTAMP -> MarkdownEditing.timestamp(e, now)
        TAG -> Edit(e.text.substring(0, e.start) + "#" + e.text.substring(e.end), e.start + 1)
    }
}
