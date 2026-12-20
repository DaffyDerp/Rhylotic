package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.FontChoice
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The reading view's opening: a three-line drop cap in each reading font, theme and text size (a
 * raised initial where the column beside a cap would be too narrow), and the title heading shown once. Images go to app/build/outputs/roborazzi/DropCap/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class DropCapScreenshotTest {

    private enum class Size(val qualifiers: String) {
        Phone("w411dp-h891dp-normal-long-notround-port-hdpi"),
        SmallPhone("w360dp-h640dp-normal-notlong-notround-port-hdpi"),
        Tablet("w1024dp-h768dp-large-notlong-notround-land-mdpi"),
    }

    private val chapter = DropCapSamples.chapter

    private val quoted = chapter.replace("Mara took the night ferry", "\u201CTake the night ferry,\u201D he said, so Mara took the night ferry")

    private val short = "# The crossing\n\nMara took the night ferry.\n\nThe rest of the chapter stays as it is until the island scenes are drafted and the timeline is fixed."

    private fun shoot(name: String, size: Size, theme: ThemeChoice = ThemeChoice.LIGHT, font: FontChoice = FontChoice.SERIF, scale: Float = 1f, body: String = chapter) {
        RuntimeEnvironment.setQualifiers(size.qualifiers)
        RuntimeEnvironment.setFontScale(scale)
        val state = SampleData.editorFormatted.copy(title = "The crossing", body = body)
        captureRoboImage("build/outputs/roborazzi/DropCap/$name.png") {
            CompositionLocalProvider(LocalInspectionMode provides true) {
                RhyloticTheme(theme = theme, font = font) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        EditorContent(state, emptyList(), emptyList(), EditorActions())
                    }
                }
            }
        }
    }

    @After fun reset() = RuntimeEnvironment.setFontScale(1f)

    @Test fun serif() {
        shoot("phone-light-serif", Size.Phone)
        shoot("phone-ink-serif", Size.Phone, ThemeChoice.DARK)
        shoot("phone-night-serif", Size.Phone, ThemeChoice.NIGHT)
        shoot("smallphone-light-serif", Size.SmallPhone)
        shoot("tablet-light-serif", Size.Tablet)
    }

    @Test fun sansAndMono() {
        shoot("phone-light-sans", Size.Phone, font = FontChoice.SANS)
        shoot("phone-ink-sans", Size.Phone, ThemeChoice.DARK, FontChoice.SANS)
        shoot("phone-light-mono", Size.Phone, font = FontChoice.MONO)
    }

    @Test fun largerText() {
        shoot("phone-light-serif-1.3", Size.Phone, scale = 1.3f)
        shoot("smallphone-light-serif-2.0", Size.SmallPhone, scale = 2f)
        shoot("smallphone-ink-sans-2.0", Size.SmallPhone, ThemeChoice.DARK, FontChoice.SANS, scale = 2f)
        shoot("phone-light-mono-2.0", Size.Phone, font = FontChoice.MONO, scale = 2f)
        // Room for a real line beside the cap only on a wide page: phones open with a raised initial.
        shoot("phone-light-serif-2.0", Size.Phone, scale = 2f)
        shoot("phone-ink-serif-2.0", Size.Phone, ThemeChoice.DARK, scale = 2f)
        shoot("phone-night-serif-2.0", Size.Phone, ThemeChoice.NIGHT, scale = 2f)
        // A raised initial's quote: inline at the initial's size where the margin can't take it.
        shoot("smallphone-night-serif-quote-2.0", Size.SmallPhone, ThemeChoice.NIGHT, scale = 2f, body = quoted)
        shoot("smallphone-light-mono-quote-2.0", Size.SmallPhone, font = FontChoice.MONO, scale = 2f, body = quoted)
        shoot("tablet-light-serif-2.0", Size.Tablet, scale = 2f)
    }

    /** A chapter opening with an epigraph: its large mark top-aligned with line 1's capitals. */
    private val epigraph = DropCapSamples.epigraph

    @Test fun openingQuoteAndShortParagraph() {
        // A phone's margin can't take a quote at a real size beside the cap: it stands inline at the
        // text edge, sized to the cap, the letter after it with 2dp or more between their inks.
        shoot("phone-light-serif-quote", Size.Phone, body = quoted)
        shoot("phone-ink-serif-quote", Size.Phone, ThemeChoice.DARK, body = quoted)
        shoot("smallphone-light-serif-quote", Size.SmallPhone, body = quoted)
        shoot("phone-night-serif-quote", Size.Phone, ThemeChoice.NIGHT, body = quoted)
        shoot("phone-light-sans-quote", Size.Phone, font = FontChoice.SANS, body = quoted)
        shoot("phone-light-mono-quote", Size.Phone, font = FontChoice.MONO, body = quoted)
        shoot("phone-light-serif-quote-1.3", Size.Phone, scale = 1.3f, body = quoted)
        shoot("tablet-light-serif-quote", Size.Tablet, body = quoted)
        shoot("phone-light-serif-short", Size.Phone, body = short)
        shoot("phone-night-mono-quote", Size.Phone, ThemeChoice.NIGHT, font = FontChoice.MONO, body = quoted)
        shoot("tablet-light-sans-quote", Size.Tablet, font = FontChoice.SANS, body = quoted)
    }

    /** The epigraph in every theme, in Plex Mono, at large text and on a tablet (DropCapLayoutTest checks it is really drawn). */
    @Test fun epigraph() {
        check(epigraph.contains("\n> ${DropCapSamples.EPIGRAPH}\n")) { "no epigraph in the body" }
        shoot("phone-light-serif-epigraph", Size.Phone, body = epigraph)
        shoot("phone-ink-serif-epigraph", Size.Phone, ThemeChoice.DARK, body = epigraph)
        shoot("phone-night-serif-epigraph", Size.Phone, ThemeChoice.NIGHT, body = epigraph)
        shoot("phone-light-mono-epigraph", Size.Phone, font = FontChoice.MONO, body = epigraph)
        shoot("phone-night-serif-epigraph-2.0", Size.Phone, ThemeChoice.NIGHT, scale = 2f, body = epigraph)
        shoot("tablet-light-serif-epigraph", Size.Tablet, body = epigraph)
    }
}

