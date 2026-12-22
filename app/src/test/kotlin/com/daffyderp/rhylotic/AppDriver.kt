package com.daffyderp.rhylotic

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.rules.ActivityScenarioRule
import kotlinx.coroutines.runBlocking
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/**
 * Drives the real app (MainActivity, its database and navigation) the way a person does: taps,
 * long presses, typing into fields, the menu, Back. Used by the *ThroughAppTest classes that back
 * FEATURES.md. Waits move Robolectric's paused main-looper clock (saves, debounces) and Compose's.
 */
class AppDriver(private val compose: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>) {
    init {
        // A screen that never settles fails in 15 s, not 60 (keeps a stuck run inside the build's time).
        androidx.test.espresso.IdlingPolicies.setMasterPolicyTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        androidx.test.espresso.IdlingPolicies.setIdlingResourceTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
    }

    val data get() = (compose.activity.application as RhyloticApplication).data

    /**
     * Lets [ms] pass: Compose's clock is moved by hand (an open dialog or a running animation never
     * lets an auto-advancing clock settle under Robolectric), then the main looper's.
     */
    fun idle(ms: Long = 50) {
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(ms)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        compose.waitForIdle()
    }

    fun settle(what: String, timeoutMs: Long = 20_000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            idle()
            if (condition()) return
            Thread.sleep(5)
        }
        val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.Text].joinToString() } +
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription), useUnmergedTree = true).fetchSemanticsNodes()
                .map { "cd: " + it.config[SemanticsProperties.ContentDescription].joinToString() }
        throw AssertionError("Timed out waiting for $what. On screen: ${texts.joinToString(" | ")}")
    }

    fun has(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    fun shows(text: String, substring: Boolean = false) = has(hasText(text, substring = substring))
    fun described(cd: String) = has(hasContentDescription(cd))

    /** Starts past the first-run welcome, with [seed] run against the real database first. */
    fun start(seed: suspend AppDriver.() -> Unit = {}) {
        compose.mainClock.autoAdvance = false
        foldHome(compose.activity)
        runBlocking { data.settings.setOnboarded(true); seed() }
        settle("the notes list") { has(androidx.compose.ui.test.hasTestTag("places-dock")) }
    }

    /** A tap on the first clickable node matching [m] (merged tree, as a finger finds it). */
    fun tap(m: SemanticsMatcher) {
        // It may still be on its way (a screen sliding in, a list from the database).
        settle("something to tap: ${m.description}") { compose.onAllNodes(m and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        val node = compose.onAllNodes(m and hasClickAction())[0]
        // A node inside a scrolling row (the format bar) is scrolled into view first, as a finger would.
        runCatching { node.performScrollTo() }
        node.performClick(); idle(); idle(300)
    }
    fun tapText(text: String, substring: Boolean = false) = tap(hasText(text, substring = substring))
    fun tapDesc(cd: String) = tap(hasContentDescription(cd))

    /** Menu rows and bottom-sheet rows live in their own windows: their click action is the reliable path. */
    fun choose(text: String, substring: Boolean = false) = choose(hasText(text, substring = substring), text)

    /** The last match: a menu or sheet opened over the screen is drawn after it, so its row comes last. */
    fun choose(m: SemanticsMatcher, what: String = m.description) {
        settle("the row $what") { compose.onAllNodes(m and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        val all = compose.onAllNodes(m and hasClickAction())
        all[all.fetchSemanticsNodes().size - 1].performSemanticsAction(SemanticsActions.OnClick)
        idle()
    }
    fun chooseDesc(cd: String) = choose(hasContentDescription(cd), cd)

    fun longPress(m: SemanticsMatcher) { compose.onAllNodes(m)[0].performTouchInput { longClick() }; idle() }
    fun longPressText(text: String) = longPress(hasText(text) and hasClickAction())

    /** Types into the first editable field (or the one matching [m]), replacing what it holds. */
    fun type(text: String, m: SemanticsMatcher = hasSetTextAction()) { compose.onAllNodes(m)[0].performTextReplacement(text); idle() }

    /** A sheet is its own window: Back from the test would reach the screen under it, so dismiss the sheet itself. */
    fun closeSheet() {
        val close = hasContentDescription("Close sheet")
        val dismiss = SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)
        when {
            compose.onAllNodes(close).fetchSemanticsNodes().isNotEmpty() -> compose.onAllNodes(close)[0].performSemanticsAction(SemanticsActions.OnClick)
            compose.onAllNodes(dismiss).fetchSemanticsNodes().isNotEmpty() -> compose.onAllNodes(dismiss)[0].performSemanticsAction(SemanticsActions.Dismiss)
            else -> throw AssertionError("no sheet to close")
        }
        idle(500)
    }

    /** Back, then time for the screen it lands on to finish arriving (taps during the transition can miss). */
    fun back() { compose.runOnUiThread { (compose.activity as ComponentActivity).onBackPressedDispatcher.onBackPressed() }; idle(); idle(450) }

    fun <T> db(block: suspend () -> T): T = runBlocking { block() }
}

/**
 * Hides the home (the library's top), as Notes → More → Hide the home does: tests of the list
 * itself then find its own rows on the first screen, not under the home or its copies of recent
 * and pinned notes. HomeThroughAppTest and DepthPlacesThroughAppTest drive the home as it starts.
 */
fun foldHome(context: android.content.Context) {
    context.getSharedPreferences(com.daffyderp.rhylotic.feature.notes.HomeLayout.PREFS, android.content.Context.MODE_PRIVATE).edit()
        .putBoolean(com.daffyderp.rhylotic.feature.notes.HomeLayout.HIDDEN, true).commit()
    com.daffyderp.rhylotic.feature.notes.HomeLayout.of(context).hide(true)
}
