package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.notes.LookUpPanel
import com.daffyderp.rhylotic.feature.notes.LookUpResult
import com.daffyderp.rhylotic.feature.notes.dictionary.Dictionary
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The writing tools of section 4b: the look-up sheet, writing sessions (the start slip, the
 * progress line, the summary, Statistics' sessions) and the Writing tools sheet. Paper on a phone;
 * WRITING_THEMES=all adds Ink and Lamplight, WRITING_LARGE=1 the 2.0× text on a 360 dp phone.
 * A sheet's content is shot on the sheet's paper (the sheet itself is its own window).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WritingToolsScreenshotTest {
    private val phone = "w411dp-h891dp-normal-long-notround-port-hdpi"
    private val small = "w360dp-h640dp-normal-notlong-notround-port-hdpi"
    private val themes get() = if (System.getenv("WRITING_THEMES") == "all") listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT) else listOf(ThemeChoice.LIGHT)
    private fun wanted(name: String) = System.getenv("SHOTS")?.split(",")?.any { name.startsWith(it) } ?: true

    private val dictionary by lazy { Dictionary.from(File("../feature/notes/src/main/assets/" + Dictionary.ASSET).readBytes()) }

    /** A sheet's paper under its content, with the sheet's top padding. */
    @Composable
    private fun Sheet(content: @Composable () -> Unit) {
        val p = Rhy.palette
        Surface(Modifier.fillMaxSize().padding(top = 24.dp), color = if (p.dark) p.raised else p.page, shape = com.daffyderp.rhylotic.core.designsystem.RhyShapes.sheet) {
            androidx.compose.foundation.layout.Column(Modifier.padding(top = 26.dp)) { content() }
        }
    }

    private val screens: List<Pair<String, @Composable () -> Unit>> get() = listOf(
        "writing-lookup" to { Sheet { LookUpPanel("Happy", onReplace = {}, preset = LookUpResult.Found(dictionary.lookup("happy")!!)) } },
        "writing-lookup-run" to { Sheet { LookUpPanel("running", onReplace = {}, preset = LookUpResult.Found(dictionary.lookup("running")!!)) } },
        "writing-tools" to { Sheet { com.daffyderp.rhylotic.feature.notes.WritingToolsPanel("The crossing", com.daffyderp.rhylotic.core.model.WritingAnalysis.analyse(SampleWritingTools.harbour), 25, {}, {}, {}) } },
        "writing-tools-empty" to { Sheet { com.daffyderp.rhylotic.feature.notes.WritingToolsPanel("Untitled", com.daffyderp.rhylotic.core.model.WritingAnalysis.analyse(""), 25, {}, {}, {}) } },
        "writing-long-sentences" to { com.daffyderp.rhylotic.feature.notes.EditorContent(SampleData.editorRaw.copy(title = "The harbour", body = SampleWritingTools.harbour), emptyList(), emptyList(), com.daffyderp.rhylotic.feature.notes.EditorActions(), initialLongSentences = true) },
        "writing-session-slip" to {
            androidx.compose.foundation.layout.Column(Modifier.padding(top = 56.dp)) { com.daffyderp.rhylotic.feature.notes.SessionSlip(onCancel = {}, onStart = { _, _ -> }) }
        },
        "writing-session-line" to {
            com.daffyderp.rhylotic.feature.notes.EditorContent(
                SampleData.editorRaw.copy(title = "The harbour", body = SampleWritingTools.harbour), emptyList(), emptyList(), com.daffyderp.rhylotic.feature.notes.EditorActions(),
                initialSession = SampleWritingTools.session(SampleData.editorRaw.note!!.id),
            )
        },
        "writing-session-summary" to {
            com.daffyderp.rhylotic.feature.notes.EditorContent(
                SampleData.editorRaw.copy(title = "The harbour", body = SampleWritingTools.harbour), emptyList(), emptyList(), com.daffyderp.rhylotic.feature.notes.EditorActions(),
                initialSessionDone = SampleWritingTools.records.first(),
            )
        },
        "writing-stats-sessions" to {
            com.daffyderp.rhylotic.feature.notes.StatisticsContent(SampleGaps.statistics.copy(sessions = SampleWritingTools.records))
        },
        "writing-stats-sessions-empty" to { com.daffyderp.rhylotic.feature.notes.StatisticsContent(SampleGaps.statistics) },
        "writing-lookup-missing" to { Sheet { LookUpPanel("harbur", onReplace = {}, preset = LookUpResult.NotFound("harbur", dictionary.nearby("harbur"))) } },
    )

    @Test fun screens() {
        for (large in listOfNotNull(false, if (System.getenv("WRITING_LARGE") == "1") true else null)) {
            RuntimeEnvironment.setQualifiers(if (large) small else phone)
            RuntimeEnvironment.setFontScale(if (large) 2f else 1f)
            try {
                for (t in themes) for ((name, content) in screens.filter { wanted(it.first) }) {
                    captureRoboImage("build/outputs/roborazzi/${if (large) "LargeText" else "Phone"}/${t.name.lowercase()}/$name.png") {
                        CompositionLocalProvider(LocalInspectionMode provides true) {
                            RhyloticTheme(theme = t) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } }
                        }
                    }
                }
            } finally { RuntimeEnvironment.setFontScale(1f) }
        }
    }
}

/** Sample prose for the writing tools' screenshots: short sentences, one long one, a word or two repeated. */
object SampleWritingTools {
    val harbour = """
        The harbour was quiet by six. Two boats lay against the wall, and the tide was on the turn.

        When the harbour master finally came down the long stone steps to the water with his lamp and his ledger and his old grey dog, we had already been waiting for an hour in the rain.

        He counted the boats. He counted them again, slowly, and wrote the number in the ledger.

        Nobody spoke. The harbour lamps went out one by one along the wall.
    """.trimIndent()

    /** A session twelve minutes into 25, with a 500-word target and 180 words written. */
    fun session(noteId: String) = com.daffyderp.rhylotic.core.model.WritingSession(noteId, "The harbour", 25, 500, startWords = 30, startedAt = System.currentTimeMillis() - 12 * 60_000L - 20_000L, lastWords = 84)

    private fun at(day: Int, hour: Int) = java.time.LocalDate.of(2026, 12, day).atTime(hour, 10).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    val records = listOf(
        com.daffyderp.rhylotic.core.model.WritingSession.Record("n1", "The harbour", at(19, 9), 25 * 60_000L, 312, 25, 300, true),
        com.daffyderp.rhylotic.core.model.WritingSession.Record("n2", "Chapter 3: The crossing", at(18, 21), 45 * 60_000L, 640, 45, null, true),
        com.daffyderp.rhylotic.core.model.WritingSession.Record("n3", "Ideas for the ending", at(17, 7), 11 * 60_000L, 96, 25, 500, false),
        com.daffyderp.rhylotic.core.model.WritingSession.Record("n1", "The harbour", at(12, 8), 25 * 60_000L, 410, 25, null, true),
    )
}
