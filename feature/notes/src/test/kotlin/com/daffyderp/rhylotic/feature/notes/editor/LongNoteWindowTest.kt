package com.daffyderp.rhylotic.feature.notes.editor

import android.graphics.Typeface
import android.os.Looper
import android.view.View
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A long note is written a window at a time (see [NoteWindow]): these check that the whole note
 * is still what is reported, saved, undone, searched and jumped to, and that nothing is lost or
 * doubled where the window's edges move.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LongNoteWindowTest {
    private lateinit var v: LiveEditText
    private var reported: Triple<String, Int, Int>? = null
    private val theme = LiveTheme(
        ink = 0xFF111111.toInt(), inkSoft = 0xFF555555.toInt(), inkFaint = 0xFF999999.toInt(), accent = 0xFF7B2C30.toInt(), onAccent = -1,
        accentWash = 0x337B2C30, highlight = 0x55FFDD00, codeWell = 0x22000000, match = 0x55FFDD00, matchCurrent = 0x99FFDD00.toInt(),
        calloutNote = 0x22000000, calloutWarning = 0x22FF0000, calloutTip = 0x2200FF00,
        textSize = 40f, lineHeight = 1.6f,
        face = { w, it, _ -> Typeface.create(Typeface.SERIF, if (w >= 600) (if (it) Typeface.BOLD_ITALIC else Typeface.BOLD) else if (it) Typeface.ITALIC else Typeface.NORMAL) },
    )

    /** A manuscript of [chapters] chapters, each with its own words, so any stretch of it is found once. */
    private fun manuscript(chapters: Int = 40): String = buildString {
        for (c in 1..chapters) {
            append("# Chapter ").append(c).append("\n\n")
            for (p in 1..6) {
                append("Chapter ").append(c).append(" paragraph ").append(p).append(": ")
                repeat(30) { w -> append("word").append(c).append('x').append(p).append('y').append(w).append(if (w % 5 == 4) ", *soft* " else " ") }
                append("end.\n\n")
            }
            if (c == 20) append("```\n").append((0 until 60).joinToString("\n") { "code line $it" }).append("\n```\n\n")
        }
    }

    @Before fun setUp() {
        v = LiveEditText(ApplicationProvider.getApplicationContext())
        v.theme = theme
        v.smartTypography = false
        v.layoutParams = android.view.ViewGroup.LayoutParams(1080, 2000)
        v.onChange = { t, a, b -> reported = Triple(t, a, b) }
    }

    /** Opens [doc] with the cursor at [sel], laid out on a phone-sized page that scrolls itself. */
    private fun open(doc: String, sel: Int) {
        v.setMarkdown(doc, sel)
        layOut()
    }

    private fun layOut() {
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1080, 2000)
        idle()
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun type(s: String) { for (c in s) v.editableText.insert(v.selectionStart, c.toString()) }

    /** The window's text is exactly the note's text at the window's place, and it sits on line boundaries. */
    private fun assertWhole(doc: String) {
        assertEquals("the note", doc, v.textString())
        val w = v.windowForTest
        assertEquals("the window", doc.substring(w.first, w.last + 1), v.text.toString())
        if (w.first > 0) assertEquals("the window starts a line", '\n', doc[w.first - 1])
        if (w.last + 1 < doc.length) assertEquals("the window ends a line", '\n', doc[w.last + 1])
    }

    @Test fun aLongNoteIsHeldAWindowAtATimeAndAShortOneWhole() {
        val doc = manuscript()
        assertTrue(doc.length > 3 * NoteWindow.WINDOWED_ABOVE)
        open(doc, doc.length / 2)
        // Without the window the view held all of it, and laid out and exposed every character.
        assertTrue("the view holds ${v.length()} of ${doc.length}", v.length() < doc.length / 2)
        assertTrue(doc.length / 2 in v.windowForTest)
        assertEquals(doc.length / 2, v.docSelectionStart)
        assertWhole(doc)
        val short = "# Notes\n\nA short one."
        v.setMarkdown(short, 3)
        assertEquals(0 until short.length, v.windowForTest)
        assertEquals(short, v.text.toString())
    }

    @Test fun typingReportsTheWholeNoteInItsOwnOffsets() {
        val doc = manuscript()
        open(doc, doc.length / 2)
        v.requestFocus()
        type("abc")
        val expected = doc.substring(0, doc.length / 2) + "abc" + doc.substring(doc.length / 2)
        val (text, a, b) = reported!!
        assertEquals(expected, text)
        assertEquals(doc.length / 2 + 3, a); assertEquals(a, b)
        // The edits handed on (to carry find's highlights) are in the note's offsets too.
        assertEquals(listOf(TextEdit(doc.length / 2, 0, 1), TextEdit(doc.length / 2 + 1, 0, 1), TextEdit(doc.length / 2 + 2, 0, 1)), v.takeEdits())
        assertWhole(expected)
    }

    @Test fun editsRightAtTheWindowsEdgesLandInTheRightPlace() {
        val doc = manuscript()
        open(doc, doc.length / 2)
        val w = v.windowForTest
        // The window's first character and its last.
        v.editableText.insert(0, "START")
        v.editableText.insert(v.length(), "END")
        var model = doc.substring(0, w.first) + "START" + doc.substring(w.first, w.last + 1) + "END" + doc.substring(w.last + 1)
        assertWhole(model)
        // A deletion across the first line's end.
        val nl = v.text.indexOf('\n')
        v.editableText.delete(nl - 2, nl + 1)
        model = model.removeRange(w.first + nl - 2, w.first + nl + 1)
        assertWhole(model)
    }

    @Test fun theWindowGrowsAndSlidesWithoutLosingOrDoublingText() {
        var model = manuscript(60)
        open(model, model.length / 2)
        val rnd = java.util.Random(7)
        val starts = HashSet<Int>(); var grew = 0
        repeat(120) { step ->
            val before = v.windowForTest
            when (rnd.nextInt(6)) {
                0 -> { // type somewhere in the window, the way a keyboard does
                    val at = rnd.nextInt(v.length() + 1)
                    v.setSelection(at)
                    val s = listOf("x", "word ", "\n", "two words")[rnd.nextInt(4)]
                    val docAt = v.docSelectionStart
                    type(s)
                    model = model.substring(0, docAt) + s + model.substring(docAt)
                }
                1 -> { // delete a little
                    val a = rnd.nextInt(v.length().coerceAtLeast(1)); val b = (a + rnd.nextInt(30)).coerceAtMost(v.length())
                    val ws = v.windowForTest.first
                    v.editableText.delete(a, b)
                    model = model.removeRange(ws + a, ws + b)
                }
                2 -> v.setDocSelection(rnd.nextInt(model.length + 1)) // jump (the outline, find)
                3 -> { v.scrollTo(0, rnd.nextInt((v.layout?.height ?: 1).coerceAtLeast(1))); v.followDoc() } // scroll
                4 -> { v.setSelection(0); v.followDoc() } // the cursor at the window's top edge
                else -> { v.setSelection(v.length()); v.followDoc() } // and at its bottom edge
            }
            idle()
            try { assertWhole(model) } catch (e: AssertionError) { throw AssertionError("step $step: ${e.message}", e) }
            starts += v.windowForTest.first
            if (v.windowForTest.first < before.first || v.windowForTest.last > before.last) grew++
        }
        // It really moved: jumped, grew at both ends, and was trimmed.
        assertTrue("window starts seen: ${starts.size}, grew $grew times", starts.size > 20 && grew > 10)
        assertTrue("the window stays bounded (${v.length()})", v.length() <= NoteWindow.MAX + 4 * NoteWindow.CHUNK)
    }

    @Test fun theCursorNearAnEdgeBringsMoreIn() {
        val doc = manuscript()
        open(doc, doc.length / 2)
        val before = v.windowForTest
        v.setSelection(5)
        v.followDoc()
        val after = v.windowForTest
        assertTrue("grew upwards: $before -> $after", after.first < before.first)
        assertEquals("the cursor stays on the same character", before.first + 5, v.docSelectionStart)
        assertWhole(doc)
        v.setSelection(v.length() - 5)
        v.followDoc()
        assertTrue(v.windowForTest.last > after.last)
        assertWhole(doc)
    }

    @Test fun undoAndRedoWorkAcrossWindows() {
        val doc = manuscript()
        open(doc, 100)
        v.requestFocus()
        type("first ")
        v.history.seal()
        val far = doc.length - 200
        v.setDocSelection(far + 6)
        assertTrue("moved away", 100 !in v.windowForTest)
        type("second")
        val both = doc.substring(0, 100) + "first " + doc.substring(100, far) + "second" + doc.substring(far)
        assertWhole(both)
        v.undo()
        assertWhole(doc.substring(0, 100) + "first " + doc.substring(100))
        v.undo()
        // The first edit was outside the window: the window came back to it, with the cursor.
        assertWhole(doc)
        assertEquals(100, v.docSelectionStart)
        assertEquals(doc, reported!!.first)
        v.redo(); v.redo()
        assertWhole(both)
    }

    @Test fun aKeystrokesFixUpIsOneUndoStepInAWindow() {
        val doc = manuscript().replace("Chapter 30 paragraph 3: ", "- a list item ")
        val at = doc.indexOf("- a list item ") + "- a list item ".length
        open(doc, at)
        assertTrue(v.windowForTest.first > 0)
        v.requestFocus()
        type("\n")
        val continued = doc.substring(0, at) + "\n- " + doc.substring(at)
        assertWhole(continued)
        v.undo()
        assertWhole(doc)
        assertEquals(at, v.docSelectionStart)
    }

    @Test fun changesFromOutsideBeforeAfterAndAcrossTheWindow() {
        val doc = manuscript()
        open(doc, doc.length / 2)
        val view = v.editableText
        val w = v.windowForTest
        // Before the window (a toolbar command on the title, say): the view's text is left alone.
        val t1 = doc.replaceFirst("# Chapter 1\n", "# Chapter One\n")
        v.replaceWith(t1, doc.length / 2 + 2)
        assertWhole(t1)
        assertSame(view, v.editableText)
        assertEquals(w.first + 2, v.windowForTest.first)
        // After it.
        val t2 = t1.replace("# Chapter 40\n", "# The last chapter\n")
        v.replaceWith(t2, doc.length / 2 + 2)
        assertWhole(t2)
        // Across it (Replace all): a new window on the new text.
        val t3 = t2.replace("paragraph", "para")
        v.replaceWith(t3, 10)
        assertWhole(t3)
        assertEquals(10, v.docSelectionStart)
        // Each was one undo step.
        v.undo(); assertWhole(t2)
        v.undo(); assertWhole(t1)
        v.undo(); assertWhole(doc)
    }

    @Test fun anOutlineJumpIntoAPartNotLoadedYet() {
        val doc = manuscript()
        open(doc, 0)
        val heading = doc.indexOf("# Chapter 37\n")
        assertTrue(heading !in v.windowForTest)
        v.setDocSelection(heading)
        assertTrue(heading in v.windowForTest)
        assertEquals(heading, v.docSelectionStart)
        assertTrue(v.text.toString().substring(v.selectionStart).startsWith("# Chapter 37"))
        assertEquals(heading, reported!!.second)
        assertWhole(doc)
    }

    @Test fun findMarksMatchesThroughTheWholeNote() {
        val doc = manuscript()
        open(doc, doc.length / 2)
        val q = "paragraph 4"
        val all = Regex(Regex.escape(q)).findAll(doc).map { it.range }.toList()
        v.setMatches(all, 0)
        // Only those in the window are painted, each on its own words.
        val w = v.windowForTest
        val inWindow = all.filter { it.first >= w.first && it.last <= w.last }
        assertTrue(inWindow.isNotEmpty() && inWindow.size < all.size)
        assertEquals(inWindow.size, v.shownMatches.size)
        for (r in v.shownMatches) assertEquals(q, v.text.substring(r.first, r.last + 1))
        // Going to the first match (far above) brings the window there, painted.
        v.setDocSelection(all[0].first, all[0].last + 1)
        assertTrue(all[0].first in v.windowForTest)
        assertTrue(v.shownMatches.any { it.first + v.windowForTest.first == all[0].first })
        for (r in v.shownMatches) assertEquals(q, v.text.substring(r.first, r.last + 1))
    }

    @Test fun selectAllCopiesAndCutsTheWholeNote() {
        val doc = manuscript()
        open(doc, doc.length / 2)
        v.onTextContextMenuItem(android.R.id.selectAll)
        v.onTextContextMenuItem(android.R.id.copy)
        val clip = ApplicationProvider.getApplicationContext<android.content.Context>().getSystemService(android.content.ClipboardManager::class.java)
        assertEquals(doc, clip.primaryClip!!.getItemAt(0).text.toString())
        v.onTextContextMenuItem(android.R.id.selectAll)
        v.onTextContextMenuItem(android.R.id.cut)
        assertEquals("", v.textString())
        assertEquals("", reported!!.first)
        v.undo()
        assertEquals(doc, v.textString())
    }

    @Test fun aWindowNeverStartsInsideCode() {
        val doc = manuscript()
        val inCode = doc.indexOf("code line 30")
        open(doc, inCode)
        val start = v.windowForTest.first
        assertTrue("starts at or before the fence", start <= doc.indexOf("```\ncode line 0"))
        assertTrue(v.text.toString().contains("```\ncode line 0"))
        assertNotEquals(-1, v.text.indexOf("code line 30"))
        assertWhole(doc)
    }
}
