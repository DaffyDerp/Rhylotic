package com.daffyderp.rhylotic.core.designsystem

import com.daffyderp.rhylotic.core.model.Highlights
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every named highlight keeps body text readable (7:1, DESIGN.md §3) and is told from the page. */
class HighlightContrastTest {
    @Test fun inkReadsOnEveryHighlightInEveryTheme() {
        val failures = mutableListOf<String>()
        for (p in AllPalettes) for (name in Highlights.NAMES) {
            val wash = p.highlightWash(name)
            val r = Contrast.ratio(p.ink, wash)
            if (r < 7.0) failures += "${p.name}: ink on $name is ${"%.2f".format(r)}:1"
            val fromPage = Contrast.ratio(wash, p.page)
            if (fromPage < 1.08) failures += "${p.name}: $name is hardly told from the page (${"%.2f".format(fromPage)}:1)"
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun theColoursDifferFromEachOther() {
        for (p in AllPalettes) {
            val washes = Highlights.NAMES.map { p.highlightWash(it) }
            assertTrue("${p.name}: every colour its own", washes.toSet().size == washes.size)
        }
    }
}
