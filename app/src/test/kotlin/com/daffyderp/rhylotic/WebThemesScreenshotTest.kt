package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import com.daffyderp.rhylotic.core.data.WebGraph
import com.daffyderp.rhylotic.core.data.WebNode
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.core.model.ThemeChoice
import com.daffyderp.rhylotic.feature.web.WebContent
import com.daffyderp.rhylotic.feature.web.WebLoad
import com.daffyderp.rhylotic.feature.web.layoutFor
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Web in each theme, side by side: Paper an ink-on-paper chart, Ink a cold night sky,
 * Lamplight a warm one. Images go to app/build/outputs/roborazzi/WebThemes/<theme>/<name>.png
 * (light = Paper, dark = Ink, night = Lamplight).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class WebThemesScreenshotTest {

    private val phone = "w411dp-h891dp-normal-long-notround-port-hdpi"
    private val smallPhone = "w360dp-h640dp-normal-notlong-notround-port-hdpi"

    /** A bigger library: eight folders and loose notes, so every star colour shows. */
    private val library: WebGraph by lazy {
        val folders = listOf("novel", "reading", "letters", "shop", "recipes", "travel", "music", "dreams")
        val words = listOf("Fern", "Ledger", "Quill", "Harbour", "Orchard", "Lantern", "Atlas", "Thimble", "Juniper", "Vellum", "Cinder", "Meadow")
        val n = 140
        val rnd = java.util.Random(7)
        val edges = LinkedHashSet<Pair<Int, Int>>()
        val group = IntArray(n) { i -> if (i % 13 == 12) -1 else minOf(folders.size - 1, (kotlin.math.sqrt(rnd.nextDouble()) * folders.size).toInt().let { folders.size - 1 - it }) }
        for (i in 1 until n) {
            // Mostly within a folder, now and then across: clusters joined by a few long threads.
            val same = (0 until i).filter { group[it] == group[i] }
            val to = if (same.isNotEmpty() && rnd.nextFloat() < 0.85f) same[(rnd.nextDouble() * rnd.nextDouble() * same.size).toInt()] else rnd.nextInt(i)
            edges += minOf(i, to) to maxOf(i, to)
            if (rnd.nextFloat() < 0.35f) { val j = rnd.nextInt(i); if (j != i) edges += minOf(i, j) to maxOf(i, j) }
        }
        val e = edges.toList()
        val deg = IntArray(n).also { d -> e.forEach { (a, b) -> d[a]++; d[b]++ } }
        WebGraph(List(n) { i -> WebNode("l$i", "${words[i % words.size]} ${i / words.size + 1}", deg[i], group[i].takeIf { it >= 0 }?.let(folders::get)) }, e)
    }

    private fun shoot(qualifiers: String, name: String, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        for (theme in listOf(ThemeChoice.LIGHT, ThemeChoice.DARK, ThemeChoice.NIGHT)) {
            captureRoboImage("build/outputs/roborazzi/WebThemes/${theme.name.lowercase()}/$name.png") {
                CompositionLocalProvider(LocalInspectionMode provides true) {
                    RhyloticTheme(theme = theme) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() }
                    }
                }
            }
        }
    }

    @Test fun smallWeb() {
        shoot(phone, "web") { WebContent(SampleData.webLoaded(), focusId = null) }
        shoot(phone, "web-selected") { WebContent(SampleData.webLoaded(), focusId = "w1") }
        shoot(smallPhone, "web-smallphone") { WebContent(SampleData.webLoaded(), focusId = null) }
        // The lonely-notes ring with a long-press preview open over the chart.
        shoot(phone, "web-ring-preview") { WebContent(SampleData.webLoadedLonely(), focusId = null, initialRing = true, notePreview = { SampleData.webPreviews[it] }, initialPreview = "lone1") }
    }

    @Test fun library() {
        shoot(phone, "web-library") { WebContent(WebLoad.Loaded(library, layoutFor(library).apply { settle() }), focusId = null) }
    }
}
