package com.daffyderp.rhylotic

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.createComposeRule
import com.daffyderp.rhylotic.core.data.backup.BackupFolder
import com.daffyderp.rhylotic.core.data.backup.BackupNote
import com.daffyderp.rhylotic.core.data.backup.BackupSnapshot
import com.daffyderp.rhylotic.core.data.backup.BackupVersion
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.backup.RestoreActions
import com.daffyderp.rhylotic.feature.backup.RestoreDialogs
import com.daffyderp.rhylotic.feature.backup.RestoreStep
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Dialogs live in their own window, so they are captured as whole screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class DialogScreenshotBase(private val size: String) {
    @get:Rule val compose = createComposeRule()

    private val snapshot = BackupSnapshot(
        notes = List(128) { BackupNote("n$it", "Note $it", "", null, emptyList(), false, false, 0, 0, if (it < 3) 1L else null, null) },
        folders = List(9) { BackupFolder("f$it", "F$it", null, 0, 0, null) },
        versions = List(40) { BackupVersion("n1", "", "", 0) },
        createdAt = 1_766_000_000_000, appVersion = "0.1.9",
    )
    private val uri = Uri.parse("file:///backup.zip")
    private val steps = listOf(
        "restore-summary" to RestoreStep.Summary(uri, snapshot, currentNotes = 131),
        "restore-password" to RestoreStep.NeedsPassword(uri),
        "restore-wrong-password" to RestoreStep.NeedsPassword(uri, "That password doesn't open this backup."),
        "restore-done" to RestoreStep.Restored(notes = 125, canUndo = true),
        "restore-failed" to RestoreStep.Failed("That zip isn't a Rhylotic backup."),
    )

    @Test fun restoreDialogs() {
        // Text fields keep a running animation, so the clock is stepped by hand instead of waiting for idle.
        compose.mainClock.autoAdvance = false
        var theme by mutableStateOf(ThemeChoice.LIGHT)
        var step by mutableStateOf<RestoreStep>(RestoreStep.Idle)
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme(theme = theme) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { RestoreDialogs(step, RestoreActions()) }
                }
            }
        }
        for (t in listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT)) {
            for ((name, s) in steps) {
                theme = t; step = s
                // Recompose, let the dialog window attach on the main looper, then let it lay out and draw.
                repeat(3) {
                    compose.mainClock.advanceTimeBy(400)
                    org.robolectric.shadows.ShadowLooper.idleMainLooper()
                }
                captureScreenRoboImage("build/outputs/roborazzi/$size/${t.name.lowercase()}/$name.png")
            }
        }
    }
}

@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-port-hdpi")
class DialogScreenshotPhoneTest : DialogScreenshotBase("Phone")

@Config(sdk = [34], qualifiers = "w360dp-h640dp-normal-notlong-notround-port-hdpi")
class DialogScreenshotSmallPhoneTest : DialogScreenshotBase("SmallPhone")
