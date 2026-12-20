package com.daffyderp.rhylotic

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import com.daffyderp.rhylotic.core.designsystem.RhyloticTheme
import com.daffyderp.rhylotic.feature.notes.EditorActions
import com.daffyderp.rhylotic.feature.notes.EditorContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A table in Read is a real grid: each column one width in every row, the rule exactly under the columns. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadTableUiTest {
    @get:Rule val compose = createComposeRule()

    private val table = """
        | Scene | Words | Status |
        |---|--:|---|
        | The ferry at night | 2,400 | Revised |
        | Arrival | 3,100 | Draft |
        | A letter | 900 | Outline |
    """.trimIndent()

    @Test fun columnsLineUpAndTheRuleSpansThem() {
        compose.setContent { RhyloticTheme { EditorContent(SampleData.editorFormatted.copy(formatted = true, body = "Before the table.\n\n$table\n\nAfter."), emptyList(), emptyList(), EditorActions()) } }
        fun cell(r: Int, c: Int) = compose.onNode(hasTestTag("table-cell-$r-$c"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        for (c in 0..2) {
            val head = cell(0, c)
            for (r in 1..3) {
                val b = cell(r, c)
                assertEquals("column $c, row $r starts where its header does", head.left, b.left, 0.5f)
                assertEquals("column $c, row $r is as wide as its header", head.width, b.width, 0.5f)
            }
        }
        val rule = compose.onNode(hasTestTag("table-head-rule"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("the rule starts at the first column", cell(0, 0).left, rule.left, 0.5f)
        assertEquals("and ends at the last", cell(0, 2).right, rule.right, 0.5f)
        // Numbers are set flush right within their column, so 2,400 and 900 end on one line.
        assertTrue("the widest scene title sets its column wider than the minimum", cell(0, 0).width > cell(0, 1).width)
    }
}
