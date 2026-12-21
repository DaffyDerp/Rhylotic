package com.daffyderp.rhylotic

import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import com.daffyderp.rhylotic.core.model.Markdown
import com.daffyderp.rhylotic.core.model.Outline
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * The writer's pass: a chapter of about 3,000 words drafted on a phone (411 × 891 dp, Paper) only
 * through the UI, the way a novelist would: a new note from the Notes screen, a title, the chapter
 * typed into Write a paragraph at a time (scenes under `#` headings, a list, a quote, emphasis, a
 * link made through the suggestions, a footnote), then the outline, find and replace, focus mode and
 * typewriter scrolling, a word goal, the counts, Undo, Read, version history, and finding the note
 * again from the list. What it measures is printed (the test's standard output) as it goes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class WritersPassDraftTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val data get() = (compose.activity.application as RhyloticApplication).data
    private val log = StringBuilder()
    private fun note(msg: String) { log.appendLine(msg); println("[writers-pass] $msg") }

    /** Lets [ms] pass, on the main looper (saves, the view's posts and animations) and on Compose's clock (effects' delays). */
    private fun idle(ms: Long = 50) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun settle(what: String, timeoutMs: Long = 10_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            idle()
            if (condition()) return
        }
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].joinToString() } +
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true).fetchSemanticsNodes().map { "field: " + it.config[SemanticsProperties.EditableText].text.take(60) }
        throw AssertionError("Timed out waiting for $what. On screen: ${texts.joinToString(" | ")}")
    }

    private fun has(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun hasMerged(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    private fun shows(t: String, sub: Boolean = true) = has(androidx.compose.ui.test.hasText(t, substring = sub))
    private fun back() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; idle() }

    private var taps = 0
    private fun tap(m: SemanticsMatcher) { taps++; compose.onAllNodes(m)[0].performClick(); idle() }
    private fun tapText(t: String) = tap(hasText(t) and hasClickAction())
    private fun menu(item: String) {
        tap(hasContentDescription("More options"))
        settle("the menu item $item") { has(hasText(item)) }
        compose.onNodeWithText(item).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); taps++
        idle()
        settle("the sheet gone") { !has(androidx.compose.ui.test.hasTestTag("note-actions")) }
    }

    /** Keystroke times (ms) for the last [type] call: inserting each character and the editor's own work on it. */
    private val keyTimes = ArrayList<Double>()

    /** Types [text] at the cursor one character at a time, as a keyboard does, timing each keystroke. */
    private fun type(text: String) {
        val v = compose.liveEditor()
        compose.runOnUiThread {
            if (!v.hasFocus()) v.requestFocus()
            for (c in text) {
                val t0 = System.nanoTime()
                v.editableText.insert(v.selectionStart.coerceAtLeast(0), c.toString())
                keyTimes += (System.nanoTime() - t0) / 1e6
            }
        }
        idle()
    }

    private fun stats(xs: List<Double>): String {
        if (xs.isEmpty()) return "n=0"
        val s = xs.sorted()
        return "n=${s.size} median=${"%.2f".format(s[s.size / 2])} p95=${"%.2f".format(s[(s.size * 95) / 100])} max=${"%.2f".format(s.last())} ms"
    }

    /** One keystroke followed by everything it sets off on screen (recomposition, layout, the dock), timed [n] times. */
    private fun probeKeystrokes(label: String, n: Int = 15) {
        val v = compose.liveEditor()
        val withFrame = ArrayList<Double>()
        repeat(n) { i ->
            val t0 = System.nanoTime()
            compose.runOnUiThread { v.editableText.insert(v.selectionStart, if (i % 5 == 4) " " else "x") }
            compose.waitForIdle()
            withFrame += (System.nanoTime() - t0) / 1e6
        }
        // Take the probe's letters out again (as backspaces).
        compose.runOnUiThread { repeat(n) { v.editableText.delete(v.selectionStart - 1, v.selectionStart) } }
        idle()
        note("keystroke+frame at $label (${Markdown.wordCount(compose.noteText())} words): ${stats(withFrame)}")
    }

    /** A sheet (outline, history) is its own window: Back from the test would reach the editor under it, so dismiss the sheet itself. */
    private fun closeSheet() {
        val dismiss = SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)
        val close = hasContentDescription("Close sheet")
        when {
            hasMerged(close) -> compose.onAllNodes(close)[0].performSemanticsAction(SemanticsActions.OnClick)
            hasMerged(dismiss) -> compose.onAllNodes(dismiss)[0].performSemanticsAction(SemanticsActions.Dismiss)
            else -> note("no way to close the sheet found")
        }
        taps++
        idle(500)
    }

    private fun timed(label: String, block: () -> Unit) {
        val t0 = System.nanoTime(); block()
        note("$label took ${"%.0f".format((System.nanoTime() - t0) / 1e6)} ms")
    }

    private fun cursorLineFraction(): Float {
        val v = compose.liveEditor()
        var at = 0f
        compose.runOnUiThread {
            val host = v.scrollHost!!
            val l = v.layout
            val k = l.getLineForOffset(v.selectionStart)
            val loc = IntArray(2); v.getLocationInWindow(loc)
            val hostLoc = IntArray(2); host.getLocationInWindow(hostLoc)
            at = (loc[1] - hostLoc[1] + v.totalPaddingTop + l.getLineTop(k)).toFloat() / host.height
        }
        return at
    }

    private fun focused(desc: String) = compose.onAllNodes(hasContentDescription(desc), useUnmergedTree = true).fetchSemanticsNodes()
        .any { it.config.getOrElse(SemanticsProperties.Focused) { false } }

    private fun pastWelcome() {
        runBlocking { data.settings.setOnboarded(true) }
        settle("the Notes screen") { has(hasContentDescription("New note")) }
    }

    /** Types one of the chapter's paragraphs, the way it would be typed (lists and quotes continue on Enter). */
    private fun typeParagraph(p: String) {
        when {
            p.startsWith("- ") -> {
                val items = p.lines()
                type(items.first())
                // Enter continues the list: the next items are typed without their marker.
                for (item in items.drop(1)) { type("\n"); type(item.removePrefix("- ")) }
            }
            p.contains("{{LINK}}") -> {
                type(p.substringBefore("{{LINK}}"))
                type("[[Ferry")
                settle("link suggestions") { has(hasTestTag("link-suggestions")) && hasMerged(hasText("Ferry timetable") and hasClickAction()) }
                tap(hasText("Ferry timetable") and hasClickAction())
                type(p.substringAfter("{{LINK}}"))
            }
            p.contains("{{FOOTNOTE}}") -> {
                type(p.substringBefore("{{FOOTNOTE}}")); type("[^1]"); type(p.substringAfter("{{FOOTNOTE}}"))
            }
            else -> type(p)
        }
    }

    @Test fun draftAChapterOnAPhone() {
        val started = System.nanoTime()
        pastWelcome()

        // --- Another note to link to: the timetable the chapter refers to.
        tap(hasContentDescription("New note"))
        settle("the editor") { has(hasContentDescription("Note text")) }
        note("new note: title focused=${focused("Title")}, body focused=${compose.liveEditor().hasFocus()}")
        assertTrue("a new note opens ready to type its title", focused("Title"))
        compose.onNodeWithContentDescription("Title").performTextInput("Ferry timetable")
        type("Winter: the last boat leaves Garrow at ten and reaches Polwenna before midnight.")
        back()
        settle("back on the list") { shows("Ferry timetable") && !has(hasContentDescription("Note text")) }

        // --- The chapter.
        taps = 0
        tap(hasContentDescription("New note"))
        settle("the editor") { has(hasContentDescription("Note text")) }
        note("chapter: title focused=${focused("Title")} body focused=${compose.liveEditor().hasFocus()} view=${if (has(hasText("Write") and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))) "Write" else "?"}")
        compose.onNodeWithContentDescription("Title").performTextInput(DraftChapter.TITLE)
        // Enter at the end of the title: does it take the writer to the text?
        compose.onNodeWithContentDescription("Title").performTextInput("\n")
        idle()
        val titleNow = runCatching { compose.onNodeWithContentDescription("Title").fetchSemanticsNode().config[SemanticsProperties.EditableText].text }.getOrDefault("?")
        note("Enter in the title: title is now \"$titleNow\", body focused=${compose.liveEditor().hasFocus()}")
        assertEquals("Enter leaves the title as typed", DraftChapter.TITLE, titleNow)
        assertTrue("and goes on into the text", compose.liveEditor().hasFocus())
        if (titleNow != DraftChapter.TITLE) compose.onNodeWithContentDescription("Title").performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString(DraftChapter.TITLE)) }

        val perScene = ArrayList<String>()
        for ((i, scene) in DraftChapter.scenes.withIndex()) {
            keyTimes.clear()
            if (i > 0) type("\n")
            type("# ${scene.heading}\n")
            for ((j, p) in scene.paragraphs.withIndex()) {
                if (j > 0 || true) type("\n")
                typeParagraph(p)
                // A paragraph ends with Enter (and a list or quote with Enter on its empty item).
                type("\n")
                if (p.startsWith("- ") || p.startsWith("> ")) type("\n")
            }
            perScene += "scene ${i + 1} \"${scene.heading}\": ${stats(keyTimes)}"
            if (i == 0) probeKeystrokes("after scene 1")
            if (i == 2) {
                // A mistake: a sentence that doesn't belong, taken out with Undo.
                val before = compose.noteText()
                val v = compose.liveEditor()
                compose.runOnUiThread { v.setSelection(v.text.length) }
                type("Hollis was a coward, and everyone knew it.")
                var undos = 0
                while (compose.noteText() != before && undos < 40) { tap(hasContentDescription("Undo")); undos++ }
                note("undoing a 9-word mistaken sentence took $undos taps of Undo (text restored=${compose.noteText() == before})")
            }
        }
        perScene.forEach(::note)
        // The footnote's text, at the end.
        type("\n[^1]: ${DraftChapter.FOOTNOTE}")
        probeKeystrokes("end of chapter")
        val draft = compose.noteText()
        note("typed ${draft.length} characters; ${Markdown.wordCount(draft)} words (rough count of the prose ${DraftChapter.roughWords})")

        // What the editor made of the typing.
        assertTrue("speech broken off with a dash closes", "or\u2014\u201D" in draft)
        note("curly quotes: ${draft.count { it == '\u201C' }} open, ${draft.count { it == '\u201D' }} close, straight left ${draft.count { it == '"' }}")
        note("link made: ${"[[Ferry timetable]]" in draft}; list items: ${draft.lines().count { it.startsWith("- ") }}; quote lines: ${draft.lines().count { it.startsWith("> ") }}")
        note("blank-line runs of 3+: ${Regex("\n\n\n+").findAll(draft).count()}; list followed directly by text: ${Regex("(?m)^- .*\n[A-Za-z]").containsMatchIn(draft)}; quote followed directly by text: ${Regex("(?m)^> .*\n[A-Za-z]").containsMatchIn(draft)}")

        // --- Outline: jump to a scene, then move one.
        timed("opening the outline") { menu("Outline"); settle("outline") { shows("Outline") && has(hasTestTag("outline-row-0")) } }
        note("outline headings: ${Outline.headings(compose.noteText()).map { it.title }}")
        compose.onNodeWithTag("outline-row-2").performSemanticsAction(SemanticsActions.OnClick); taps++
        idle(300)
        val jumped = compose.liveEditor().selectionStart
        val jumpLine = cursorLineFraction()
        note("outline jump to 'Below decks': cursor at ${jumped} (heading at ${compose.noteText().indexOf("# Below decks")}), line at ${"%.2f".format(jumpLine)} of the page, body focused=${compose.liveEditor().hasFocus()}")
        assertTrue("the outline jump shows the scene", jumpLine in 0f..1f)
        menu("Outline"); settle("outline") { has(hasTestTag("outline-row-1")) }
        val moveUp = compose.onNodeWithTag("outline-row-1").fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Move up" }
        compose.runOnIdle { moveUp.action() }; taps++
        idle(300)
        note("after moving 'Manifest' up: ${Outline.headings(compose.noteText()).map { it.title }}; outline still open=${has(hasTestTag("outline-row-0"))}")
        if (has(hasTestTag("outline-row-0"))) closeSheet()
        idle(300)

        // --- Find and replace a name.
        var caretWord = ""; var scrollBefore = 0
        taps = 0
        timed("find and replace") {
            menu("Find and replace")
            settle("find field") { has(hasTestTag("find-field")) }
            compose.onNodeWithTag("find-field").performTextInput(DraftChapter.OLD_NAME)
            settle("matches") { shows(" of ") }
            note("find count: ${compose.onNodeWithTag("find-count", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString()}")
            if (!has(hasContentDescription("Replace with"))) tap(hasContentDescription("Replace and options"))
            compose.onNodeWithTag("find-replace-field").performTextInput(DraftChapter.NEW_NAME)
            caretWord = compose.noteText().let { t -> val c = compose.liveEditor().selectionStart; t.substring((c - 15).coerceAtLeast(0), c) + "|" + t.substring(c, (c + 15).coerceAtMost(t.length)) }
            scrollBefore = compose.liveEditor().scrollHost!!.scrollY
            tapText("Replace all")
            settle("replaced") { DraftChapter.OLD_NAME !in compose.noteText() }
        }
        compose.noteText().let { t -> val c = compose.liveEditor().selectionStart; note("replace all: caret was at \"$caretWord\", now \"${t.substring((c - 15).coerceAtLeast(0), c)}|${t.substring(c, (c + 15).coerceAtMost(t.length))}\"; scroll ${scrollBefore} -> ${compose.liveEditor().scrollHost!!.scrollY}") }
        idle(500)
        val slip = compose.onNodeWithTag("find-count", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString()
        note("find and replace took $taps taps; afterwards the slip says: $slip")
        assertTrue("Replace all says what it did", slip.startsWith("Replaced"))
        tap(hasContentDescription("Close find"))

        // --- Focus mode and typewriter scrolling while writing on.
        menu("Focus mode"); menu("Typewriter scrolling")
        val v = compose.liveEditor()
        compose.runOnUiThread { v.requestFocus(); v.setSelection(compose.noteText().indexOf("She went down to cast off.") + "She went down to cast off.".length) }
        idle(1000)
        type(" The rope burned her palms through the gloves.")
        idle(1000)
        note("typewriter: line being written at ${"%.2f".format(cursorLineFraction())} of the page")

        // --- A word goal.
        val caret = v.selectionStart
        val caretWords = compose.noteText().let { t -> t.substring((caret - 20).coerceAtLeast(0), caret) }
        taps = 0
        timed("setting a word goal") {
            menu("Word goal…")
            settle("goal slip") { has(hasTestTag("goal-slip")) }
            compose.onNodeWithContentDescription("Words to write").performTextInput("3000")
            tapText("Set goal")
            settle("goal chip") { has(androidx.compose.ui.test.hasContentDescription("of 3,000 words", substring = true)) || has(androidx.compose.ui.test.hasContentDescription("Goal reached", substring = true)) }
        }
        val after = compose.noteText().let { t -> t.substring((v.selectionStart - 20).coerceAtLeast(0), v.selectionStart) }
        assertEquals("the cursor stays in its words when the goal is written above them", caretWords, after)
        note("goal set in $taps taps; before the cursor: \"${caretWords.replace("\n", "⏎")}\" then, \"${after.replace("\n", "⏎")}\" now")

        // --- Counts and the session line.
        idle(2000)
        val meta = compose.onNodeWithTag("editor-meta", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.Text].joinToString()
        val session = runCatching { compose.onNodeWithTag("editor-session", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString() }.getOrDefault("(none)")
        val goalLine = runCatching { compose.onNodeWithTag("editor-goal", useUnmergedTree = true).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString() }.getOrNull()
        note("meta line: ${meta.replace("\n", " / ")} | session: $session | goal: $goalLine | words now ${Markdown.wordCount(compose.noteText())}")

        // --- A paragraph cut by mistake (selected and deleted), to be put back from the history later.
        val lost = "Long afterwards she tried to describe it"
        val lostStart = compose.noteText().indexOf(lost)
        val lostEnd = compose.noteText().indexOf("\n", lostStart)
        compose.runOnUiThread {
            v.setSelection(lostStart, lostEnd + 2)
            v.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_DEL))
            v.dispatchKeyEvent(android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_DEL))
        }
        idle(800)
        note("paragraph cut: gone=${lost !in compose.noteText()}")

        // --- Read, then back to Write: where is the writer?
        compose.runOnUiThread { v.setSelection(compose.noteText().indexOf("The rope burned her palms")) }
        idle(500)
        val writeLine = cursorLineFraction()
        timed("switching to Read") { tapText("Read"); settle("read page") { has(hasTestTag("read-page")) } }
        idle(500)
        val readTop = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("read-page")), useUnmergedTree = true)
            .fetchSemanticsNodes().filter { it.boundsInWindow.top >= 0 }.minByOrNull { it.boundsInWindow.top }?.config?.get(SemanticsProperties.Text)?.joinToString()?.take(40)
        val page = compose.onNodeWithTag("read-page").fetchSemanticsNode().boundsInWindow
        val writingShown = compose.onAllNodes(hasText("She went down to cast off", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
            .any { it.boundsInWindow.top >= page.top && it.boundsInWindow.top < page.bottom }
        note("in Read the paragraph being written is on screen: $writingShown")
        assertTrue("Read opens at the paragraph being written", writingShown)
        note("in Read the top of the screen shows: \"$readTop\" (writing was at \"The rope burned her palms\", ${"%.2f".format(writeLine)} down the page)")
        runCatching { compose.onNodeWithTag("read-page").performScrollToNode(hasText("14th January", substring = true)) }
        idle(200)
        note("in Read: quote shown=${shows("14th January")}")
        runCatching { compose.onNodeWithTag("read-page").performScrollToNode(hasText(DraftChapter.FOOTNOTE.take(20), substring = true)) }
        idle(200)
        note("in Read: footnote text shown=${shows(DraftChapter.FOOTNOTE.take(20))}")
        tapText("Write")
        settle("writing again") { runCatching { compose.liveEditor() }.isSuccess && has(hasContentDescription("Note text")) }
        idle(800)
        val back2 = compose.liveEditor()
        note("back in Write: cursor at \"${compose.noteText().let { t -> t.substring(back2.selectionStart, (back2.selectionStart + 25).coerceAtMost(t.length)) }}\", its line ${"%.2f".format(cursorLineFraction())} down the page (scrollY ${back2.scrollHost?.scrollY})")

        // --- Version history: put the cut paragraph back.
        taps = 0
        timed("opening version history") { menu("Version history"); settle("history") { shows("Version history") } }
        val noteId = runBlocking { data.notes.activeNotes.first() }.first { it.title == DraftChapter.TITLE }.id
        val versions = runBlocking { data.notes.versions(noteId).first() }
        note("versions kept during the session: ${versions.size} (${versions.joinToString { "${Markdown.wordCount(it.body)} words" }})")
        if (versions.isNotEmpty()) {
            compose.onNodeWithTag("version-${versions.first().id}").performClick(); taps++
            val cutCard = hasContentDescription("Only in this version: $lost", substring = true)
            settle("the compare view") { has(hasTestTag("version-changes")) }
            runCatching { compose.onNodeWithTag("version-changes").performScrollToNode(androidx.compose.ui.test.hasAnyDescendant(cutCard) or cutCard) }
            settle("the cut paragraph's card") { has(cutCard) }
            tap(hasText("Put it back") and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("change") and androidx.compose.ui.test.hasAnyDescendant(cutCard)))
            settle("paragraph back") { lost in compose.noteText() }
            note("cut paragraph put back from the history in $taps taps")
        }
        assertTrue("the history kept a version to put the paragraph back from", lost in compose.noteText())
        closeSheet()

        // --- Back to the list; open the chapter again from its card, then find it by search.
        back()
        settle("the list") { !has(hasContentDescription("Note text")) }
        idle(1000)
        tap(hasText(DraftChapter.TITLE) and hasClickAction())
        settle("the chapter again") { has(hasTestTag("view-switch")) }
        idle(800)
        val reopenedIn = if (has(hasTestTag("read-page"))) "Read" else "Write"
        val reCaret = if (reopenedIn == "Write") compose.liveEditor().selectionStart else -1
        assertEquals("a chapter left while writing opens for writing", "Write", reopenedIn)
        note("reopened from the list in $reopenedIn" + (if (reCaret >= 0) ", cursor at \"${compose.noteText().let { t -> t.substring(reCaret, (reCaret + 25).coerceAtMost(t.length)) }}\"" else ""))
        back()
        settle("the list") { !has(hasContentDescription("Note text")) && !has(hasTestTag("read-page")) }
        tap(hasContentDescription("Search notes"))
        compose.onNode(hasSetTextAction(), useUnmergedTree = true).performTextInput("Kittiwake")
        settle("search result") { shows(DraftChapter.TITLE) }
        note("search for Kittiwake finds the chapter")
        note("whole drafting session took ${"%.1f".format((System.nanoTime() - started) / 1e9)} s on the JVM")
        println(log)
    }
}
