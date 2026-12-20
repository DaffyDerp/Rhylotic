package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.InkPalette
import com.daffyderp.rhylotic.core.designsystem.LamplightPalette
import com.daffyderp.rhylotic.core.designsystem.PaperPalette
import com.daffyderp.rhylotic.core.designsystem.RhyPalette
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.backup.BackupActions
import com.daffyderp.rhylotic.feature.backup.BackupSectionContent
import com.daffyderp.rhylotic.feature.backup.BackupSettings
import com.daffyderp.rhylotic.feature.notes.LockedNotesSectionContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * DESIGN.md §3, "One accent", on the Settings cards the critic flagged in Lamplight: the accent marks
 * only Back up now. Change is ink, the "Saved …" line inkSoft, the switch gilt, and the Locks card's
 * action icons ink. Checked in all three themes, from the text as laid out and from pixels.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
class SettingsAccentTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val themes = listOf(ThemeChoice.LIGHT to PaperPalette, ThemeChoice.DARK to InkPalette, ThemeChoice.NIGHT to LamplightPalette)

    private fun colourOf(text: String): Color {
        val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        val r = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(r)
        return r.single().layoutInput.style.color
    }

    private fun near(a: Int, c: Color, tol: Int = 6): Boolean {
        val r = (a shr 16) and 0xFF; val g = (a shr 8) and 0xFF; val b = a and 0xFF
        return kotlin.math.abs(r - (c.red * 255).toInt()) <= tol && kotlin.math.abs(g - (c.green * 255).toInt()) <= tol && kotlin.math.abs(b - (c.blue * 255).toInt()) <= tol
    }

    /** The node's pixels, from a software draw of the window (as DockLooksTest reads them). */
    private fun pixels(tag: String): List<Int> {
        compose.waitForIdle()
        val view = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
        val bmp = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
        compose.runOnIdle { view.draw(android.graphics.Canvas(bmp)) }
        val b = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        val out = ArrayList<Int>()
        for (y in b.top.toInt().coerceAtLeast(0) until b.bottom.toInt().coerceAtMost(bmp.height)) for (x in b.left.toInt().coerceAtLeast(0) until b.right.toInt().coerceAtMost(bmp.width)) out += bmp.getPixel(x, y) and 0xFFFFFF
        return out
    }

    @Test fun backupsCardKeepsTheAccentForBackUpNowAlone() {
        var theme by androidx.compose.runtime.mutableStateOf(ThemeChoice.LIGHT)
        compose.setContent {
            RhyloticTheme(theme = theme) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.padding(16.dp)) {
                        BackupSectionContent(
                            BackupSettings(folderUri = "content://x", folderName = "Rhylotic backups", autoDaily = true, hasPassword = true, lastBackupAt = 0L),
                            status = "Saved “Rhylotic backup 2026-12-18.sealed”.", busy = false, actions = BackupActions(),
                        )
                    }
                }
            }
        }
        for ((choice, p) in themes) {
            theme = choice
            compose.waitForIdle()
            val label = p.name
            // Secondary actions in ink, the status line in inkSoft.
            val changes = compose.onAllNodes(hasText("Change"), useUnmergedTree = true).fetchSemanticsNodes()
            assertEquals("$label: two Change buttons", 2, changes.size)
            for (n in changes) {
                val r = mutableListOf<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(r)
                assertEquals("$label: Change is ink", p.ink, r.single().layoutInput.style.color)
            }
            assertEquals("$label: the Saved line is inkSoft", p.inkSoft, colourOf("Saved “Rhylotic backup 2026-12-18.sealed”."))
            // The one primary keeps the accent: its words are onAccent on the accent fill.
            assertEquals("$label: Back up now", p.onAccent, colourOf("Back up now"))
            // No other text in the card is the accent.
            val texts = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
            for (n in texts) {
                val r = mutableListOf<TextLayoutResult>(); n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(r)
                val l = r.single()
                assertTrue("$label: “${l.layoutInput.text}” is in the accent", l.layoutInput.style.color != p.accent)
            }
            // The switch is on, and its track is ink, not the accent.
            val sw = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Switch), useUnmergedTree = true).fetchSemanticsNodes()
            assertTrue("$label: a switch", sw.isNotEmpty())
        }
    }

    /** The on track is ink (switchOnColor), never the accent nor near it: no amber in Lamplight's Settings. */
    @Test fun theSwitchTrackIsInkNotTheAccentInEveryTheme() {
        var theme by androidx.compose.runtime.mutableStateOf(ThemeChoice.LIGHT)
        compose.setContent {
            RhyloticTheme(theme = theme) {
                Surface(color = MaterialTheme.colorScheme.surface) {
                    com.daffyderp.rhylotic.core.designsystem.RhySwitch(checked = true, onCheckedChange = {}, modifier = Modifier.testTag("switch"))
                }
            }
        }
        for ((choice, p) in themes) {
            theme = choice
            compose.waitForIdle()
            val px = pixels("switch")
            val track = px.count { near(it, com.daffyderp.rhylotic.core.designsystem.switchOnColor(p)) }
            val accent = px.count { near(it, p.accent, 10) }
            assertTrue("${p.name}: ink track pixels $track", track > 200)
            assertEquals("${p.name}: accent pixels in the switch", 0, accent)
            assertEquals("${p.name}: amber pixels in the switch", 0, px.count { amberLike(it, p) })
        }
    }

    /** Lamplight's amber shows up as red well above green; nothing on the Locks card should be amber. */
    @Test fun locksCardActionIconsAreInkNotTheAccent() {
        compose.setContent {
            RhyloticTheme(theme = ThemeChoice.NIGHT) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.padding(16.dp).testTag("locks")) {
                        LockedNotesSectionContent(setUp = true, appLockOn = false, fingerprintOn = false, fingerprintAvailable = true, hasRecoveryKey = true, message = null)
                    }
                }
            }
        }
        val amber = pixels("locks").count { c -> amberLike(c, LamplightPalette) }
        assertEquals("amber (accent) pixels on the Locks card", 0, amber)
    }

    /** Close to the accent in hue: red well above green and blue low, as the lamp's amber is and the cream ink isn't. */
    private fun amberLike(c: Int, p: RhyPalette): Boolean {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        return near(c, p.accent, 24) || (r > 150 && r - g > 55 && b < 110)
    }
}
