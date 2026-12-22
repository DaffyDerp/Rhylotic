package com.daffyderp.rhylotic.benchmark

import android.content.Intent
import android.os.SystemClock
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.TraceSectionMetric
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val PACKAGE = "com.daffyderp.rhylotic"

/** The targets (Rhylotic-design-overhaul.md, Phase 4). */
private const val NOTES = 5_000
private const val LINKED = 2_000

/** Opens the app on a database of [NOTES] notes (seeded once), optionally straight to [route]. */
private fun MacrobenchmarkScope.open(route: String? = null) {
    startActivityAndWait { intent: Intent ->
        intent.putExtra("seedNotes", NOTES)
        intent.putExtra("seedLinked", LINKED)
        if (route != null) intent.putExtra("benchRoute", route)
    }
}

/**
 * Waits for the node tagged [res]. If it never shows, fails with the window hierarchy in the
 * message (and in logcat), so a CI failure says what was on screen instead of just "not found".
 */
private fun MacrobenchmarkScope.need(res: String, timeoutMs: Long = 20_000, selector: androidx.test.uiautomator.BySelector = By.res(res)): androidx.test.uiautomator.UiObject2 {
    // A system app's "isn't responding" dialog (the emulator is slow) can cover the app: wait it out.
    device.findObject(By.res("android:id/aerr_wait"))?.click()
    return device.wait(Until.findObject(selector), timeoutMs)
        ?: device.findObject(By.res("android:id/aerr_wait"))?.let { it.click(); device.wait(Until.findObject(selector), timeoutMs) }
        ?: run {
        val out = java.io.ByteArrayOutputStream()
        runCatching { device.dumpWindowHierarchy(out) }
        // The app's own nodes (the status bar's come first and used to fill the whole message).
        val screen = out.toString().lines().filter { "package=\"$PACKAGE\"" in it && ("text=\"\"" !in it || "resource-id=\"\"" !in it) }
            .joinToString("\n") { it.trim().take(300) }.take(8_000)
        android.util.Log.e("RhyBench", "$res not found; screen:\n$screen")
        // A picture of the screen beside the test results, for failures the hierarchy can't explain.
        runCatching {
            val dir = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            if (dir != null) device.takeScreenshot(java.io.File(dir, "missing-$res-${System.currentTimeMillis()}.png"))
            android.util.Log.e("RhyBench", device.executeShellCommand("dumpsys activity top").take(4_000))
        }
        error("$res not found. On screen:\n$screen")
    }
}

/** Cold start: target under 400 ms to first frame. */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @OptIn(ExperimentalMetricApi::class)
    @Test fun coldStartWithBaselineProfile() = rule.measureRepeated(
        packageName = PACKAGE,
        // Where the time goes: the process and Application (bindApplication), the activity's
        // onCreate (activityStart), and the first frame (whose draw, on CI, waits on software GL).
        metrics = listOf(
            StartupTimingMetric(),
            TraceSectionMetric("bindApplication", TraceSectionMetric.Mode.First),
            TraceSectionMetric("activityStart", TraceSectionMetric.Mode.First),
            TraceSectionMetric("Choreographer#doFrame%", TraceSectionMetric.Mode.First, label = "firstFrame"),
        ),
        iterations = 10,
        startupMode = StartupMode.COLD,
        compilationMode = CompilationMode.Partial(BaselineProfileMode.UseIfAvailable),
        setupBlock = { pressHome() },
    ) { open() }
}

/** Scrolling 5,000 notes: target zero janky frames. */
@RunWith(AndroidJUnit4::class)
class NotesScrollBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @OptIn(ExperimentalMetricApi::class)
    @Test fun scroll5000Notes() = rule.measureRepeated(
        packageName = PACKAGE,
        // Frame timing includes software rendering on CI; composing and placing the cards coming
        // into view, recording their drawing, and recomposition are the app's own work per frame.
        metrics = listOf(
            FrameTimingMetric(),
            TraceSectionMetric("AndroidOwner:measureAndLayout", TraceSectionMetric.Mode.Average, label = "notes.measureAndLayout"),
            TraceSectionMetric("Record View#draw()", TraceSectionMetric.Mode.Average, label = "notes.record"),
            TraceSectionMetric("Recomposer:recompose", TraceSectionMetric.Mode.Average, label = "notes.recompose"),
        ),
        iterations = 5,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.Partial(BaselineProfileMode.UseIfAvailable),
        setupBlock = { open() },
    ) {
        val list = need("notes")
        list.setGestureMargin(device.displayWidth / 5)
        repeat(4) { list.fling(Direction.DOWN) }
        repeat(2) { list.fling(Direction.UP) }
        device.waitForIdle()
    }
}

