package com.daffyderp.rhylotic

import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Looper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.daffyderp.rhylotic.core.designsystem.MidnightPalette
import com.daffyderp.rhylotic.core.designsystem.PaperPalette
import com.daffyderp.rhylotic.core.model.AppIconChoice
import com.daffyderp.rhylotic.core.model.ThemeChoice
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
 * Settings → Appearance through the real app: a theme chosen from its live miniature repaints the
 * window, an accent chosen for it is stored for that theme only, and the app icon picker switches
 * the launcher's activity-alias.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class ThemesThroughAppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app get() = compose.activity.application as RhyloticApplication

    private fun settle(what: String, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            compose.waitForIdle()
            if (condition()) return
            Thread.sleep(10)
        }
        throw AssertionError("Timed out waiting for $what")
    }
    private fun has(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tab(label: String) = hasText(label) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Role)
    private fun stored() = runBlocking { app.data.settings.settings.first() }

    private fun openSettings() {
        runBlocking { app.data.settings.setOnboarded(true) }
        settle("the dock") { has(hasTestTag("places-dock")) }
        compose.onAllNodes(tab("Settings"))[0].performClick()
        settle("the theme grid") { has(hasTestTag("theme-grid")) }
    }

    private fun dist(a: Color, b: Color): Float {
        val dr = (a.red - b.red) * 255; val dg = (a.green - b.green) * 255; val db = (a.blue - b.blue) * 255
        return kotlin.math.sqrt(dr * dr + dg * dg + db * db)
    }

    /** The colour a piece of text is laid out in: what the live palette gave it. */
    private fun colourOf(text: String): Color {
        val node = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().first()
        val r = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!.invoke(r)
        return r.single().layoutInput.style.color
    }

    @Test fun aThemeChosenInSettingsRepaintsTheWindowAndItsAccentIsKeptForThatTheme() {
        openSettings()
        // The chosen theme's name is in its accent, the headings in its ink: Paper's to start with.
        assertEquals(PaperPalette.accent, colourOf("Paper"))
        assertEquals(PaperPalette.ink, colourOf("Reading font"))
        // All eight themes and Follow system are offered, each as a miniature.
        for (t in ThemeChoice.entries) assertTrue(t.name, has(hasTestTag("theme-${t.name}")))
        compose.onNodeWithTag("theme-MIDNIGHT").performScrollTo().performClick()
        settle("Midnight stored") { stored().theme == ThemeChoice.MIDNIGHT }
        // The whole app is repainted in Midnight: its ink on the headings, its accent on the chosen swatch.
        settle("the window repainted") { colourOf("Reading font") == MidnightPalette.ink }
        assertEquals(MidnightPalette.accent, colourOf("Midnight"))
        // The accent picker now offers Midnight's own accents.
        settle("Midnight's accents") { has(hasTestTag("accent-Moon gold")) }
        for (a in listOf("Lavender", "Moon gold", "Aurora")) assertTrue(a, has(hasTestTag("accent-$a")))
        assertTrue("Paper's accents are not offered", !has(hasTestTag("accent-Lapis")))
        compose.onNodeWithTag("accent-Moon gold").performScrollTo().performClick()
        settle("the accent stored for Midnight") { stored().custom.accents["Midnight"] == "Moon gold" }
        assertTrue(has(hasText("Now Moon gold", substring = true)))
        settle("the accent in use") { colourOf("Midnight") == MidnightPalette.withAccent("Moon gold").accent }
        // Back on Paper, Paper keeps its own accent: the choice belongs to Midnight.
        compose.onNodeWithTag("theme-LIGHT").performScrollTo().performClick()
        settle("Paper again") { stored().theme == ThemeChoice.LIGHT && has(hasTestTag("accent-Oxblood")) }
        assertTrue(has(hasText("Now Oxblood", substring = true)))
        assertEquals(PaperPalette.accent, colourOf("Paper"))
        assertEquals("Moon gold", stored().custom.accents["Midnight"])
    }

    @Test fun theAppIconPickerSwitchesTheLauncherEntry() {
        val pm = app.packageManager
        fun state(c: AppIconChoice) = pm.getComponentEnabledSetting(ComponentName(app, AppIcons.alias(c)))
        // Out of the box only Paper's entry launches the app (the manifest's own defaults).
        assertEquals(AppIconChoice.PAPER, AppIcons.current(app))
        openSettings()
        compose.onNodeWithTag("app-icon-INK").performScrollTo().performClick()
        settle("the choice stored") { stored().custom.appIcon == AppIconChoice.INK }
        // Android closes an app whose launcher entry is switched off, so nothing changes while it is open.
        assertEquals("the launcher is left alone while the app is open", AppIconChoice.PAPER, AppIcons.current(app))
        fun leaveAndReturn() {
            compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        }
        leaveAndReturn()
        settle("Ink's entry enabled") { state(AppIconChoice.INK) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED }
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state(AppIconChoice.PAPER))
        for (c in AppIconChoice.entries - AppIconChoice.INK) assertEquals(c.name, PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state(c))
        assertEquals(AppIconChoice.INK, AppIcons.current(app))
        // And back: one launcher entry at a time, never none.
        compose.onNodeWithTag("app-icon-PAPER").performScrollTo().performClick()
        settle("Paper stored") { stored().custom.appIcon == AppIconChoice.PAPER }
        leaveAndReturn()
        settle("Paper again") { AppIcons.current(app) == AppIconChoice.PAPER }
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state(AppIconChoice.INK))
    }

    /** Every alias in the manifest points at MainActivity and carries its own icon. */
    @Test fun eachIconIsALauncherAliasOfMainActivity() {
        @Suppress("DEPRECATION")
        val info = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES or PackageManager.MATCH_DISABLED_COMPONENTS)
        val aliases = info.activities.orEmpty().filter { it.targetActivity != null }
        assertEquals(AppIconChoice.entries.map { AppIcons.alias(it) }.toSet(), aliases.map { it.name }.toSet())
        for (a in aliases) assertEquals(MainActivity::class.java.name, a.targetActivity)
        assertEquals(AppIconChoice.entries.size, aliases.map { it.icon }.toSet().size)
    }
}
