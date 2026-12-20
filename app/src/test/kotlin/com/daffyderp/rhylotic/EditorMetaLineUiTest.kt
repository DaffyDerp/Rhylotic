package com.daffyderp.rhylotic

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The review's case: at font scale 2.0 on a 360dp phone the editor's meta line "EDITED 2H AGO · 102
 * WORDS" broke inside "102 words", leaving "WORDS" alone on line 2. Now the number and its unit are
 * bound by a no-break space and the line breaks at the " · ", the dot giving way to the break (it
 * used to stay at the end of line 1, dangling).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1400dp-hdpi")
class EditorMetaLineUiTest {
    @get:Rule val compose = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    @Test fun atDoubleTextOnASmallPhoneTheWordCountStaysWithItsUnit() {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        val density = Density(app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { fontScale = 2f }))
        val note = SampleData.editorFormatted.note!!.copy(updatedAt = System.currentTimeMillis() - 2 * 3_600_000L - 60_000L)
        val body = List(102) { "word" }.joinToString(" ")
        compose.setContent {
            CompositionLocalProvider(LocalInspectionMode provides true, LocalDensity provides density) {
                RhyloticTheme {
                    Surface(Modifier.width(360.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.background) {
                        EditorContent(SampleData.editorFormatted.copy(note = note, title = "Draft", body = body), emptyList(), emptyList(), EditorActions())
                    }
                }
            }
        }
        compose.waitForIdle()
        val node = compose.onNode(hasText("words", substring = true)).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        val layout = results.single()
        val text = layout.layoutInput.text.text
        println("meta line: \"$text\" in ${layout.lineCount} lines: " + (0 until layout.lineCount).joinToString(" | ") { text.substring(layout.getLineStart(it), layout.getLineEnd(it)) })
        assertTrue(text, text.contains("102\u00A0words"))
        // No line ends with a dangling separator dot (or starts with one): the break replaces it.
        for (i in 0 until layout.lineCount) {
            val line = text.substring(layout.getLineStart(i), layout.getLineEnd(i)).trim { it.isWhitespace() }
            assertTrue("line $i \"$line\" ends with a dot", !line.endsWith("·"))
            assertTrue("line $i \"$line\" starts with a dot", !line.startsWith("·"))
        }
        val number = text.indexOf("102")
        val unit = text.indexOf("words")
        assertEquals("\"102\" and \"words\" on one line", layout.getLineForOffset(number), layout.getLineForOffset(unit))
        // If it wraps, it wraps at the separator: line 2 starts with the word count.
        if (layout.lineCount > 1) assertEquals(number, layout.getLineStart(layout.getLineForOffset(number)))

        // The same line with ordinary spaces, set in the same style and width, does break inside
        // "102 words": the case is real, and the test would catch it coming back.
        // (The line as one string, the separator where the drawn line has its break.)
        val plain = text.replace("\n", "\u00A0\u00A0·  ").replace('\u00A0', ' ')
        val measurer = TextMeasurer(androidx.compose.ui.text.font.createFontFamilyResolver(app), density, androidx.compose.ui.unit.LayoutDirection.Ltr, 0)
        val old = measurer.measure(AnnotatedString(plain), layout.layoutInput.style, constraints = Constraints(maxWidth = layout.layoutInput.constraints.maxWidth))
        assertNotEquals("plain spaces: ${old.lineCount} lines", old.getLineForOffset(plain.indexOf("102")), old.getLineForOffset(plain.indexOf("words")))
    }
}
