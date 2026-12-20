package com.daffyderp.rhylotic

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Hints
import com.daffyderp.rhylotic.core.designsystem.LocalHints
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.Customisation
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.notes.CustomiseContent
import com.daffyderp.rhylotic.feature.notes.HelpAndCustomiseSection
import com.daffyderp.rhylotic.feature.notes.HelpContent
import com.daffyderp.rhylotic.feature.settings.SettingsContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The new pages at the largest text size on a small phone: no word is broken across lines (at 2.0×
 * the toolbar's tool names broke as "Headi / ng" and Help's count as "GUI / DES" before they
 * stacked), and every control is a 48 dp target at normal size.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h4000dp-hdpi")
class MakeItYoursLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun show(scale: Float, content: @Composable () -> Unit) {
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, scale), LocalHints provides Hints(emptySet(), true) {}) {
                RhyloticTheme { content() }
            }
        }
        compose.waitForIdle()
    }

    /** Every laid-out text whose lines end inside a word. */
    private fun brokenWords(): List<String> {
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
        return nodes.flatMap { n ->
            val r = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(r)
            r.flatMap { t ->
                val text = t.layoutInput.text.text
                (0 until t.lineCount - 1).mapNotNull { line ->
                    val end = t.getLineEnd(line)
                    val before = text.getOrNull(end - 1); val after = text.getOrNull(end)
                    if (before != null && after != null && before.isLetter() && after.isLetter()) "“$text” breaks after “${text.substring(0, end)}”" else null
                }
            }
        }
    }

    private val custom = Customisation(toolbarHidden = setOf("TAG"))

    @Test fun customiseBreaksNoWordAtLargeText() {
        show(2f) { CustomiseContent(custom) }
        val broken = brokenWords()
        assertTrue(broken.joinToString("\n"), broken.isEmpty())
    }

    @Test fun helpBreaksNoWordAtLargeText() {
        show(2f) { HelpContent(initialQuery = "swipe", initialOpen = "customise") }
        val broken = brokenWords()
        assertTrue(broken.joinToString("\n"), broken.isEmpty())
    }

    @Test fun appearanceBreaksNoWordAtLargeText() {
        show(2f) { SettingsContent(UserSettings(), "0.1", onBack = null, leadingSections = { HelpAndCustomiseSection({}, {}) }, appearanceExtra = { AppIconPicker(com.daffyderp.rhylotic.core.model.AppIconChoice.PAPER) {} }) }
        val broken = brokenWords()
        assertTrue(broken.joinToString("\n"), broken.isEmpty())
    }

    private fun assertTargets(screen: String) {
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()
            .filter { it.touchBoundsInRoot.width > 0f && it.touchBoundsInRoot.height > 0f }
            // A control the screen's edge cuts through is only partly on screen; its own size isn't what shows.
            .filter { n -> val root = compose.onRoot().fetchSemanticsNode().boundsInRoot; n.boundsInRoot.top >= root.top - 0.5f && n.boundsInRoot.bottom < root.bottom - 0.5f }
        assertTrue("$screen has controls", nodes.isNotEmpty())
        val min = with(compose.density) { 48.dp.toPx() } - 0.5f
        val small = nodes.filter { it.touchBoundsInRoot.width < min || it.touchBoundsInRoot.height < min }
        assertTrue("$screen: under 48dp: " + small.joinToString { it.config.toString().take(80) }, small.isEmpty())
    }

    @Test fun everyNewControlIsA48dpTarget() {
        show(1f) { CustomiseContent(custom) }
        assertTargets("Customise")
    }

    @Test fun helpControlsAre48dpTargets() {
        show(1f) { HelpContent(initialOpen = "customise") }
        assertTargets("Help")
    }

    @Test fun appearanceControlsAre48dpTargets() {
        show(1f) { SettingsContent(UserSettings(), "0.1", onBack = null, appearanceExtra = { AppIconPicker(com.daffyderp.rhylotic.core.model.AppIconChoice.PAPER) {} }) }
        assertTargets("Appearance")
    }
}
