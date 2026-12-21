package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The note's More options sheet as it opens over the note (its top and, scrolled, its end), on a
 * phone and at 2.0× text on a 360 dp phone. Paper by default; MENU_THEMES=all adds Ink and
 * Lamplight. Run with `SHOTS=menu-sheet :app:recordRoborazziDebug --rerun`; skipped otherwise.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class NoteActionsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val wanted = System.getenv("SHOTS")?.split(",")?.any { "menu-sheet".startsWith(it) || it.startsWith("menu-sheet") } == true
    private val themes get() = if (System.getenv("MENU_THEMES") == "all") listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT) else listOf(ThemeChoice.LIGHT)

    private fun shoot(size: String, qualifiers: String, fontScale: Float) {
        if (!wanted) return
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        try {
            var theme by mutableStateOf(ThemeChoice.LIGHT)
            val state = SampleData.editorFormatted.copy(formatted = false, body = "# The crossing\nThe last ferry left Garrow at ten, and the harbour lamps went out one by one.")
            compose.setContent {
                RhyloticTheme(theme = theme) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        EditorContent(state, emptyList(), emptyList(), EditorActions(onShare = {}, onOpenBeside = {}))
                    }
                }
            }
            for (t in themes) {
                theme = t
                compose.waitForIdle()
                compose.onNodeWithContentDescription("More options").performClick()
                compose.waitForIdle()
                captureScreenRoboImage("build/outputs/roborazzi/$size/${t.name.lowercase()}/menu-sheet.png")
                compose.onNode(hasTestTag("note-actions")).performScrollToNode(hasText("Move to trash"))
                compose.waitForIdle()
                captureScreenRoboImage("build/outputs/roborazzi/$size/${t.name.lowercase()}/menu-sheet-end.png")
                androidx.test.espresso.Espresso.pressBack()
                compose.waitForIdle()
            }
        } finally { RuntimeEnvironment.setFontScale(1f) }
    }

    @Test fun phone() = shoot("Phone", "w411dp-h891dp-normal-long-notround-port-hdpi", 1f)

    @Test fun largeText() = shoot("LargeText", "w360dp-h640dp-normal-notlong-notround-port-hdpi", 2f)
}
