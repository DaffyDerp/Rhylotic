package com.daffyderp.rhylotic

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Switching Write and Read doesn't make blocks jump: a list's rows step at the same pitch in both
 * (1.3x the leading), and a quote is indented the same, with the same kind of mark.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WriteReadParityTest {
    @get:Rule val compose = createComposeRule()

    private val body = "Intro paragraph.\n\n- [x] Cut the prologue\n- [ ] Rename Calloway\n- [ ] Check the tide tables\n\n> Every draft is a map of an island.\n\nAfter."
    private var formatted by mutableStateOf(false)

    private fun show() = compose.setContent {
        RhyloticTheme { EditorContent(SampleData.editorRaw.copy(body = body, formatted = formatted), emptyList(), emptyList(), EditorActions()) }
    }

    @Test fun taskRowsStepAtThePitchInWriteAndRead() {
        show()
        val v = compose.liveEditor()
        val l = v.layout
        val write = listOf("Cut", "Rename", "Check").map { l.getLineTop(l.getLineForOffset(body.indexOf(it))).toFloat() }.zipWithNext { a, b -> b - a }
        compose.runOnIdle { formatted = true }
        compose.waitForIdle()
        val lines = body.split("\n")
        val read = listOf("Cut", "Rename", "Check").map { w -> compose.onNode(hasTestTag("list-row-${lines.indexOfFirst { w in it }}"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top }.zipWithNext { a, b -> b - a }
        val leading = with(compose.density) { 28f * fontScale * density }
        for (p in write + read) assertEquals("a row's pitch is 1.3x the leading (Write $write, Read $read)", leading * 1.3f, p, 3f)
        for (i in write.indices) assertEquals("Write and Read step alike", write[i], read[i], 3f)
    }

    @Test fun aQuoteIsIndentedAlikeWithAHangingMarkInBoth() {
        show()
        val v = compose.liveEditor()
        val e = v.editableText
        val q = body.indexOf("> Every")
        val spans = e.getSpans(q, q + 3, android.text.style.LeadingMarginSpan::class.java).filter { e.getSpanStart(it) == q }
        assertTrue("Write hangs a mark (not a bar): ${spans.map { it.javaClass.simpleName }}", spans.any { it.javaClass.simpleName == "QuoteMarkSpan" } && spans.none { it.javaClass.simpleName == "QuoteBarSpan" })
        val writeIndent = spans.sumOf { it.getLeadingMargin(true) }.toFloat()
        compose.runOnIdle { formatted = true }
        compose.waitForIdle()
        val quote = compose.onNode(hasTestTag("read-quote"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val para = compose.onNode(hasText("Intro paragraph."), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("Read's quote is indented as Write's", writeIndent, quote.left - para.left, 1.5f)
    }

    // ----- the whole sample note, Write beside Read -----

    private val sample = SampleData.body
    private var sampleFormatted by mutableStateOf(false)

    /** First-line baselines in the window, Write's from its layout, Read's from each block's text layout. */
    private val blocks = listOf("Mara takes", "To do", "Cut the prologue", "Rename", "Check the March", "Every draft", "Scene", "The quay", "The crossing |", "target:")

    private fun writeBaselines(): Map<String, Float> {
        val v = compose.liveEditor()
        val l = v.layout
        val loc = IntArray(2).also { v.getLocationInWindow(it) }
        return blocks.associateWith { b ->
            val at = sample.indexOf(b).let { if (b == "The crossing |") sample.indexOf("| The crossing") + 2 else it }
            assertTrue("$b in the sample", at >= 0)
            (loc[1] + v.totalPaddingTop + l.getLineBaseline(l.getLineForOffset(at)) - v.scrollY).toFloat()
        }
    }

    private fun readBaselines(): Map<String, Float> = blocks.associateWith { b ->
        val node = when (b) {
            "Scene" -> compose.onNode(hasTestTag("table-cell-0-0"), useUnmergedTree = true)
            "The quay" -> compose.onNode(hasTestTag("table-cell-1-0"), useUnmergedTree = true)
            "The crossing |" -> compose.onNode(hasTestTag("table-cell-2-0"), useUnmergedTree = true)
            else -> compose.onNode(hasText(b, substring = true), useUnmergedTree = true)
        }.fetchSemanticsNode()
        val results = ArrayList<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        // The code's text node includes its well's padding (the same above and below its lines).
        val inset = if (b == "target:") (node.boundsInWindow.height - results.first().size.height) / 2f else 0f
        node.boundsInWindow.top + inset + results.first().firstBaseline
    }

    @Test fun theSampleNoteSitsTheSameInWriteAndRead() {
        compose.setContent {
            RhyloticTheme { EditorContent(SampleData.editorRaw.copy(formatted = sampleFormatted), emptyList(), emptyList(), EditorActions(), initialCursor = sample.indexOf("island") + 2) }
        }
        val v = compose.liveEditor()
        compose.runOnUiThread { v.isFocusedForStyling = true }
        compose.waitForIdle()
        // Off the cursor's line no syntax is drawn: every Markdown character is under a span that draws none of it.
        val e = v.editableText
        val cursorLine = sample.lastIndexOf('\n', sample.indexOf("island")) + 1 until sample.indexOf('\n', sample.indexOf("island"))
        val drawsNothing = setOf("HiddenSpan", "CheckboxSpan")
        for (i in sample.indices) {
            if (i in cursorLine || sample[i] !in "*[]`#|>~=") continue
            val covers = e.getSpans(i, i + 1, android.text.style.ReplacementSpan::class.java).filter { e.getSpanStart(it) <= i && e.getSpanEnd(it) > i }
            val hidden = covers.any { it.javaClass.simpleName in drawsNothing || (it.javaClass.simpleName == "CellGapSpan" && (it.javaClass.getMethod("getPipeAt").invoke(it) as Float) < 0f) }
            assertTrue("'${sample[i]}' at $i (\"${sample.substring(maxOf(0, i - 8), minOf(sample.length, i + 8)).replace("\n", "⏎")}\") is drawn in Write", hidden)
        }
        val write = writeBaselines()
        compose.runOnIdle { sampleFormatted = true }
        compose.waitForIdle()
        val read = readBaselines()
        val report = blocks.joinToString("\n") { b -> "  %-16s write %7.1f  read %7.1f  diff %+6.1f".format(b, write[b], read[b], write.getValue(b) - read.getValue(b)) }
        println("Write vs Read baselines:\n$report")
        for (b in blocks) assertEquals("$b: Write and Read baselines\n$report", read.getValue(b), write.getValue(b), 3f)
    }
}
