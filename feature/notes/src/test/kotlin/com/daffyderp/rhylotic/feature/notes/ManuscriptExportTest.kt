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

    // ---------- pictures ----------

    /** A real PNG, [w]×[h], striped in moss and paper (written here: unit tests have no image encoder). */
    private fun png(w: Int, h: Int): ByteArray {
        fun chunk(out: java.io.DataOutputStream, type: String, data: ByteArray) {
            out.writeInt(data.size); val t = type.toByteArray(Charsets.US_ASCII); out.write(t); out.write(data)
            out.writeInt(java.util.zip.CRC32().apply { update(t); update(data) }.value.toInt())
        }
        val raw = java.io.ByteArrayOutputStream()
        for (y in 0 until h) { raw.write(0); for (x in 0 until w) { val c = if ((x / 4 + y / 4) % 2 == 0) intArrayOf(0x2F, 0x4A, 0x3A) else intArrayOf(0xF2, 0xE6, 0xC9); c.forEach(raw::write) } }
        val bytes = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(bytes).use { out ->
            out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
            chunk(out, "IHDR", java.nio.ByteBuffer.allocate(13).putInt(w).putInt(h).put(8).put(2).put(0).put(0).put(0).array())
            chunk(out, "IDAT", java.io.ByteArrayOutputStream().also { o -> java.util.zip.DeflaterOutputStream(o).use { it.write(raw.toByteArray()) } }.toByteArray())
            chunk(out, "IEND", ByteArray(0))
        }
        return bytes.toByteArray()
    }
    private val wall = png(40, 30)
    /** A 20×40 JPEG and a 7×5 GIF, made with Pillow. */
    private val gull = java.util.Base64.getDecoder().decode("/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAA0JCgsKCA0LCgsODg0PEyAVExISEyccHhcgLikxMC4pLSwzOko+MzZGNywtQFdBRkxOUlNSMj5aYVpQYEpRUk//2wBDAQ4ODhMREyYVFSZPNS01T09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT09PT0//wAARCAAoABQDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEBAQAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwDmKKKKkwCiiigDs/8AhA/+on/5A/8AsqP+ED/6if8A5A/+yrs6Kx52dPs4nGf8IH/1E/8AyB/9lRXZ0Uc7D2cQoooqSwooooA//9k=")
    private val tinyGif = java.util.Base64.getDecoder().decode("R0lGODdhBwAFAIAAAAAAAAAAACwAAAAABwAFAAAIDAABCBxIsKDBgwcDAgA7")
    /** A scene with a picture used twice (at 60%), a second without a caption, and one whose file is gone. */
    private val illustrated = Manuscript(
        "The Crossing", "", listOf(
            ManuscriptChapter("One", listOf(ManuscriptScene("Quay", "The quay was empty.\n\n![The harbour wall|60](att:wall)\n\nNobody met the boat.\n\n![Gone](att:lost)"))),
            ManuscriptChapter("Two", listOf(ManuscriptScene("Gull", "![](att:gull)\n\nThe gull again.\n\n![The harbour wall|60](att:wall)"))),
        ),
    )
    private val reads = mutableListOf<String>()
    private val pictures: (String) -> ExportImage? = { id -> reads += id; when (id) { "wall" -> ExportImage.sniff(wall); "gull" -> ExportImage.sniff(gull); else -> null } }

    private fun unzipBytes(bytes: ByteArray): Map<String, ByteArray> = buildMap {
        ZipInputStream(ByteArrayInputStream(bytes)).use { z -> while (true) { val e = z.nextEntry ?: break; put(e.name, z.readBytes()) } }
    }

    @Test fun sniffReadsTypeAndSizeFromTheHeader() {
        ExportImage.sniff(wall)!!.let { assertEquals("image/png", it.mime); assertEquals(40, it.width); assertEquals(30, it.height); assertEquals("png", it.extension) }
        ExportImage.sniff(gull)!!.let { assertEquals("image/jpeg", it.mime); assertEquals(20, it.width); assertEquals(40, it.height) }
        ExportImage.sniff(tinyGif)!!.let { assertEquals("image/gif", it.mime); assertEquals(7, it.width); assertEquals(5, it.height) }
        assertEquals(null, ExportImage.sniff("not a picture at all".toByteArray()))
        assertEquals(null, ExportImage.sniff(ByteArray(0)))
    }

    @Test fun epubCarriesPicturesWithCaptions() {
        val bytes = ManuscriptExport.epub(illustrated, id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z", images = pictures)
        val files = unzipBytes(bytes)
        assertEquals("each picture read once, however often it's used", listOf("wall", "lost", "gull"), reads)
        assertTrue("the picture's bytes are in the book", files["OEBPS/images/pic1.png"]!!.contentEquals(wall))
        assertTrue(files["OEBPS/images/pic2.jpeg"]!!.contentEquals(gull))
        assertEquals("used twice, stored once", 2, files.keys.count { it.startsWith("OEBPS/images/") })
        val dom = { name: String -> DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(ByteArrayInputStream(files.getValue(name))) }
        val items = dom("OEBPS/content.opf").getElementsByTagName("item").let { l -> (0 until l.length).map { l.item(it) as org.w3c.dom.Element } }
        assertTrue("the manifest lists the picture", items.any { it.getAttribute("href") == "images/pic1.png" && it.getAttribute("media-type") == "image/png" })
        assertTrue(items.any { it.getAttribute("href") == "images/pic2.jpeg" && it.getAttribute("media-type") == "image/jpeg" })
        val ch1 = dom("OEBPS/ch1.xhtml")
        val img = ch1.getElementsByTagName("img").item(0) as org.w3c.dom.Element
        assertEquals("images/pic1.png", img.getAttribute("src"))
        assertEquals("the caption is the alt text, without the size", "The harbour wall", img.getAttribute("alt"))
        assertEquals("width:60%", img.getAttribute("style"))
        assertEquals("The harbour wall", ch1.getElementsByTagName("figcaption").item(0).textContent)
        val ch1Text = String(files.getValue("OEBPS/ch1.xhtml"))
        assertTrue("a picture that can't be read leaves its caption", ch1Text.contains("<p class=\"missing\">[Gone]</p>"))
        val ch2 = dom("OEBPS/ch2.xhtml").getElementsByTagName("img")
        assertEquals(listOf("images/pic2.jpeg", "images/pic1.png"), (0 until ch2.length).map { (ch2.item(it) as org.w3c.dom.Element).getAttribute("src") })
        assertEquals("no caption: an empty alt, no figcaption", "", (ch2.item(0) as org.w3c.dom.Element).getAttribute("alt"))
        files.filterKeys { it.endsWith(".xhtml") || it.endsWith(".opf") || it.endsWith(".xml") }.forEach { (n, b) -> wellFormed(n, String(b)) }
    }

    @Test fun docxCarriesPicturesAsInlineDrawingsWithCaptions() {
        val files = unzipBytes(ManuscriptExport.docx(illustrated, images = pictures))
        files.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }.forEach { (n, b) -> wellFormed(n, String(b)) }
        assertTrue(files["word/media/image1.png"]!!.contentEquals(wall))
        assertTrue(files["word/media/image2.jpeg"]!!.contentEquals(gull))
        val rels = String(files.getValue("word/_rels/document.xml.rels"))
        assertTrue(rels, rels.contains("Id=\"rIdImg1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"media/image1.png\""))
        val types = String(files.getValue("[Content_Types].xml"))
        assertTrue(types.contains("<Default Extension=\"png\" ContentType=\"image/png\"/>") && types.contains("<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>"))
        val doc = String(files.getValue("word/document.xml"))
        assertEquals("three drawings: the wall twice and the gull", 3, Regex("<w:drawing>").findAll(doc).count())
        assertEquals("both uses of the wall point at one file", 2, Regex("r:embed=\"rIdImg1\"").findAll(doc).count())
        // The text block is 9026 twips wide (A4 less two inches) = 5,731,510 EMU; the wall asks for 60% of it, 4:3.
        assertTrue(doc, doc.contains("<wp:extent cx=\"3438906\" cy=\"2579179\"/>"))
        assertTrue("no size: the full width, 1:2", doc.contains("<wp:extent cx=\"5731510\" cy=\"11463020\"/>").not() && doc.contains("cx=\"4431665\" cy=\"8863330\""))
        assertTrue("the caption as an italic paragraph", doc.contains("<w:pStyle w:val=\"Caption\"/></w:pPr><w:r><w:rPr><w:i/></w:rPr><w:t xml:space=\"preserve\">The harbour wall</w:t>"))
        assertTrue("and as the picture's description", doc.contains("descr=\"The harbour wall\""))
        assertTrue("a picture that can't be read leaves its caption", doc.contains("[Gone]"))
        assertFalse("the size never shows as text", doc.contains("|60"))
    }

    /** Opens the files as other programs do: python-docx for Word, zipfile + minidom for EPUB (skipped where they're missing). */
    @Test fun picturesOpenInPythonDocxAndMinidom() {
        val python = listOf("python3", "-I", "-c", "import docx, xml.dom.minidom")
        org.junit.Assume.assumeTrue("python3 with python-docx", runCatching { ProcessBuilder(python).start().waitFor() == 0 }.getOrDefault(false))
        val dir = java.nio.file.Files.createTempDirectory("rhy-export").toFile()
        java.io.File(dir, "book.docx").writeBytes(ManuscriptExport.docx(illustrated, images = pictures))
        java.io.File(dir, "book.epub").writeBytes(ManuscriptExport.epub(illustrated, id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z", images = pictures))
        java.io.File(dir, "wall.png").writeBytes(wall)
        java.io.File(dir, "dirty.docx").writeBytes(ManuscriptExport.docx(dirty, CompileOptions(sceneTitles = true)))
        java.io.File(dir, "dirty.epub").writeBytes(ManuscriptExport.epub(dirty, id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z", language = "pt-BR"))
        java.io.File(dir, "empty.epub").writeBytes(ManuscriptExport.epub(Manuscript("Nothing yet", "", emptyList()), CompileOptions(titlePage = false), id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z"))
        val script = java.io.File(dir, "check.py").apply { writeText(PY_CHECK) }
        val p = ProcessBuilder("python3", "-I", script.path, dir.path).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        assertEquals(out, 0, p.waitFor())
        assertTrue(out, out.contains("ok"))
    }

    private val PY_CHECK = """
import sys, zipfile, xml.dom.minidom, docx
from docx.enum.shape import WD_INLINE_SHAPE
d = sys.argv[1]
wall = open(d + '/wall.png', 'rb').read()
doc = docx.Document(d + '/book.docx')
shapes = doc.inline_shapes
assert len(shapes) == 3, len(shapes)
assert all(s.type == WD_INLINE_SHAPE.PICTURE for s in shapes)
sec = doc.sections[0]
text_w = sec.page_width - sec.left_margin - sec.right_margin
assert abs(shapes[0].width - text_w * 0.6) < 2, (shapes[0].width, text_w)
blip = shapes[0]._inline.graphic.graphicData.pic.blipFill.blip.embed
assert doc.part.related_parts[blip].blob == wall
caps = [p for p in doc.paragraphs if p.style.name == 'Caption']
assert [p.text for p in caps] == ['The harbour wall', '[Gone]', 'The harbour wall'], [p.text for p in caps]
assert all(r.italic for r in caps[0].runs)
z = zipfile.ZipFile(d + '/book.epub')
assert z.read('OEBPS/images/pic1.png') == wall
opf = xml.dom.minidom.parseString(z.read('OEBPS/content.opf'))
hrefs = {i.getAttribute('href'): i.getAttribute('media-type') for i in opf.getElementsByTagName('item')}
assert hrefs['images/pic1.png'] == 'image/png' and hrefs['images/pic2.jpeg'] == 'image/jpeg', hrefs
ch = xml.dom.minidom.parseString(z.read('OEBPS/ch1.xhtml'))
img = ch.getElementsByTagName('img')[0]
assert img.getAttribute('src') == 'images/pic1.png' and img.getAttribute('alt') == 'The harbour wall'
dirty = docx.Document(d + '/dirty.docx')
texts = [p.text for p in dirty.paragraphs]
assert 'The Crossing' in texts and 'Jade Ledbetter' in texts, texts
for name in ('dirty.epub', 'empty.epub'):
    z = zipfile.ZipFile(d + '/' + name)
    root = xml.dom.minidom.parseString(z.read('META-INF/container.xml')).getElementsByTagName('rootfile')[0].getAttribute('full-path')
    opf = xml.dom.minidom.parseString(z.read(root))
    spine = [i.getAttribute('idref') for i in opf.getElementsByTagName('itemref')]
    items = {i.getAttribute('id'): i.getAttribute('href') for i in opf.getElementsByTagName('item')}
    assert spine and all(s in items for s in spine), (name, spine)
    for i, href in items.items():
        if href.endswith('.xhtml'):
            page = xml.dom.minidom.parseString(z.read('OEBPS/' + href))
            lang = page.documentElement.getAttribute('xml:lang')
            assert lang == ('pt-BR' if name == 'dirty.epub' else 'en'), (name, href, lang)
    nav = xml.dom.minidom.parseString(z.read('OEBPS/nav.xhtml'))
    assert nav.getElementsByTagName('li'), name
print('ok')
"""

    // ---------- every book valid ----------

    private fun dom(bytes: ByteArray): org.w3c.dom.Document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    private fun org.w3c.dom.NodeList.elements() = (0 until length).map { item(it) as org.w3c.dom.Element }

    /**
     * What epubcheck would look at first, read as a reader does: mimetype first and stored; the
     * container names the package; every manifest item is in the book; the spine isn't empty and
     * names only manifest items; the contents list has at least one entry pointing at a page in the
     * book; every page parses as XHTML with the book's language; dc:language matches.
     */
    private fun assertValidEpub(bytes: ByteArray, language: String = "en") {
        val entries = mutableListOf<ZipEntry>()
        val files = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z -> while (true) { val e = z.nextEntry ?: break; entries += e; files[e.name] = z.readBytes() } }
        assertEquals("mimetype", entries.first().name)
        assertEquals(ZipEntry.STORED, entries.first().method)
        val rootfile = dom(files.getValue("META-INF/container.xml")).getElementsByTagName("rootfile").elements().single().getAttribute("full-path")
        val opfBytes = files[rootfile] ?: throw AssertionError("the container names $rootfile, which isn't in the book")
        val opf = dom(opfBytes)
        val base = rootfile.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
        val items = opf.getElementsByTagName("item").elements().associate { it.getAttribute("id") to it }
        items.values.forEach { assertTrue("manifest item ${it.getAttribute("href")} is in the book", files.containsKey(base + it.getAttribute("href"))) }
        val spine = opf.getElementsByTagName("itemref").elements().map { it.getAttribute("idref") }
        assertTrue("the spine isn't empty", spine.isNotEmpty())
        spine.forEach { assertTrue("spine item $it is in the manifest", it in items) }
        assertEquals(language, opf.getElementsByTagNameNS("http://purl.org/dc/elements/1.1/", "language").item(0).textContent)
        assertTrue("a title", opf.getElementsByTagNameNS("http://purl.org/dc/elements/1.1/", "title").item(0).textContent.isNotBlank())
        val navItem = items.values.single { it.getAttribute("properties").split(' ').contains("nav") }
        val nav = dom(files.getValue(base + navItem.getAttribute("href")))
        val links = nav.getElementsByTagName("ol").elements().first().getElementsByTagName("a").elements().map { it.getAttribute("href") }
        assertTrue("the contents list isn't empty", links.isNotEmpty())
        links.forEach { assertTrue("contents entry $it is in the book", files.containsKey(base + it.substringBefore('#'))) }
        items.values.filter { it.getAttribute("media-type") == "application/xhtml+xml" }.forEach { item ->
            val name = base + item.getAttribute("href")
            val text = String(files.getValue(name))
            wellFormed(name, text)
            val html = dom(files.getValue(name)).documentElement
            assertEquals("$name xml:lang", language, html.getAttributeNS("http://www.w3.org/XML/1998/namespace", "lang"))
            assertEquals("$name lang", language, html.getAttribute("lang"))
            assertTrue("$name has a title", html.getElementsByTagName("title").item(0).textContent.isNotBlank())
        }
    }

    @Test fun everyEpubIsValidHoweverItIsSet() {
        val empty = Manuscript("The Crossing", "", emptyList())
        for (titlePage in listOf(true, false)) for (m in listOf(book, empty, Manuscript("", "", listOf(ManuscriptChapter("", emptyList()))))) {
            val bytes = ManuscriptExport.epub(m, CompileOptions(titlePage = titlePage), id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z")
            try { assertValidEpub(bytes) } catch (e: AssertionError) { throw AssertionError("titlePage=$titlePage, ${m.chapters.size} chapters: ${e.message}", e) }
        }
        // With no chapters and the title page off, the title page is still there: the one page.
        val files = unzip(ManuscriptExport.epub(empty, CompileOptions(titlePage = false), id = "x", modified = "2026-12-19T12:00:00Z")).associate { it.first.name to it.second }
        assertTrue(files.getValue("OEBPS/content.opf").contains("<itemref idref=\"title\"/>"))
        assertTrue(files.getValue("OEBPS/title.xhtml").contains("The Crossing"))
        // With chapters, off means off.
        assertFalse(unzip(ManuscriptExport.epub(book, CompileOptions(titlePage = false), id = "x", modified = "2026-12-19T12:00:00Z")).any { it.first.name == "OEBPS/title.xhtml" })
    }

    @Test fun theBooksLanguageIsTheAppsNotAlwaysEnglish() {
        val bytes = ManuscriptExport.epub(book, id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z", language = "pt-BR")
        assertValidEpub(bytes, "pt-BR")
        val doc = unzip(ManuscriptExport.docx(book, language = "pt-BR")).associate { it.first.name to it.second }
        assertTrue("Word proofs it in the book's language", doc.getValue("word/styles.xml").contains("<w:lang w:val=\"pt-BR\"/>"))
        assertTrue("the PDF page hyphenates in it", ManuscriptExport.html(book, language = "pt-BR").contains("<html lang=\"pt-BR\">"))
        assertEquals("pt-BR", ManuscriptExport.languageTag(java.util.Locale.forLanguageTag("pt-BR")))
        assertEquals("de", ManuscriptExport.languageTag(java.util.Locale.GERMAN))
        assertEquals("sr-Latn-RS", ManuscriptExport.languageTag(java.util.Locale.forLanguageTag("sr-Latn-RS")))
        assertEquals("extensions dropped", "ar-EG", ManuscriptExport.languageTag(java.util.Locale.forLanguageTag("ar-EG-u-nu-arab")))
        assertEquals("no language: English", "en", ManuscriptExport.languageTag(java.util.Locale.ROOT))
        assertEquals("en", ManuscriptExport.languageTag(null))
    }

    /** Pasted text with control characters (a form feed, a vertical tab, NUL, U+FFFF) in titles and scenes. */
    private val dirty = Manuscript(
        "The Cross\u000Cing", "Jade\u0000 Ledbetter",
        listOf(ManuscriptChapter("One\u000B: the ferry", listOf(
            ManuscriptScene("Dep\u0007arture", "The ferry\u0008 left **la\u001Bte**.\tTabs stay.\n\nMara\uFFFF counted\uFFFE the lamps.\u0001"),
            ManuscriptScene("On deck", "- [x] eg\u0002gs\n\n| Who\u0003 | Where |\n|--|--|\n| Ada | quay\u0004 |"),
        ))),
    )

    @Test fun controlCharactersNeverReachTheXml() {
        val bad = Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\uFFFE\\uFFFF]")
        val epub = unzip(ManuscriptExport.epub(dirty, CompileOptions(sceneTitles = true), id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z"))
        assertValidEpub(ManuscriptExport.epub(dirty, CompileOptions(sceneTitles = true), id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z"))
        epub.forEach { (e, text) -> assertFalse("${e.name} holds a control character", bad.containsMatchIn(text)) }
        val ch1 = epub.first { it.first.name == "OEBPS/ch1.xhtml" }.second
        assertTrue("the words around them stay", ch1.contains("<strong>late</strong>") && ch1.contains("Mara counted the lamps.") && ch1.contains("Departure"))
        assertTrue("tabs and line breaks are kept", ch1.contains("\tTabs stay."))
        val docx = unzip(ManuscriptExport.docx(dirty, CompileOptions(sceneTitles = true)))
        docx.forEach { (e, text) -> wellFormed(e.name, text); assertFalse("${e.name} holds a control character", bad.containsMatchIn(text)) }
        val doc = docx.first { it.first.name == "word/document.xml" }.second
        assertTrue(doc.contains(">The Crossing<") && doc.contains(">Jade Ledbetter<") && doc.contains(">eggs<"))
        assertEquals("abc\t\n\rd", ManuscriptExport.xmlSafe("a\u0000b\u001Fc\t\n\r\uFFFEd\uFFFF"))
        val clean = "Nothing to take out — “quotes”, emoji \uD83D\uDE00, and ⁂."
        assertTrue("untouched text is the same string", ManuscriptExport.xmlSafe(clean) === clean)
    }

    /** With EXPORT_DIR set, writes the three files out so outside tools (epubcheck, python-docx) can check them. */
    @Test fun writeFilesForOutsideChecks() {
        val dir = System.getenv("EXPORT_DIR") ?: return
        java.io.File(dir).mkdirs()
        java.io.File(dir, "crossing.epub").writeBytes(ManuscriptExport.epub(book, id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z"))
        java.io.File(dir, "crossing.docx").writeBytes(ManuscriptExport.docx(book))
        java.io.File(dir, "crossing.html").writeText(ManuscriptExport.html(book))
        // The cases that used to make an invalid book: no chapters with the title page off, control characters, another language.
        java.io.File(dir, "empty-no-title.epub").writeBytes(ManuscriptExport.epub(Manuscript("Nothing yet", "", emptyList()), CompileOptions(titlePage = false), id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z"))
        java.io.File(dir, "dirty-pt.epub").writeBytes(ManuscriptExport.epub(dirty, CompileOptions(sceneTitles = true), id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z", language = "pt-BR"))
        java.io.File(dir, "dirty.docx").writeBytes(ManuscriptExport.docx(dirty, CompileOptions(sceneTitles = true), language = "pt-BR"))
        java.io.File(dir, "illustrated.epub").writeBytes(ManuscriptExport.epub(illustrated, CompileOptions(titlePage = false), id = "0a1b2c3d-1111-2222-3333-444455556666", modified = "2026-12-19T12:00:00Z", images = pictures))
    }
}
