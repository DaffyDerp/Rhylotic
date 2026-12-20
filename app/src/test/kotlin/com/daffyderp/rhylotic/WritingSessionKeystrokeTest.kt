package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.daffyderp.rhylotic.core.model.WritingSession
import com.daffyderp.rhylotic.feature.notes.editor.WritingSessions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A writing session never makes typing heavier: in a long note (about 8,000 words, past the
 * windowed editor's line), the main thread allocates about as much per keystroke with a session
 * running as without one. The session's words are the count already taken when typing pauses, off
 * the main thread. Checked the other way: a session line that split the note into words itself at
 * each keystroke (the header recomposes with every keystroke) added about 1.2 MB a keystroke here,
 * and failed this. (Under Robolectric typing itself allocates about 300 KB a keystroke.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class WritingSessionKeystrokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** The list's own cards, not the home's copies of them. */
    @Before fun noHome() { foldHome(compose.activity) }
    private val app by lazy { ThroughTheApp(compose) }

    // java.lang.management isn't in the Android stubs these tests compile against: by reflection.
    private val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
    private val counter = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", Long::class.javaPrimitiveType)
    private fun allocated() = counter.invoke(bean, Thread.currentThread().id) as Long

    /** Types [n] letters at the end of the first paragraph, one frame each, as fast fingers do; the main thread's bytes allocated per keystroke. */
    private fun typeMeasured(n: Int): Long {
        val v = compose.liveEditor()
        val before = allocated()
        repeat(n) { i ->
            compose.runOnUiThread { v.editableText.insert(v.selectionStart.coerceAtLeast(0), if (i % 6 == 5) " " else "a") }
            compose.mainClock.advanceTimeBy(16)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            compose.waitForIdle()
        }
        return (allocated() - before) / n
    }

    @Test fun aSessionAddsNoAllocationHeavyWorkPerKeystroke() {
        val paragraph = "The tide came in slowly over the flat sand and the boats lifted one by one from the mud of the harbour. "
        val body = (1..400).joinToString("\n\n") { "Day $it: " + paragraph }
        val data = app.data
        runBlocking { data.settings.setOnboarded(true) }
        val id = runBlocking { data.notes.createNote(title = "Long log", body = body) }
        app.settle("the list") { app.hasMerged(hasText("Long log", substring = true) and androidx.compose.ui.test.hasClickAction()) }
        app.tap(hasText("Long log", substring = true) and androidx.compose.ui.test.hasClickAction())
        app.settle("the note") { app.has(hasContentDescription("Note text")) || app.has(hasTestTag("read-page")) }
        if (!app.has(hasContentDescription("Note text"))) app.write()
        val v = compose.liveEditor()
        compose.runOnUiThread { v.requestFocus(); v.setSelection(minOf(v.length(), 40)) }
        app.idle(300)
        typeMeasured(60) // warm up the typing path
        val without = typeMeasured(120)
        WritingSessions.start(compose.activity, WritingSession(id, "Long log", 25, 500, startWords = 8_000, startedAt = System.currentTimeMillis()))
        app.settle("the session line") { app.has(hasTestTag("session-line")) }
        app.idle(2_000)
        typeMeasured(30)
        val with = typeMeasured(120)
        val extra = with - without
        println("Per keystroke: ${without / 1024} KB without a session, ${with / 1024} KB with one (${extra / 1024} KB more)")
        assertTrue("a session adds $extra bytes per keystroke (without: $without, with: $with)", extra < 16 * 1024)
    }
}
