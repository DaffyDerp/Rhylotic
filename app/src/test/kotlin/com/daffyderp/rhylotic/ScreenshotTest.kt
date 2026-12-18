package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.Modifier
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.core.model.UserSettings
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.daffyderp.rhylotic.feature.notes.EditorState
import com.daffyderp.rhylotic.feature.notes.NotesListActions
import com.daffyderp.rhylotic.feature.notes.NotesListContent
import com.daffyderp.rhylotic.feature.settings.SettingsContent
import com.daffyderp.rhylotic.feature.backup.BackupActions
import com.daffyderp.rhylotic.feature.backup.BackupSectionContent
import com.daffyderp.rhylotic.feature.backup.BackupSettings
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every main screen and state in each theme at two phone sizes.
 * Images go to app/build/outputs/roborazzi/<size>/<theme>/<screen>.png;
 * CI uploads them as the "screenshots" artifact.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotTest {

    private enum class Size(val qualifiers: String) {
        Phone("w411dp-h891dp-normal-long-notround-port-hdpi"),
        SmallPhone("w360dp-h640dp-normal-notlong-notround-port-hdpi"),
    }

    private val themes = listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT)

    private val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
        "notes-list" to { NotesListContent(SampleData.list, SampleData.paged(SampleData.summaries), NotesListActions()) },
        "notes-loading" to { NotesListContent(SampleData.listLoading, SampleData.paged(emptyList()), NotesListActions()) },
        "notes-empty-first-run" to { NotesListContent(SampleData.listEmpty, SampleData.paged(emptyList()), NotesListActions()) },
        "search-no-results" to { NotesListContent(SampleData.searchNoResults, SampleData.paged(emptyList()), NotesListActions(), initialSearchOpen = true) },
        "editor-formatted" to { EditorContent(SampleData.editorFormatted, SampleData.backlinks, emptyList(), EditorActions()) },
        "editor-raw" to { EditorContent(SampleData.editorRaw, emptyList(), emptyList(), EditorActions()) },
        "editor-loading" to { EditorContent(EditorState(loading = true), emptyList(), emptyList(), EditorActions()) },
        "editor-error-missing" to { EditorContent(SampleData.editorMissing, emptyList(), emptyList(), EditorActions()) },
        "settings" to { SettingsContent(UserSettings(), versionName = "0.1.7") },
        "settings-backups" to {
            SettingsContent(UserSettings(), versionName = "0.1.7", extraSections = {
                BackupSectionContent(
                    BackupSettings(folderUri = "content://x", folderName = "Rhylotic backups", autoDaily = true, hasPassword = true, lastBackupAt = System.currentTimeMillis() - 3_600_000),
                    status = "Saved “Rhylotic backup 2026-12-18.sealed”.", busy = false, actions = BackupActions(),
                )
            })
        },
    )

    @Test fun phone() = shootAll(Size.Phone)

    @Test fun smallPhone() = shootAll(Size.SmallPhone)

    private fun shootAll(size: Size) {
        RuntimeEnvironment.setQualifiers(size.qualifiers)
        for (theme in themes) {
            for ((name, content) in screens) {
                captureRoboImage("build/outputs/roborazzi/${size.name}/${theme.name.lowercase()}/$name.png") {
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        RhyloticTheme(theme = theme) {
                            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
                        }
                    }
                }
            }
        }
    }
}
