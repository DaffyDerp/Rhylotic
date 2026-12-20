package com.daffyderp.rhylotic

import android.text.style.BackgroundColorSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.style.TextDecoration
import com.daffyderp.rhylotic.core.designsystem.PaperPalette
import com.daffyderp.rhylotic.core.designsystem.highlightWash
import com.daffyderp.rhylotic.feature.notes.ToolbarAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The full format bar, used through the real app on a phone: every tool is there by name, acts on
 * the selection or the line, and is one step Undo takes back; underline and coloured highlights
 * are drawn in Write and in Read.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class FormatBarThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app by lazy { ThroughTheApp(compose) }

    private val start = "Plain words here.\nSecond line."

    private fun writeTheNote() {
        app.pastWelcome()
        app.newNote("Format bar")
        app.type(start)
        app.settle("the note typed") { app.text() == start }
    }

    @Test fun everyToolActsAndIsOneUndoStep() {
        writeTheNote()
        assertTrue("the bar has more than seven tools", ToolbarAction.entries.size > 7)
        assertTrue("its end fades while more tools lie past the edge", app.has(hasTestTag("format-tools-more")))
        val changed = mutableListOf<String>()
        for (a in ToolbarAction.entries) {
            // Table and Highlight open something (tested below); Outdent needs an indent to take away.
            if (a == ToolbarAction.TABLE || a == ToolbarAction.HIGHLIGHT || a == ToolbarAction.OUTDENT) continue
            app.select("words")
            app.tool(a.label)
            val after = app.text()
            assertNotEquals("${a.label} changed the text", start, after)
            changed += a.label
            app.undo()
            app.settle("${a.label} undone in one step") { app.text() == start }
        }
        assertEquals(ToolbarAction.entries.size - 3, changed.size)
        // Outdent takes back what Indent gave, and is itself one step.
        app.select("Second")
        app.tool("Indent")
        assertEquals("Plain words here.\n  Second line.", app.text())
        app.tool("Outdent")
        assertEquals(start, app.text())
        app.undo()
        app.settle("Outdent undone in one step") { app.text() == "Plain words here.\n  Second line." }
    }

    /** A tool used straight after typing is its own step: Undo takes the tool back, not the word typed before it. */
    @Test fun aToolNeverJoinsTheWordTypedBeforeIt() {
        writeTheNote()
        app.cursorAt(start.length)
        app.type(" end")
        app.tool("Tag")
        assertEquals("$start end#", app.text())
        app.undo()
        app.settle("only the # undone") { app.text() == "$start end" }
    }

    @Test fun underlineAndHighlightShowInWriteAndRead() {
        writeTheNote()
        app.select("words")
        app.tool("Underline")
        assertEquals("Plain <u>words</u> here.\nSecond line.", app.text())
        val v = compose.liveEditor()
        val s = v.editableText
        val at = s.indexOf("words")
        assertTrue("Write underlines the words", s.getSpans(at, at + 5, UnderlineSpan::class.java).any { s.getSpanStart(it) <= at && s.getSpanEnd(it) >= at + 5 })

        app.select("Second")
        app.tool("Highlight")
        app.settle("the colours") { app.has(hasTestTag("highlight-colours")) }
        app.tapDesc("Highlight green")
        assertEquals("Plain <u>words</u> here.\n<mark class=\"green\">Second</mark> line.", app.text())
        assertTrue("the colours go once one is chosen", !app.has(hasTestTag("highlight-colours")))
        val s2 = v.editableText
        val g = s2.indexOf("Second")
        val green = PaperPalette.highlightWash("green").toArgb()
        assertTrue("Write washes the words green", s2.getSpans(g, g + 6, BackgroundColorSpan::class.java).any { it.backgroundColor == green })

        // Read: the same words underlined and washed.
        app.read()
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        val texts = nodes.flatMap { it.config[SemanticsProperties.Text] }
        val para = texts.first { it.text.contains("words here") }
        assertTrue("Read underlines the words", para.spanStyles.any { r -> r.item.textDecoration == TextDecoration.Underline && para.text.substring(r.start, r.end) == "words" })
        val second = texts.first { it.text.contains("Second line") }
        assertTrue("Read washes them green", second.spanStyles.any { r -> r.item.background.toArgb() == green && second.text.substring(r.start, r.end) == "Second" })
        assertTrue("no tag is shown in Read", texts.none { it.text.contains("<u>") || it.text.contains("<mark") })
    }

    @Test fun tableOpensTheTableEditorAndHeadingsAreNamed() {
        writeTheNote()
        for (h in listOf("Heading 1", "Heading 2", "Heading 3")) assertTrue("$h is named", app.has(hasContentDescription(h)))
        app.cursorAt(start.length)
        app.tool("Table")
        app.settle("the table editor") { app.shows("Cancel") || app.shows("Insert table") || app.has(hasTestTag("table-editor")) }
    }
}
