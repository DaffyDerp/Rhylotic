package com.daffyderp.rhylotic.feature.notes

import java.io.ByteArrayInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManuscriptExportTest {
    private val book = Manuscript(
        "The Crossing", "Jade Ledbetter",
        listOf(
            ManuscriptChapter("One: The ferry", listOf(
                ManuscriptScene("Departure", "---\nstatus: draft\n---\nThe ferry left **late**, as it always did.\n\nMara counted the *lamps* along the wall."),
                ManuscriptScene("On deck", "Wind & spray. A < B was the rule.\n\n- [x] eggs\n- [ ] letters"),
            )),
            ManuscriptChapter("Two: The island", listOf(
                ManuscriptScene("Arrival", "# The quay\n\nNobody met the boat.[^1]\n\n[^1]: It was a Sunday.\n\n| Who | Where |\n|--|--|\n| Ada | quay |"),
            )),
        ),
    )

    private fun unzip(bytes: ByteArray): List<Pair<ZipEntry, String>> = buildList {
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) { val e = z.nextEntry ?: break; add(e to z.readBytes().toString(Charsets.UTF_8)) }
        }
    }

    private fun wellFormed(name: String, xml: String) {
        try { DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray())) }
        catch (e: Exception) { throw AssertionError("$name is not well-formed XML: ${e.message}\n${xml.take(600)}") }
    }

    @Test fun htmlBreaksScenesNotChaptersAndDropsFrontMatter() {
        val h = ManuscriptExport.html(book)
        assertTrue(h.contains("<h1 class=\"booktitle\">The Crossing</h1>"))
        assertEquals("one break: between the two scenes of chapter one", 1, Regex("class=\"break\"").findAll(h).count())
        assertFalse("front matter left out", h.contains("status: draft"))
        assertTrue(h.contains("<strong>late</strong>") && h.contains("<em>lamps</em>"))
        assertFalse("scene titles off by default", h.contains("Departure"))
        assertTrue("on when asked", ManuscriptExport.html(book, CompileOptions(sceneTitles = true)).contains("<h3 class=\"scene\">Departure</h3>"))
        // A note's own # heading sits under the chapter heading.
        assertTrue(h.contains("<h3>The quay</h3>"))
    }

    @Test fun epubIsAValidPackage() {
        val files = unzip(ManuscriptExport.epub(book, id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z"))
        val (first, mime) = files.first()
        assertEquals("mimetype comes first", "mimetype", first.name)
        assertEquals("and is stored, not compressed", ZipEntry.STORED, first.method)
        assertEquals("application/epub+zip", mime)
        val names = files.map { it.first.name }
        assertTrue(names.containsAll(listOf("META-INF/container.xml", "OEBPS/content.opf", "OEBPS/nav.xhtml", "OEBPS/title.xhtml", "OEBPS/ch1.xhtml", "OEBPS/ch2.xhtml")))
        files.filter { it.first.name.endsWith(".xml") || it.first.name.endsWith(".xhtml") || it.first.name.endsWith(".opf") }.forEach { (e, text) -> wellFormed(e.name, text) }
        val opf = files.first { it.first.name == "OEBPS/content.opf" }.second
        assertTrue("spine in reading order", opf.indexOf("idref=\"title\"") < opf.indexOf("idref=\"ch1\"") && opf.indexOf("idref=\"ch1\"") < opf.indexOf("idref=\"ch2\""))
        assertTrue(opf.contains("<dc:title>The Crossing</dc:title>") && opf.contains("<dc:creator>Jade Ledbetter</dc:creator>"))
        val nav = files.first { it.first.name == "OEBPS/nav.xhtml" }.second
        assertTrue(nav.contains("One: The ferry") && nav.contains("href=\"ch2.xhtml\""))
        val ch1 = files.first { it.first.name == "OEBPS/ch1.xhtml" }.second
        assertTrue("& and < escaped", ch1.contains("Wind &amp; spray. A &lt; B"))
    }

    @Test fun docxIsWellFormedWithChaptersOnNewPagesAndFormattingKept() {
        val files = unzip(ManuscriptExport.docx(book))
        val names = files.map { it.first.name }
        assertTrue(names.containsAll(listOf("[Content_Types].xml", "_rels/.rels", "word/document.xml", "word/styles.xml", "word/_rels/document.xml.rels")))
        files.forEach { (e, text) -> wellFormed(e.name, text) }
        val doc = files.first { it.first.name == "word/document.xml" }.second
        assertEquals("two chapters, each on a new page", 2, Regex("<w:pStyle w:val=\"Heading1\"/><w:pageBreakBefore/>").findAll(doc).count())
        assertTrue("bold kept", Regex("<w:rPr><w:b/></w:rPr><w:t xml:space=\"preserve\">late</w:t>").containsMatchIn(doc))
        assertTrue("italic kept", Regex("<w:rPr><w:i/></w:rPr><w:t xml:space=\"preserve\">lamps</w:t>").containsMatchIn(doc))
        assertTrue("first paragraph flush, then indented", doc.indexOf("FirstParagraph") < doc.indexOf("BodyText"))
        assertTrue("scene break between scenes", doc.contains("<w:pStyle w:val=\"SceneBreak\"/></w:pPr><w:r><w:t xml:space=\"preserve\">⁂</w:t>"))
        assertTrue("tasks keep their boxes", doc.contains("☑ ") && doc.contains("☐ "))
        assertTrue("a table", doc.contains("<w:tbl>"))
        assertFalse("front matter left out", doc.contains("status: draft"))
    }

    @Test fun xhtmlClosesVoidElements() {
        assertEquals("<p>a<br/>b</p><hr class=\"fn\"/><img src=\"x\" alt=\"y\"/>", ManuscriptExport.toXhtml("<p>a<br>b</p><hr class=\"fn\"><img src=\"x\" alt=\"y\">"))
    }

    @Test fun frontMatterIsCutOnlyWhenItIsFrontMatter() {
        assertEquals("Body", ManuscriptExport.withoutFrontMatter("---\na: b\n---\nBody"))
        assertEquals("No front matter\n---\nrule", ManuscriptExport.withoutFrontMatter("No front matter\n---\nrule"))
    }

    /** With EXPORT_DIR set, writes the three files out so outside tools (epubcheck, python-docx) can check them. */
    @Test fun writeFilesForOutsideChecks() {
        val dir = System.getenv("EXPORT_DIR") ?: return
        java.io.File(dir).mkdirs()
        java.io.File(dir, "crossing.epub").writeBytes(ManuscriptExport.epub(book, id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z"))
        java.io.File(dir, "crossing.docx").writeBytes(ManuscriptExport.docx(book))
        java.io.File(dir, "crossing.html").writeText(ManuscriptExport.html(book))
    }
}