/** The Web at 2,000 notes: target 120 fps (8.3 ms frames) while panning and drifting. */
@RunWith(AndroidJUnit4::class)
class WebBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @OptIn(ExperimentalMetricApi::class)
    @Test fun web2000Nodes() = rule.measureRepeated(
        packageName = PACKAGE,
        // Frame timing includes the GPU's share, which on CI's software-rendered emulator is most
        // of it; the trace sections are the app's own main-thread work per frame.
        metrics = listOf(
            FrameTimingMetric(),
            TraceSectionMetric("web.frame", TraceSectionMetric.Mode.Average),
            TraceSectionMetric("web.frame", TraceSectionMetric.Mode.Max),
            TraceSectionMetric("web.layoutStep", TraceSectionMetric.Mode.Average),
        ),
        iterations = 5,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.Partial(BaselineProfileMode.UseIfAvailable),
        setupBlock = { open("web") },
    ) {
        val web = need("web")
        web.setGestureMargin(device.displayWidth / 6)
        web.swipe(Direction.LEFT, 0.6f, 1200)
        web.swipe(Direction.UP, 0.5f, 1200)
        web.pinchOpen(0.5f, 800)
        // The lonely-notes ring, when there is one, must cost web.frame next to nothing.
        device.findObject(By.textStartsWith("Lonely notes"))?.let { it.click(); SystemClock.sleep(600); web.swipe(Direction.RIGHT, 0.4f, 1000) }
        SystemClock.sleep(2_500) // settling physics and ambient drift
    }
}


/**
 * Typing in a 100,000-word manuscript in the live editor: the app's own work per keystroke
 * (re-parse and restyle, `live.afterTextChanged`) and frame timing while typing and scrolling.
 */
@RunWith(AndroidJUnit4::class)
class LongNoteTypingBenchmark {
    @get:Rule val rule = MacrobenchmarkRule()

    @OptIn(ExperimentalMetricApi::class)
    @Test fun type100kWordNote() = rule.measureRepeated(
        packageName = PACKAGE,
        metrics = listOf(
            FrameTimingMetric(),
            TraceSectionMetric("live.afterTextChanged", TraceSectionMetric.Mode.Average, label = "keystroke"),
            TraceSectionMetric("live.afterTextChanged", TraceSectionMetric.Mode.Max, label = "keystroke"),
            // Opening the manuscript in Write: putting the text in, and laying it out.
            TraceSectionMetric("live.setMarkdown", TraceSectionMetric.Mode.Max, label = "openText"),
            TraceSectionMetric("live.onMeasure", TraceSectionMetric.Mode.Max, label = "openLayout"),
            // The window onto the manuscript growing and sliding as it scrolls.
            TraceSectionMetric("live.followWindow", TraceSectionMetric.Mode.Max, label = "windowMove"),
            // (followWindow runs at every scroll step and mostly finds nothing to do: the moves are these.)
            TraceSectionMetric("live.prepend", TraceSectionMetric.Mode.Count, label = "chunksAbove"),
            TraceSectionMetric("live.append", TraceSectionMetric.Mode.Count, label = "chunksBelow"),
            TraceSectionMetric("Choreographer#doFrame%", TraceSectionMetric.Mode.Max, label = "longestFrame"),
        ),
        iterations = 3,
        startupMode = StartupMode.WARM,
        compilationMode = CompilationMode.Partial(BaselineProfileMode.UseIfAvailable),
        setupBlock = {
            startActivityAndWait { intent: Intent -> intent.putExtra("benchRoute", "longnote"); intent.putExtra("longNoteWords", 100_000) }
            device.wait(Until.findObject(By.text("Write")), 30_000)
        },
    ) {
        // Switching to Write is measured too: the editor takes the manuscript then.
        device.findObject(By.text("Write"))?.click()
        val t0 = SystemClock.elapsedRealtime()
        // The writing view itself (a native text field inside the Compose screen, so found by its class).
        val editor = need("editor", 60_000, By.pkg(PACKAGE).clazz("android.widget.EditText"))
        android.util.Log.i("RhyBench", "editor found ${SystemClock.elapsedRealtime() - t0} ms after tapping Write")
        editor.click()
        // Type a sentence, then scroll back through the manuscript (earlier chapters come into the
        // writing view's window as they near the screen) and type again there.
        device.executeShellCommand("input text Another%sline%sfor%sthe%sbenchmark%sof%styping.")
        editor.setGestureMargin(device.displayWidth / 6)
        repeat(4) { editor.swipe(Direction.DOWN, 0.8f, 1500) }
        editor.click()
        device.executeShellCommand("input text More%swords%sin%sthe%smiddle%sof%sthe%schapter.")
        SystemClock.sleep(500)
    }
}

/** Writes app/src/main/generated/baselineProfiles/baseline-prof.txt from the paths people take most. */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Test fun generate() = rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
        pressHome()
        open()
        device.wait(Until.findObject(By.res("notes")), 10_000)?.let { list ->
            list.setGestureMargin(device.displayWidth / 5)
            list.fling(Direction.DOWN)
            list.fling(Direction.UP)
        }
        device.findObject(By.text("Note 0"))?.click()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
    }
}
