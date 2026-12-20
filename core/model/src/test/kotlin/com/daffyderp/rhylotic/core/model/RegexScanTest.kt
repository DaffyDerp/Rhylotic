package com.daffyderp.rhylotic.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class RegexScanTest {
    private fun same(re: Regex, input: String) {
        val a = re.findAll(input).toList()
        val b = re.scan(input).toList()
        assertEquals("count for /${re.pattern}/ in \"$input\"", a.size, b.size)
        for ((x, y) in a.zip(b)) {
            assertEquals(x.range, y.range)
            assertEquals(x.value, y.value)
            assertEquals(x.groupValues, y.groupValues)
            assertEquals(x.groups.map { it?.range }, y.groups.map { it?.range })
        }
    }

    @Test fun findsWhatFindAllFinds() {
        val patterns = listOf(
            Regex("""\[\[([^\]|#]+)(?:#([^\]|]+))?(?:\|([^\]]+))?\]\]"""), // groups that may not match
            Regex("""(?<![\w/])#([\p{L}\p{N}_/-]+)"""),
            Regex("""[\p{L}\p{N}'’]+"""),
            Regex("""x*"""), // empty matches
            Regex("""^#{1,6} (.*)$""", RegexOption.MULTILINE),
        )
        val r = java.util.Random(3)
        val alphabet = "ab #[]|x\n’'-/é1"
        repeat(400) {
            val s = buildString { repeat(r.nextInt(60)) { append(alphabet[r.nextInt(alphabet.length)]) } }
            for (p in patterns) { same(p, s); assertEquals(p.findAll(s).count(), p.countIn(s)) }
        }
        same(patterns[0], "See [[Character notes]] and [[the harbour#Quay|quay]] and [[x|y]].")
    }

    @Test fun namedGroupsAreThereAsInFindAll() {
        val re = Regex("""(?<year>\d{4})-(?<month>\d{2})(?<=\d)(?:x(?<tail>z))?""")
        assertEquals(listOf("year", "month", "tail"), groupNames(re.pattern))
        val a = re.findAll("1962-03 and 2026-12xz").toList()
        val b = re.scan("1962-03 and 2026-12xz").toList()
        for ((x, y) in a.zip(b)) for (n in listOf("year", "month", "tail")) {
            assertEquals((x.groups as MatchNamedGroupCollection)[n], (y.groups as MatchNamedGroupCollection)[n])
        }
        // Replace all with ${name}: the found text, not nothing.
        val (out, n) = TextFind.replaceAll("Sailed 1962-03, back 1963-11.", """(?<year>\d{4})-(?<month>\d{2})""", "\${month}/\${year}", TextFind.Options(regex = true))
        assertEquals("Sailed 03/1962, back 11/1963." to 2, out to n)
    }

    /** Kotlin's findAll copies the whole text per match on Android (a 100k-word note froze the app). */
    @Test fun theAppsSourcesUseScanNotFindAll() {
        var root: File? = File("").absoluteFile
        while (root != null && !File(root, "settings.gradle.kts").exists()) root = root.parentFile
        checkNotNull(root)
        val dirs = listOf("app/src/main") + listOf("core", "feature").flatMap { g -> File(root, g).listFiles().orEmpty().map { "$g/${it.name}/src/main" } }
        val files = dirs.map { File(root, it) }.filter { it.isDirectory }.flatMap { d -> d.walk().filter { it.extension == "kt" }.toList() }
        assertTrue(files.size > 50)
        val offenders = files.flatMap { f -> f.readLines().mapIndexedNotNull { n, line -> if (".findAll(" in line.substringBefore("//")) "${f.relativeTo(root)}:${n + 1}: ${line.trim()}" else null } }
        assertTrue("use Regex.scan, not findAll:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
