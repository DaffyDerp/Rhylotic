package com.daffyderp.rhylotic

import com.daffyderp.rhylotic.feature.notes.HelpGuides
import com.daffyderp.rhylotic.feature.notes.HelpTry
import com.daffyderp.rhylotic.feature.notes.NoteActions
import com.daffyderp.rhylotic.feature.notes.ShareFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Help guides (Settings → Help) are data, so they are checked as data: every area has guides,
 * every guide steps, search finds guides by their words, and every place a guide sends you to
 * ("Settings → Backups", "More options → Version history", "More → Statistics") is a name the app
 * really shows, read from its own sources. A renamed card or menu item fails here until the guide
 * says the new name. Paths are checked as paths too: "Settings → X" names one of Settings' cards,
 * "More options → Section → Row" a row the note actions sheet really has in that section.
 */
class HelpGuidesTest {
    @Test fun everyAreaHasGuidesAndEveryGuideSteps() {
        val g = HelpGuides.all
        assertEquals("ids are unique", g.size, g.map { it.id }.toSet().size)
        for (area in HelpGuides.areas) assertTrue(area, g.any { it.area == area })
        for (guide in g) {
            assertTrue(guide.id, guide.area in HelpGuides.areas)
            assertTrue("${guide.id} has steps", guide.steps.isNotEmpty())
            assertTrue("${guide.id} is short", guide.steps.size <= 5 && guide.steps.all { it.length <= 220 })
        }
        assertTrue("at least 30 guides", g.size >= 30)
        // Every way to try something is offered by some guide.
        assertEquals(HelpTry.entries.toSet(), g.mapNotNull { it.tryIt }.toSet())
    }

    @Test fun searchFindsGuidesByTheirWordsBestFirst() {
        assertEquals(HelpGuides.all, HelpGuides.search("  "))
        val swipe = HelpGuides.search("swipe").map { it.id }
        assertTrue(swipe.containsAll(listOf("move-pin", "customise")))
        assertTrue("web" !in swipe)
        // Every word must match; a title match ranks first.
        assertEquals("backups", HelpGuides.search("backup restore").first().id)
        assertEquals("versions", HelpGuides.search("version history").first().id)
        // Case and accents don't matter.
        assertEquals(HelpGuides.search("theme").map { it.id }, HelpGuides.search("THÈME").map { it.id })
        assertTrue(HelpGuides.search("zebra crossing").isEmpty())
    }

    private fun projectRoot(): File {
        var dir: File? = File("").absoluteFile
        while (dir != null && !File(dir, "settings.gradle.kts").exists()) dir = dir.parentFile
        return checkNotNull(dir)
    }

    /** Every string literal in the app's sources, curly apostrophes made straight. */
    private val shown: Set<String> by lazy {
        val root = projectRoot()
        val dirs = listOf("app/src/main") + File(root, "feature").listFiles().orEmpty().map { "feature/${it.name}/src/main" }
        dirs.map { File(root, it) }.filter { it.isDirectory }.flatMap { d -> d.walk().filter { it.extension == "kt" }.toList() }
            .flatMap { f -> literals(f.readText()) }
            .map { it.replace('’', '\'') }
            .toSet()
    }