/** The chapter the DropCap shots open, shared with DropCapLayoutTest so the two can't drift apart. */
internal object DropCapSamples {
    /** A chapter opening; the body repeats the title as its first heading, as imported notes often do. */
    val chapter = """
        # The crossing

        Mara took the night ferry to the island alone, her father's coat over her arm, and stood at the rail while the harbour lights went out one by one behind her. The deck was wet, so she kept to the lee of the wheelhouse until the bell rang for the open water. See [[Character notes]] for who else was aboard.

        By midnight the wind had gone round to the east and the boat was pitching again, which is what the old pilots warned her about. Next draft, Tom Calloway meets her on the quay instead.

        ## To do
        - [ ] Rename *Calloway* in chapter 2
        - [ ] Check the March tide tables
    """.trimIndent()

    /** An epigraph on the sea (Conrad, The Mirror of the Sea, 1906). */
    const val EPIGRAPH = "The sea has never been friendly to man. At most it has been the accomplice of human restlessness. \u2014 Joseph Conrad"

    /** [chapter] with [EPIGRAPH] set as a block quote straight after its first heading, whatever that heading says. */
    val epigraph: String = withEpigraph(chapter)

    fun withEpigraph(body: String): String {
        val lines = body.lines()
        val heading = lines.indexOfFirst { it.startsWith("#") }
        require(heading >= 0) { "the chapter has no heading to set an epigraph under" }
        return (lines.take(heading + 1) + listOf("", "> $EPIGRAPH") + lines.drop(heading + 1)).joinToString("\n")
    }
}
