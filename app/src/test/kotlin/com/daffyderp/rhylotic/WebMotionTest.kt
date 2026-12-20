package com.daffyderp.rhylotic

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.web.WebContent
import com.daffyderp.rhylotic.feature.web.WebLoad
import com.daffyderp.rhylotic.feature.web.webStarProbe
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Web's motion (section 5B): flying to a picked note, the lonely-notes ring and the long-press
 * preview. Under Robolectric motion is reduced, so a flight is a jump to its end state.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi")
class WebMotionTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private var positionOf: ((String) -> Offset?)? = null

    @Before fun probe() { webStarProbe = { positionOf = it } }
    @After fun unprobe() { webStarProbe = null }

    private fun show(load: WebLoad = SampleData.webLoadedLonely(), focusId: String? = null, onOpen: (String) -> Unit = {}) {
        compose.setContent {
            // Inspection mode draws the sky without AGSL, which a software draw can't do.
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) {
                RhyloticTheme { WebContent(load, focusId = focusId, onOpenNote = onOpen, notePreview = { SampleData.webPreviews[it] }) }
            }
        }
        draw()
    }

    /** A real (software) draw: stars are placed, and hit-testing reads their places, while drawing. */
    private fun draw() {
        compose.waitForIdle()
        val view = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        val bitmap = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(android.graphics.Canvas(bitmap)) }
    }

    private fun star(id: String): Offset? = positionOf!!.invoke(id)
    private val canvas get() = compose.onNode(hasTestTag("web")).fetchSemanticsNode().size

    // ------------------------------------------------------------------ fly

    @Test fun pickingANoteFliesToItAndSelectsIt() {
        show()
        val before = star("w18")!!
        compose.onNodeWithContentDescription("Find a note in the Web (as a list)").performClick()
        compose.onNodeWithText("Find a note").performTextInput("aunt")
        compose.onNodeWithText("Aunt May").performSemanticsAction(SemanticsActions.OnClick)
        draw()
        // The camera's end state: the note a little above the middle, zoomed in, and selected.
        val at = star("w18")!!
        val size = canvas
        assertEquals("centred across", size.width / 2f, at.x, 1.5f)
        assertEquals("a little above the middle", size.height * 0.38f, at.y, 1.5f)
        assertTrue("it moved there ($before -> $at)", (before - at).getDistance() > 10f)
        compose.onNodeWithText("Linked with 1\u00A0note").assertIsDisplayed()
    }

    @Test fun goOnTheKeyboardFliesToTheBestMatch() {
        show()
        compose.onNodeWithContentDescription("Find a note in the Web (as a list)").performClick()
        compose.onNodeWithText("Find a note").performTextInput("ferry")
        compose.onNodeWithText("Find a note").performImeAction()
        draw()
        val at = star("w3")!!
        assertEquals(canvas.width / 2f, at.x, 1.5f)
        assertEquals(canvas.height * 0.38f, at.y, 1.5f)
        compose.onNodeWithText("Ferry timetable").assertIsDisplayed()
        compose.onNodeWithText("Open note").assertIsDisplayed()
    }

    // ------------------------------------------------------------------ ring

    @Test fun theLonelyChipShowsTheRingAndALonelyNoteOffersALink() {
        var opened: String? = null
        show(onOpen = { opened = it })
        // Hidden until asked for: no lonely star is drawn.
        assertNull(star("lone0"))
        compose.onNodeWithText("Lonely notes\u00A0·\u00A05").performClick()
        draw()
        // On the ring, outside the chart: farther from the chart's middle than any linked star.
        val linked = SampleData.web.nodes.map { star(it.id)!! }
        val cx = linked.map { it.x }.average().toFloat(); val cy = linked.map { it.y }.average().toFloat()
        val farthest = linked.maxOf { (it - Offset(cx, cy)).getDistance() }
        val lonely = SampleData.webLonely.map { star(it.id) }
        lonely.forEach { assertNotNull("every lonely note is on the ring", it) }
        lonely.forEach { assertTrue("a lonely star ($it) is outside the chart", (it!! - Offset(cx, cy)).getDistance() > farthest) }
        // The ring flew into view: every lonely star is on the canvas.
        val size = canvas
        lonely.forEach { assertTrue("$it is on screen", it!!.x in 0f..size.width.toFloat() && it.y in 0f..size.height.toFloat()) }

        // Tapping one selects it, and its card offers to link from it.
        compose.onNodeWithTag("web").performTouchInput { click(lonely[1]!!) }
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        compose.onNodeWithText("Not linked yet").assertIsDisplayed()
        compose.onNodeWithText("A dream about the sea").assertIsDisplayed()
        compose.onNodeWithText("Link from…").performClick()
        assertEquals("lone1", opened)

        // Hiding the ring hides its stars and lets go of the lonely selection.
        compose.onNodeWithText("Lonely notes\u00A0·\u00A05").performClick()
        draw()
        assertNull(star("lone1"))
        compose.onNodeWithText("Not linked yet").assertDoesNotExist()
    }

    @Test fun pickingALonelyNoteFromTheListShowsTheRingAndFliesThere() {
        show()
        compose.onNodeWithContentDescription("Find a note in the Web (as a list)").performClick()
        compose.onNodeWithText("Find a note").performTextInput("gift")
        compose.onNodeWithText("Gift ideas").performSemanticsAction(SemanticsActions.OnClick)
        draw()
        val at = star("lone3")!!
        assertEquals(canvas.width / 2f, at.x, 1.5f)
        assertEquals(canvas.height * 0.38f, at.y, 1.5f)
        compose.onNodeWithText("Not linked yet").assertIsDisplayed()
    }

    /** The Web opened from a note with no links: the ring is up and the note is selected on it. */
    @Test fun openedFromALonelyNoteShowsItOnTheRing() {
        show(focusId = "lone2")
        val at = star("lone2")
        assertNotNull("the lonely note is drawn", at)
        assertTrue("and on screen ($at)", at!!.x in 0f..canvas.width.toFloat() && at.y in 0f..canvas.height.toFloat())
        // Clear of the note's card at the bottom.
        val card = compose.onNodeWithText("Not linked yet").fetchSemanticsNode().boundsInRoot
        val web = compose.onNode(hasTestTag("web")).fetchSemanticsNode().boundsInRoot
        assertTrue("the star (${at + web.topLeft}) is above the card ($card)", (at + web.topLeft).y < card.top - 16f)
        compose.onNodeWithText("Not linked yet").assertIsDisplayed()
        compose.onNodeWithText("Overheard on the bus").assertIsDisplayed()
    }

    /** At 2.0x the lonely note's star sat under another note's name: names keep off the selected star. */
    @Test @Config(fontScale = 2f) fun noNameCoversTheSelectedStarAtLargeText() {
        var plates: List<androidx.compose.ui.geometry.Rect> = emptyList()
        com.daffyderp.rhylotic.feature.web.webLabelProbe = { p, _ -> plates = p }
        try {
            show(focusId = "lone1")
        } finally {
            com.daffyderp.rhylotic.feature.web.webLabelProbe = null
        }
        val at = star("lone1")!!
        assertTrue("some names are drawn", plates.isNotEmpty())
        plates.forEach { assertTrue("a name ($it) covers the selected star ($at)", !it.inflate(4f).contains(at)) }
    }

    @Test fun noRingChipWithoutLonelyNotes() {
        show(SampleData.webLoaded())
        compose.onNodeWithText("Lonely notes", substring = true).assertDoesNotExist()
    }

    // ------------------------------------------------------------------ preview

    @Test fun longPressPreviewsWithoutSelectingAndReleaseDismisses() {
        show()
        val ferry = star("w3")!!
        compose.onNodeWithTag("web").performTouchInput { down(ferry) }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        compose.onNodeWithTag("web-preview").assertIsDisplayed()
        compose.onNodeWithText("Ferry timetable").assertIsDisplayed()
        compose.onNodeWithText("Linked with 2\u00A0notes").assertIsDisplayed()
        compose.onNodeWithTag("web-preview-text").assertIsDisplayed()
        // Floating near its star, not over it.
        val card = compose.onNodeWithTag("web-preview").fetchSemanticsNode().let { it.boundsInRoot }
        val web = compose.onNode(hasTestTag("web")).fetchSemanticsNode().boundsInRoot
        val starInRoot = ferry + web.topLeft
        assertTrue("the card ($card) doesn't cover its star ($starInRoot)", !card.contains(starInRoot))
        assertTrue("the card is near its star", kotlin.math.min(kotlin.math.abs(card.bottom - starInRoot.y), kotlin.math.abs(card.top - starInRoot.y)) < 120f)

        compose.onNodeWithTag("web").performTouchInput { up() }
        compose.waitForIdle()
        compose.onNodeWithTag("web-preview").assertDoesNotExist()
        // The selection didn't change: no card opened.
        compose.onNodeWithText("Open note").assertDoesNotExist()
    }

    @Test fun draggingAwayDismissesThePreview() {
        show()
        val ferry = star("w3")!!
        compose.onNodeWithTag("web").performTouchInput { down(ferry) }
        compose.mainClock.advanceTimeBy(800)
        compose.waitForIdle()
        compose.onNodeWithTag("web-preview").assertIsDisplayed()
        compose.onNodeWithTag("web").performTouchInput { moveBy(Offset(0f, 30f)); moveBy(Offset(0f, 60f)); moveBy(Offset(0f, 60f)) }
        compose.waitForIdle()
        compose.onNodeWithTag("web-preview").assertDoesNotExist()
        compose.onNodeWithTag("web").performTouchInput { up() }
    }

    /** TalkBack's way to the preview: a "Preview" action on each row of the list. */
    @Test fun theListOffersAPreviewAction() {
        show()
        compose.onNodeWithContentDescription("Find a note in the Web (as a list)").performClick()
        compose.onNodeWithText("Find a note").performTextInput("ferry")
        val row = compose.onNode(androidx.compose.ui.test.hasClickAction() and androidx.compose.ui.test.hasText("Ferry timetable"))
        val actions = row.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        val preview = actions.single { it.label == "Preview" }
        compose.runOnIdle { preview.action() }
        compose.waitForIdle()
        compose.onNodeWithTag("web-list-preview", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("The morning boat leaves at seven", substring = true).assertIsDisplayed()
    }
}