    /**
     * The contents of every "…" on each line (escapes kept as written; a template's $x stays in),
     * outside comments: a name a comment quotes ("the button needn't say Import from Libraries 2…")
     * is not one the app shows.
     */
    private fun literals(src: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < src.length) {
            if (src.startsWith("//", i)) { while (i < src.length && src[i] != '\n') i++; continue }
            if (src.startsWith("/*", i)) { i = src.indexOf("*/", i + 2).let { if (it < 0) src.length else it + 2 }; continue }
            if (src[i] == '"' && !src.startsWith("\"\"\"", i)) {
                val sb = StringBuilder(); i++
                while (i < src.length && src[i] != '"' && src[i] != '\n') { if (src[i] == '\\' && i + 1 < src.length) { sb.append(src[i + 1]); i += 2 } else sb.append(src[i++]) }
                out += sb.toString()
            }
            i++
        }
        return out
    }

    /** "Settings → Storage → Attachments lists them": each name after an arrow, up to its punctuation. */
    @Test fun everyPlaceAGuideNamesIsOneTheAppShows() {
        val missing = mutableListOf<String>()
        for (g in HelpGuides.all) for (step in g.steps) {
            for (m in Regex("→ ([^→.,;:(]+)").findAll(step)) {
                val named = m.groupValues[1].trim()
                // A name with an ellipsis ends there ("Import notes… opens a backup"): the app shows it whole.
                val dots = named.indexOf('…')
                val words = named.trimEnd('…').split(' ')
                // Otherwise the longest run of its first words that the app shows as a label (with or without an ellipsis).
                val found = if (dots >= 0) named.substring(0, dots + 1) in shown
                    else (words.size downTo 1).any { n -> val label = words.take(n).joinToString(" "); label in shown || "$label…" in shown }
                if (!found) missing += "${g.id}: “${m.groupValues[1].trim()}” in “$step”"
            }
        }
        assertTrue("guides name places the app doesn't show:\n" + missing.joinToString("\n"), missing.isEmpty())
    }

    /** The test's own reading of a step, on samples. */
    @Test fun aRenamedPlaceWouldBeCaught() {
        assertTrue("Version history" in shown)
        assertTrue("Version histories" !in shown && "Backups vault" !in shown)
        // The import button's old name lives on only in a comment, so it counts for nothing.
        assertTrue("Import notes…" in shown && "Import from Libraries 2…" !in shown)
    }

    /** The longest run of [segment]'s first words that is one of [labels] (with or without its ellipsis), or null. */
    private fun label(segment: String, labels: Set<String>): String? {
        val words = segment.trim().split(' ')
        for (n in words.size downTo 1) {
            val l = words.take(n).joinToString(" ").trimEnd('.', ',', ';', ':')
            if (l in labels) return l
            if ("$l…" in labels) return "$l…"
            if (l.trimEnd('…') in labels) return l.trimEnd('…')
        }
        return null
    }

    /** Each "Root → A → B…" path in [step], as its segments after the root. */
    private fun paths(step: String, root: String): List<List<String>> =
        Regex(Regex.escape(root) + " → ").findAll(step).map { m -> step.substring(m.range.first + root.length).split("→").drop(1).map { it.trim() } }.toList()

    /** Settings' cards, by the titles their sources give SettingsCard. */
    private val settingsCards: Set<String> by lazy {
        val root = projectRoot()
        val dirs = listOf("app/src/main") + File(root, "feature").listFiles().orEmpty().map { "feature/${it.name}/src/main" }
        dirs.map { File(root, it) }.filter { it.isDirectory }.flatMap { d -> d.walk().filter { it.extension == "kt" }.toList() }
            .flatMap { f -> Regex("""SettingsCard\("([^"]+)"""").findAll(f.readText()).map { it.groupValues[1] }.toList() }.toSet()
    }

    @Test fun settingsPathsStartAtACard() {
        val bad = mutableListOf<String>()
        for (g in HelpGuides.all) for (step in g.steps) for (path in paths(step, "Settings")) {
            if (label(path[0], settingsCards) == null) bad += "${g.id}: “Settings → ${path[0].trim()}” is no card of Settings ($settingsCards)"
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun moreOptionsPathsNameTheSheetsSectionAndRow() {
        val sections = NoteActions.allLabels.keys - ""
        val top = NoteActions.allLabels.getValue("")
        val ways = ShareFormat.entries.map { it.label }.toSet()
        val bad = mutableListOf<String>()
        for (g in HelpGuides.all) for (step in g.steps) for (path in paths(step, "More options")) {
            val first = label(path[0], sections + top)
            when {
                first == null -> bad += "${g.id}: “More options → ${path[0].trim()}” is neither a section (${sections}) nor a top button ($top)"
                first in sections -> if (path.size < 2 || label(path[1], NoteActions.allLabels.getValue(first)) == null)
                    bad += "${g.id}: “More options → $first → ${path.getOrNull(1)?.trim()}” is no row of $first (${NoteActions.allLabels[first]})"
                first == "Share…" -> if (path.size >= 2 && label(path[1], ways) == null) bad += "${g.id}: “Share… → ${path[1].trim()}” is no way to share ($ways)"
            }
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    /** The test's own reading of paths, on samples: a row out of its section, or a card that is a button, is caught. */
    @Test fun aWrongPathWouldBeCaught() {
        assertTrue("Help and customising" in settingsCards && "Customise" !in settingsCards)
        assertEquals(listOf(listOf("Look", "Status… labels it")), paths("More options → Look → Status… labels it", "More options"))
        assertEquals(null, label("Version history", NoteActions.allLabels.keys + NoteActions.allLabels.getValue("")))
        assertEquals("Version history", label("Version history.", NoteActions.allLabels.getValue("History")))
        assertEquals("Lock note…", label("Lock note…. The first time", NoteActions.allLabels.getValue("Note")))
    }

    /** Renaming a note updates its links by itself (only a rename cut short by the app being killed asks). */
    @Test fun theLinksGuideSaysRenamesUpdateLinks() {
        val links = HelpGuides.all.single { it.id == "links" }.steps.joinToString(" ")
        assertTrue(links, "offers to update" !in links && "updated for you" in links)
    }
}
