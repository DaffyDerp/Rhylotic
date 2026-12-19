package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TalkBack reads what a control says it is. Every tappable thing on every screenshotted
 * screen must announce something: its text, a content description or a click label.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class TalkBackLabelTest {
    @get:Rule val compose = createComposeRule()

    private fun SemanticsNode.spoken(): String = listOfNotNull(
        config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text },
        config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(),
        config.getOrNull(SemanticsProperties.EditableText)?.text,
        config.getOrNull(SemanticsActions.OnClick)?.label,
        config.getOrNull(SemanticsProperties.StateDescription),
    ).joinToString(" ").trim()

    @Test fun everyTappableThingSaysWhatItIs() {
        val screens = ScreenshotTest().screens
        var index by mutableStateOf(0)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { screens[index].second() } }
            }
        }
        val silent = mutableListOf<String>()
        for (i in screens.indices) {
            index = i
            compose.waitForIdle()
            val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()
            nodes.filter { SemanticsProperties.InvisibleToUser !in it.config && it.spoken().isEmpty() }.forEach { silent += "${screens[i].first}: ${it.boundsInRoot} role=${it.config.getOrNull(SemanticsProperties.Role)} ${it.config.map { e -> e.key.name }}" }
        }
        assertTrue("Controls with nothing for TalkBack to read:\n" + silent.joinToString("\n"), silent.isEmpty())
    }
}
