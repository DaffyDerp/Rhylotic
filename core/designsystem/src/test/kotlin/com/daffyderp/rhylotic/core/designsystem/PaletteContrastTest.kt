package com.daffyderp.rhylotic.core.designsystem

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The contrast rules of DESIGN.md §3, checked on every palette: text that carries information
 * reaches 4.5:1 on every surface it sits on; inkFaint, for marks and empty-field placeholders, 3:1.
 */
class PaletteContrastTest {

    private fun RhyPalette.surfaces() = listOf("page" to page, "raised" to raised, "sunken" to sunken, "canvas" to canvas)

    private fun check(p: RhyPalette, fgName: String, fg: Color, bgName: String, bg: Color, min: Float, failures: MutableList<String>) {
        val r = Contrast.ratio(fg, bg)
        if (r < min) failures += "${p.name}: $fgName on $bgName is ${"%.2f".format(r)}:1, needs $min:1"
    }

    @Test fun textRolesReadOnEverySurface() {
        val failures = mutableListOf<String>()
        for (p in AllPalettes) for ((bgName, bg) in p.surfaces()) {
            check(p, "ink", p.ink, bgName, bg, Contrast.TEXT, failures)
            check(p, "inkSoft", p.inkSoft, bgName, bg, Contrast.TEXT, failures)
            check(p, "danger", p.danger, bgName, bg, Contrast.TEXT, failures)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun inkFaintIsAVisibleMark() {
        val failures = mutableListOf<String>()
        for (p in AllPalettes) for ((bgName, bg) in p.surfaces().filter { it.first != "canvas" }) {
            check(p, "inkFaint", p.inkFaint, bgName, bg, Contrast.LARGE, failures)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun inkFaintStaysBelowTextStrength() {
        // If inkFaint ever reads as text, the roles have collapsed: keep a visible step to inkSoft.
        for (p in AllPalettes) assertTrue("${p.name}: inkFaint should be fainter than inkSoft", Contrast.ratio(p.inkFaint, p.page) < Contrast.ratio(p.inkSoft, p.page))
    }

    /** Every theme's every curated accent (Settings → Appearance → Accent) is held to the same rules as its own. */
    @Test fun accentAndItsPartners() {
        val failures = mutableListOf<String>()
        for (v in AllPaletteVariants) {
            val p = v.copy(name = "${v.name}/${v.accentName}")
            check(p, "accent", p.accent, "sunken", p.sunken, Contrast.LARGE, failures)
            // Selected rows and chips: their ink still reads on the accent's wash.
            check(p, "ink", p.ink, "accentWash", p.accentWash, Contrast.TEXT, failures)
            check(p, "accent", p.accent, "page", p.page, Contrast.TEXT, failures)
            check(p, "accent", p.accent, "raised", p.raised, Contrast.TEXT, failures)
            check(p, "onAccent", p.onAccent, "accent", p.accent, Contrast.TEXT, failures)
            check(p, "accentDeep", p.accentDeep, "accentWash", p.accentWash, Contrast.TEXT, failures)
            check(p, "onDanger", p.onDanger, "danger", p.danger, Contrast.TEXT, failures)
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** Version compare: cut words are danger on a danger wash, words written since forest on a forest wash. */
    /** Highlights, search matches and Tip callouts are drawn on gilt's wash; code wells are sunken, checked above. */
    @Test fun inkReadsOnTheHighlightWash() {
        val failures = mutableListOf<String>()
        for (p in AllPalettes) check(p, "ink", p.ink, "giltWash", p.giltWash, Contrast.TEXT, failures)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun versionCompareMarksReadOnTheirWashes() {
        val failures = mutableListOf<String>()
        for (p in AllPalettes) {
            check(p, "danger", p.danger, "dangerWash", p.dangerWash, Contrast.TEXT, failures)
            check(p, "forest", p.forest, "forestWash", p.forestWash, Contrast.TEXT, failures)
            // And the two must not read as one colour: hues well apart (Paper's accent and danger, both reds, are 9° apart).
            val apart = kotlin.math.abs(hue(p.danger) - hue(p.forest)).let { minOf(it, 360f - it) }
            if (apart < 45f) failures += "${p.name}: danger and forest hues only ${apart.toInt()}° apart"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun hue(c: Color): Float {
        val mx = maxOf(c.red, c.green, c.blue); val mn = minOf(c.red, c.green, c.blue); val d = mx - mn
        if (d == 0f) return 0f
        val h = when (mx) { c.red -> ((c.green - c.blue) / d) % 6f; c.green -> (c.blue - c.red) / d + 2f; else -> (c.red - c.green) / d + 4f } * 60f
        return if (h < 0) h + 360f else h
    }

    @Test fun contrastMathsMatchesWcag() {
        assertEquals(21.0, Contrast.ratio(Color.Black, Color.White), 0.01)
        assertEquals(1.0, Contrast.ratio(Color(0xFF777777), Color(0xFF777777)), 0.0001)
        // #767676 on white is the classic 4.54:1.
        assertEquals(4.54, Contrast.ratio(Color(0xFF767676), Color.White), 0.01)
        assertEquals(1f, Contrast.minAlpha(Color(0xFF777777), Color(0xFF777777), 3f))
        val a = Contrast.minAlpha(Color.Black, Color.White, 4.5f)
        assertTrue(Contrast.ratio(Contrast.over(Color.Black, Color.White, a), Color.White) >= 4.5)
        assertTrue(Contrast.ratio(Contrast.over(Color.Black, Color.White, a - 0.01f), Color.White) < 4.5)
    }
}
