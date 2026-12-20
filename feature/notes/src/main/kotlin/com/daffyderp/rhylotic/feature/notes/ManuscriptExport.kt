package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.model.scan

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** The formats a manuscript compiles to. */
enum class CompileFormat(val label: String, val mime: String, val extension: String) {
    Pdf("PDF", "application/pdf", "pdf"),
    Epub("EPUB", "application/epub+zip", "epub"),
    Docx("Word", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
}

/** A manuscript ready to compile: chapters in order, each a run of scenes (notes) in order. */
data class Manuscript(val title: String, val author: String, val chapters: List<ManuscriptChapter>)
data class ManuscriptChapter(val title: String, val scenes: List<ManuscriptScene>)
data class ManuscriptScene(val title: String, val body: String)

/**
 * A picture as EPUB and Word carry it: the file's bytes, its type (PNG, JPEG or GIF, which every
 * reader and Word open) and its size in pixels (Word sets the picture's height from it).
 */
class ExportImage(val bytes: ByteArray, val mime: String, val width: Int, val height: Int) {
    val extension: String get() = when (mime) { "image/png" -> "png"; "image/gif" -> "gif"; else -> "jpeg" }

    /** The picture inlined for a printed page (the PDF is laid out from HTML with no files beside it). */
    fun dataUri(): String = "data:$mime;base64," + java.util.Base64.getEncoder().encodeToString(bytes)

    companion object {
        /** PNG, JPEG or GIF bytes with their type and size read from the file's header; null for anything else. */
        fun sniff(bytes: ByteArray): ExportImage? {
            fun u(i: Int) = bytes[i].toInt() and 0xFF
            fun be(i: Int) = (u(i) shl 8) or u(i + 1)
            if (bytes.size >= 24 && u(0) == 0x89 && u(1) == 0x50 && u(2) == 0x4E && u(3) == 0x47) {
                val w = (be(16) shl 16) or be(18); val h = (be(20) shl 16) or be(22)
                return if (w > 0 && h > 0) ExportImage(bytes, "image/png", w, h) else null
            }
            if (bytes.size >= 10 && u(0) == 'G'.code && u(1) == 'I'.code && u(2) == 'F'.code) {
                val w = u(6) or (u(7) shl 8); val h = u(8) or (u(9) shl 8)
                return if (w > 0 && h > 0) ExportImage(bytes, "image/gif", w, h) else null
            }
            if (bytes.size >= 4 && u(0) == 0xFF && u(1) == 0xD8) {
                var i = 2
                while (i + 3 < bytes.size) {
                    if (u(i) != 0xFF) { i++; continue }
                    val m = u(i + 1)
                    when {
                        m == 0xFF -> i++ // fill byte
                        m == 0xD8 || m == 0x01 || m in 0xD0..0xD7 -> i += 2 // no length
                        m in 0xC0..0xCF && m != 0xC4 && m != 0xC8 && m != 0xCC -> {
                            if (i + 8 >= bytes.size) return null
                            val h = be(i + 5); val w = be(i + 7)
                            return if (w > 0 && h > 0) ExportImage(bytes, "image/jpeg", w, h) else null
                        }
                        else -> i += 2 + be(i + 2)
                    }
                }
            }
            return null
        }
    }
}

/** How a manuscript compiles. */
data class CompileOptions(
    /** Scene titles printed as subheadings (a draft for editing) or left out (a reading copy). */
    val sceneTitles: Boolean = false,
    /** Set between scenes of a chapter; an asterism by default, as in most novels. */
    val sceneBreak: String = "⁂",
    /** A first page with the title and the author. */
    val titlePage: Boolean = true,
)

/**
 * Compiles a [Manuscript] three ways from the same Markdown parser the editor and Read use:
 * print-ready HTML (the system's print dialog turns it into a PDF), EPUB 3 and Word (.docx).
 * Front matter is left out; each chapter starts a new page; scenes are separated by
 * [CompileOptions.sceneBreak]; the first paragraph of a chapter or scene is set flush, the rest
 * indented, as books are.
 */
object ManuscriptExport {
    /**
     * The book's language as a BCP 47 tag for EPUB's `dc:language` and `xml:lang`, Word's proofing
     * language and the PDF's hyphenation: the app's language (the device's unless set per app).
     * English when the locale names none.
     */
    fun languageTag(locale: java.util.Locale?): String =
        locale?.stripExtensions()?.toLanguageTag()?.takeIf { it.isNotBlank() && it != "und" && Regex("[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8})*").matches(it) } ?: "en"

    /**
     * [s] with what XML 1.0 can't hold taken out: control characters other than tab, line feed
     * and carriage return (pasted text sometimes carries them), and U+FFFE / U+FFFF. A page with
     * one of them won't open at all in an e-reader or in Word.
     */
    fun xmlSafe(s: String): String {
        fun bad(c: Char) = (c < '\u0020' && c != '\t' && c != '\n' && c != '\r') || c == '\uFFFE' || c == '\uFFFF'
        if (s.none(::bad)) return s
        return s.filterNot(::bad)
    }

    // ---------- HTML (for PDF) ----------

    fun html(m: Manuscript, o: CompileOptions = CompileOptions(), language: String = "en", image: (String) -> String? = { null }): String {
        val out = StringBuilder()
        // The language lets the page hyphenate (the book's CSS asks for it) in the right language.
        out.append("<!doctype html><html lang=\"").append(NoteHtml.escape(language)).append("\"><head><meta charset=\"utf-8\"><title>").append(NoteHtml.escape(m.title)).append("</title><style>").append(BOOK_CSS).append("</style></head><body>")
        if (o.titlePage || m.chapters.isEmpty()) out.append(titlePageHtml(m))
        m.chapters.forEach { out.append(chapterHtml(it, o, image)) }
        return out.append("</body></html>").toString()
    }

    private fun titlePageHtml(m: Manuscript) =
        "<section class=\"titlepage\"><h1 class=\"booktitle\">${NoteHtml.escape(m.title)}</h1>" +
            (if (m.author.isNotBlank()) "<p class=\"author\">${NoteHtml.escape(m.author)}</p>" else "") + "</section>"

    /** One chapter as an HTML section (also the body of its EPUB page). */
    fun chapterHtml(c: ManuscriptChapter, o: CompileOptions, image: (String) -> String? = { null }): String {
        val out = StringBuilder("<section class=\"chapter\"><h2 class=\"chapter\">").append(NoteHtml.escape(c.title)).append("</h2>")
        c.scenes.forEachIndexed { i, scene ->
            if (i > 0) out.append("<p class=\"break\">").append(NoteHtml.escape(o.sceneBreak)).append("</p>")
            if (o.sceneTitles && scene.title.isNotBlank()) out.append("<h3 class=\"scene\">").append(NoteHtml.escape(scene.title)).append("</h3>")
            out.append(NoteHtml.bodyHtml(withoutFrontMatter(scene.body), image, headingShift = 2))
        }
        return out.append("</section>").toString()
    }

    // ---------- EPUB 3 ----------

    /**
     * An EPUB 3 book: `mimetype` first and stored (as readers require), the container, a package
     * document, a navigation document and one XHTML page per chapter. Pictures (`att:` images,
     * read through [images]) go in `OEBPS/images/`, each once however often it is used, listed in
     * the manifest and set as a figure with the caption as its alt text and under it; one that
     * can't be read leaves its caption in brackets.
     *
     * Every book is valid however it is set: with no chapters the title page is there even when
     * it is switched off (a spine and a contents list can't be empty), and the language is
     * [language] (see [languageTag]).
     */
    fun epub(m: Manuscript, o: CompileOptions = CompileOptions(), id: String, modified: String, language: String = "en", images: (String) -> ExportImage? = { null }): ByteArray {
        val files = linkedMapOf<String, String>()
        val pictures = Pictures(images, "images/pic")
        files["META-INF/container.xml"] = """<?xml version="1.0" encoding="UTF-8"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>"""
        val pages = buildList {
            if (o.titlePage || m.chapters.isEmpty()) add("title" to xhtml(m.title, titlePageHtml(m), language))
            m.chapters.forEachIndexed { i, c -> add("ch${i + 1}" to xhtml(c.title, chapterHtml(c, o, pictures::name), language)) }
        }
        pages.forEach { (name, body) -> files["OEBPS/$name.xhtml"] = body }
        files["OEBPS/book.css"] = BOOK_CSS
        val contents = m.chapters.mapIndexed { i, c -> "<li><a href=\"ch${i + 1}.xhtml\">${x(c.title.ifBlank { "Untitled" })}</a></li>" }
            .ifEmpty { listOf("<li><a href=\"title.xhtml\">${x(m.title.ifBlank { "Untitled" })}</a></li>") }
        files["OEBPS/nav.xhtml"] = xhtml("Contents", "<nav epub:type=\"toc\" id=\"toc\"><h1>Contents</h1><ol>" + contents.joinToString("") + "</ol></nav>", language)
        files["OEBPS/content.opf"] = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?><package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="bookid"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/">""")
            append("<dc:identifier id=\"bookid\">urn:uuid:${x(id)}</dc:identifier><dc:title>${x(m.title.ifBlank { "Untitled" })}</dc:title><dc:language>${x(language)}</dc:language>")
            if (m.author.isNotBlank()) append("<dc:creator>${x(m.author)}</dc:creator>")
            append("<meta property=\"dcterms:modified\">${x(modified)}</meta></metadata><manifest>")
            append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/><item id=\"css\" href=\"book.css\" media-type=\"text/css\"/>")
            pages.forEach { (name, _) -> append("<item id=\"$name\" href=\"$name.xhtml\" media-type=\"application/xhtml+xml\"/>") }
            pictures.all.forEachIndexed { i, (href, img) -> append("<item id=\"pic${i + 1}\" href=\"$href\" media-type=\"${img.mime}\"/>") }
            append("</manifest><spine>")
            pages.forEach { (name, _) -> append("<itemref idref=\"$name\"/>") }
            append("</spine></package>")
        }
        return zip(files, pictures.all.associate { (href, img) -> "OEBPS/$href" to img.bytes }, storedFirst = "mimetype" to "application/epub+zip")
    }

    /** The pictures a book uses, each read once and named in order of first use ("images/pic1.png"). */
    private class Pictures(private val read: (String) -> ExportImage?, private val prefix: String) {
        private val byId = linkedMapOf<String, Pair<String, ExportImage>?>()
        val all: List<Pair<String, ExportImage>> get() = byId.values.filterNotNull()

        /** The picture's file name in the book, or null when it can't be read. */
        fun name(id: String): String? {
            if (id !in byId) byId[id] = runCatching { read(id) }.getOrNull()?.let { img -> "$prefix${all.size + 1}.${img.extension}" to img }
            return byId[id]?.first
        }

        fun image(id: String): ExportImage? { name(id); return byId[id]?.second }

        /** 1 for the first picture used, 2 for the next… (0 when [id] can't be read). */
        fun number(id: String): Int { val n = name(id) ?: return 0; return all.indexOfFirst { it.first == n } + 1 }
    }

    private fun xhtml(title: String, body: String, language: String) =
        """<?xml version="1.0" encoding="UTF-8"?><!DOCTYPE html><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="${x(language)}" lang="${x(language)}"><head><meta charset="utf-8"/><title>${x(title.ifBlank { "Untitled" })}</title><link rel="stylesheet" type="text/css" href="book.css"/></head><body>${toXhtml(body)}</body></html>"""

    /** HTML void elements closed for XML (`<br>` → `<br/>`), so a page parses as XHTML. */
    internal fun toXhtml(html: String): String = html.replace(Regex("<(br|hr|img)(\\s[^>]*?)?\\s*/?>")) { "<${it.groupValues[1]}${it.groupValues[2]}/>" }

    // ---------- Word (.docx) ----------

    /**
     * A Word document: title page, chapters on new pages (Heading 1), scenes split by the break.
     * Pictures (`att:` images, read through [images]) go in `word/media`, each once, as inline
     * drawings the width of the text block (or the share of it the image line asks for, `|60`),
     * with the caption as their description and as an italic paragraph under them; one that can't
     * be read leaves its caption in brackets. Word proofs it in [language].
     */
    fun docx(m: Manuscript, o: CompileOptions = CompileOptions(), language: String = "en", images: (String) -> ExportImage? = { null }): ByteArray {
        val body = StringBuilder()
        val pictures = Pictures(images, "media/image")
        var drawings = 0
        if (o.titlePage || m.chapters.isEmpty()) {
            body.append(para("Title", m.title))
            if (m.author.isNotBlank()) body.append(para("Subtitle", m.author))
        }
        m.chapters.forEachIndexed { ci, c ->
            body.append(para("Heading1", c.title, pageBreakBefore = o.titlePage || ci > 0))
            c.scenes.forEachIndexed { si, scene ->
                if (si > 0) body.append(para("SceneBreak", o.sceneBreak))
                if (o.sceneTitles && scene.title.isNotBlank()) body.append(para("Heading2", scene.title))
                var first = true
                for (b in parseBlocks(withoutFrontMatter(scene.body))) {
                    val att = (b as? MdBlock.Image)?.target?.takeIf { it.startsWith("att:") }?.removePrefix("att:")
                    val img = att?.let(pictures::image)
                    if (img != null) {
                        val (caption, width) = com.daffyderp.rhylotic.core.model.ImageMarkup.splitAlt((b as MdBlock.Image).alt)
                        drawings++
                        body.append(drawingXml(img, "rIdImg${pictures.number(att)}", drawings, caption, width))
                        if (caption.isNotBlank()) body.append(para("Caption", run(caption, italic = true)))
                    } else body.append(blockXml(b, first))
                    first = b is MdBlock.Heading || b is MdBlock.Rule
                }
            }
        }
        val media = pictures.all
        val imageTypes = media.map { it.second }.distinctBy { it.extension }.joinToString("") { "<Default Extension=\"${it.extension}\" ContentType=\"${it.mime}\"/>" }
        val imageRels = media.mapIndexed { i, (name, _) -> "<Relationship Id=\"rIdImg${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"$name\"/>" }.joinToString("")
        val files = linkedMapOf(
            "[Content_Types].xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>$imageTypes<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/></Types>""",
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""",
            "word/_rels/document.xml.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>$imageRels</Relationships>""",
            "word/styles.xml" to docxStyles(language),
            "word/document.xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="$NS_R" xmlns:wp="$NS_WP" xmlns:a="$NS_A" xmlns:pic="$NS_PIC"><w:body>$body<w:sectPr><w:pgSz w:w="$PAGE_W" w:h="$PAGE_H"/><w:pgMar w:top="$MARGIN" w:right="$MARGIN" w:bottom="$MARGIN" w:left="$MARGIN" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body></w:document>""",
        )
        return zip(files, media.associate { (name, img) -> "word/$name" to img.bytes })
    }

    /**
     * A picture as its own centred paragraph: an inline drawing as wide as the text block times
     * [widthPercent] (full width without one), as tall as its proportions make it, but never
     * taller than the text block.
     */
    private fun drawingXml(img: ExportImage, rel: String, n: Int, caption: String, widthPercent: Int?): String {
        val textW = (PAGE_W - 2 * MARGIN).toLong() * EMU_PER_TWIP
        val textH = (PAGE_H - 2 * MARGIN).toLong() * EMU_PER_TWIP
        var cx = textW * (widthPercent ?: 100) / 100
        var cy = cx * img.height / img.width
        if (cy > textH) { cx = cx * textH / cy; cy = textH }
        val d = x(caption)
        return "<w:p><w:pPr><w:pStyle w:val=\"Figure\"/></w:pPr><w:r><w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\"><wp:extent cx=\"$cx\" cy=\"$cy\"/>" +
            "<wp:docPr id=\"$n\" name=\"Picture $n\" descr=\"$d\"/><wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect=\"1\"/></wp:cNvGraphicFramePr>" +
            "<a:graphic><a:graphicData uri=\"$NS_PIC\"><pic:pic><pic:nvPicPr><pic:cNvPr id=\"$n\" name=\"Picture $n\" descr=\"$d\"/><pic:cNvPicPr/></pic:nvPicPr>" +
            "<pic:blipFill><a:blip r:embed=\"$rel\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>" +
            "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$cx\" cy=\"$cy\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"
    }

    // A4 with inch margins, in twips; Word's drawings are measured in EMUs (635 to a twip).
    private const val PAGE_W = 11906
    private const val PAGE_H = 16838
    private const val MARGIN = 1440
    private const val EMU_PER_TWIP = 635L
    private const val NS_R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    private const val NS_WP = "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
    private const val NS_A = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private const val NS_PIC = "http://schemas.openxmlformats.org/drawingml/2006/picture"

    private fun blockXml(b: MdBlock, first: Boolean): String = when (b) {
        is MdBlock.Heading -> para(if (b.level <= 1) "Heading2" else "Heading3", runs(b.text))
        is MdBlock.Paragraph -> para(if (first) "FirstParagraph" else "BodyText", runs(b.text))
        is MdBlock.ListItem -> para("ListParagraph", run(listPrefix(b)) + runs(b.text), indentTwips = 360 * (b.depth + 1))
        is MdBlock.Quote -> b.text.split("\n\n").joinToString("") { para("Quote", runs(it)) }
        is MdBlock.Callout -> para("Quote", run(b.title, bold = true) + (if (b.text.isNotBlank()) run(" ") + runs(b.text) else ""))
        is MdBlock.Code -> b.text.lines().joinToString("") { para("Code", run(it)) }
        is MdBlock.Math -> para("Code", run(MathText.typeset(b.source)?.text ?: b.source))
        is MdBlock.Table -> table(b.rows)
        is MdBlock.Footnotes -> para("Heading3", "Notes".let(::run)) + b.notes.joinToString("") { (n, _, t) -> para("FootnoteText", run("$n. ") + runs(t)) }
        is MdBlock.Embed -> para("BodyText", run("↳ " + b.title + (b.heading?.let { " › $it" } ?: ""), italic = true))
        is MdBlock.Image -> para("Caption", run("[" + com.daffyderp.rhylotic.core.model.ImageMarkup.splitAlt(b.alt).first.ifBlank { "Picture" } + "]", italic = true))
        MdBlock.Rule -> para("SceneBreak", run("⁂"))
    }

    private fun listPrefix(b: MdBlock.ListItem) = when (b.checked) { true -> "☑ "; false -> "☐ "; null -> if (b.marker.first().isDigit()) "${b.marker} " else "• " }

    private fun table(rows: List<List<String>>): String = buildString {
        append("<w:tbl><w:tblPr><w:tblStyle w:val=\"TableGrid\"/><w:tblW w:w=\"0\" w:type=\"auto\"/></w:tblPr>")
        rows.forEachIndexed { i, row ->
            append("<w:tr>")
            row.forEach { cell -> append("<w:tc><w:tcPr><w:tcW w:w=\"0\" w:type=\"auto\"/></w:tcPr>").append(para("TableText", if (i == 0) run(cell, bold = true) else runs(cell))).append("</w:tc>") }
            append("</w:tr>")
        }
        append("</w:tbl>")
    }

    /** A paragraph in [style] holding [content] (runs), or plain text when it holds no `<w:r>`. */
    private fun para(style: String, content: String, pageBreakBefore: Boolean = false, indentTwips: Int = 0): String {
        val runsXml = if (content.startsWith("<w:r>")) content else run(content)
        return "<w:p><w:pPr><w:pStyle w:val=\"$style\"/>" + (if (pageBreakBefore) "<w:pageBreakBefore/>" else "") +
            (if (indentTwips > 0) "<w:ind w:left=\"$indentTwips\"/>" else "") + "</w:pPr>$runsXml</w:p>"
    }

    private fun run(text: String, bold: Boolean = false, italic: Boolean = false, mono: Boolean = false, strike: Boolean = false, highlight: Boolean = false, superscript: Boolean = false): String {
        if (text.isEmpty()) return ""
        val pr = buildString {
            if (bold) append("<w:b/>"); if (italic) append("<w:i/>"); if (strike) append("<w:strike/>")
            if (mono) append("<w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\"/>")
            if (highlight) append("<w:highlight w:val=\"yellow\"/>"); if (superscript) append("<w:vertAlign w:val=\"superscript\"/>")
        }
        return "<w:r>" + (if (pr.isNotEmpty()) "<w:rPr>$pr</w:rPr>" else "") + "<w:t xml:space=\"preserve\">${x(text)}</w:t></w:r>"
    }

    /** Inline Markdown as Word runs, read from the same inline HTML the reading view's printout uses. */
    internal fun runs(markdown: String): String {
        val html = NoteHtml.inline(markdown)
        val out = StringBuilder()
        var b = 0; var i = 0; var c = 0; var s = 0; var h = 0; var sup = 0
        var last = 0
        for (t in Regex("<(/?)(strong|em|code|s|mark|sup|span|a)\\b[^>]*>").scan(html)) {
            out.append(run(unescape(html.substring(last, t.range.first)), b > 0, i > 0, c > 0, s > 0, h > 0, sup > 0))
            val d = if (t.groupValues[1] == "/") -1 else 1
            when (t.groupValues[2]) { "strong" -> b += d; "em" -> i += d; "code" -> c += d; "s" -> s += d; "mark" -> h += d; "sup" -> sup += d }
            last = t.range.last + 1
        }
        out.append(run(unescape(html.substring(last)), b > 0, i > 0, c > 0, s > 0, h > 0, sup > 0))
        return out.toString()
    }

    private fun unescape(s: String) = s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")

    // ---------- shared ----------

    /** The text without a leading `---` front-matter block. */
    internal fun withoutFrontMatter(body: String): String {
        if (!body.startsWith("---\n")) return body
        val end = body.indexOf("\n---", 4).takeIf { it >= 0 } ?: return body
        return body.substring((body.indexOf('\n', end + 1).takeIf { it >= 0 } ?: body.length)).trimStart('\n')
    }

    private fun x(s: String) = NoteHtml.escape(s).replace("'", "&apos;")

    private fun zip(files: Map<String, String>, binary: Map<String, ByteArray> = emptyMap(), storedFirst: Pair<String, String>? = null): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { z ->
            storedFirst?.let { (name, text) ->
                val data = text.toByteArray(Charsets.US_ASCII)
                val e = ZipEntry(name).apply { method = ZipEntry.STORED; size = data.size.toLong(); compressedSize = data.size.toLong(); crc = CRC32().apply { update(data) }.value }
                z.putNextEntry(e); z.write(data); z.closeEntry()
            }
            // Every text part is XML (or CSS): nothing XML can't hold goes in (see xmlSafe).
            for ((name, text) in files) { z.putNextEntry(ZipEntry(name)); z.write(xmlSafe(text).toByteArray(Charsets.UTF_8)); z.closeEntry() }
            for ((name, data) in binary) { z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry() }
        }
        return bytes.toByteArray()
    }

    /** A book page: serif, justified with hyphens, flush first paragraphs, indents after, chapters on new pages. */
    private const val BOOK_CSS = """
body{font-family:Georgia,'Times New Roman',serif;font-size:12pt;line-height:1.5;color:#1a1a1a;margin:0}
section.titlepage{text-align:center;padding-top:30%;page-break-after:always}
h1.booktitle{font-size:28pt;font-weight:normal;margin:0 0 1em}
p.author{font-size:14pt;font-style:italic}
section.chapter{page-break-before:always}
h2.chapter{font-size:20pt;font-weight:normal;text-align:center;margin:3em 0 2em}
h3,h4,h5,h6{font-weight:normal;font-style:italic;margin:1.5em 0 .5em}
p{margin:0;text-indent:1.5em;text-align:justify;hyphens:auto}
h2+p,h3+p,h4+p,p.break+p,p.break+h3+p,blockquote+p{text-indent:0}
p.break{text-align:center;text-indent:0;margin:1em 0;letter-spacing:.5em}
blockquote{margin:1em 2em;font-style:italic}
pre{font-family:'Courier New',monospace;font-size:10pt;white-space:pre-wrap}
table{border-collapse:collapse;margin:1em 0}td,th{border-bottom:1px solid #999;padding:.2em .6em;text-align:left}
sup.fn{font-size:.7em}mark{background:#fff3a0}ol.notes{font-size:10pt}hr.fn{width:30%;margin:2em 0 .5em 0}
figure{margin:1.5em 0;text-align:center;page-break-inside:avoid}figure img{max-width:100%}
figcaption{font-style:italic;font-size:10pt;margin-top:.4em}p.missing{font-style:italic;text-align:center;text-indent:0;margin:1em 0}
"""

    private fun docxStyles(language: String) = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""" +
        """<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Georgia" w:hAnsi="Georgia"/><w:sz w:val="24"/><w:lang w:val="${x(language)}"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="0" w:line="360" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>""" +
        style("Normal", "Normal", "") +
        style("BodyText", "Body Text", "<w:ind w:firstLine=\"425\"/><w:jc w:val=\"both\"/>") +
        style("FirstParagraph", "First Paragraph", "<w:jc w:val=\"both\"/>") +
        style("Title", "Title", "<w:jc w:val=\"center\"/><w:spacing w:before=\"4000\" w:after=\"480\"/>", "<w:sz w:val=\"56\"/>") +
        style("Subtitle", "Subtitle", "<w:jc w:val=\"center\"/>", "<w:i/><w:sz w:val=\"28\"/>") +
        style("Heading1", "heading 1", "<w:keepNext/><w:jc w:val=\"center\"/><w:spacing w:before=\"1440\" w:after=\"720\"/><w:outlineLvl w:val=\"0\"/>", "<w:sz w:val=\"40\"/>") +
        style("Heading2", "heading 2", "<w:keepNext/><w:spacing w:before=\"360\" w:after=\"120\"/><w:outlineLvl w:val=\"1\"/>", "<w:i/><w:sz w:val=\"28\"/>") +
        style("Heading3", "heading 3", "<w:keepNext/><w:spacing w:before=\"240\" w:after=\"60\"/><w:outlineLvl w:val=\"2\"/>", "<w:i/>") +
        style("SceneBreak", "Scene Break", "<w:jc w:val=\"center\"/><w:spacing w:before=\"240\" w:after=\"240\"/>") +
        style("Quote", "Quote", "<w:ind w:left=\"720\" w:right=\"720\"/><w:spacing w:before=\"120\" w:after=\"120\"/>", "<w:i/>") +
        style("ListParagraph", "List Paragraph", "") +
        style("Code", "Code", "", "<w:rFonts w:ascii=\"Courier New\" w:hAnsi=\"Courier New\"/><w:sz w:val=\"20\"/>") +
        style("Caption", "Caption", "<w:jc w:val=\"center\"/><w:spacing w:after=\"240\"/>", "<w:i/>") +
        style("Figure", "Figure", "<w:keepNext/><w:jc w:val=\"center\"/><w:spacing w:before=\"240\" w:after=\"120\"/>") +
        style("FootnoteText", "Footnote Text", "", "<w:sz w:val=\"20\"/>") +
        style("TableText", "Table Text", "") +
        """<w:style w:type="table" w:styleId="TableGrid"><w:name w:val="Table Grid"/><w:tblPr><w:tblBorders><w:bottom w:val="single" w:sz="4" w:space="0" w:color="999999"/><w:insideH w:val="single" w:sz="4" w:space="0" w:color="999999"/></w:tblBorders></w:tblPr></w:style>""" +
        "</w:styles>"

    private fun style(id: String, name: String, pPr: String, rPr: String = "") =
        "<w:style w:type=\"paragraph\" w:styleId=\"$id\"><w:name w:val=\"$name\"/>" + (if (id != "Normal") "<w:basedOn w:val=\"Normal\"/>" else "") +
            (if (pPr.isNotEmpty()) "<w:pPr>$pPr</w:pPr>" else "") + (if (rPr.isNotEmpty()) "<w:rPr>$rPr</w:rPr>" else "") + "</w:style>"
}


/**
 * The manuscript a binder shows, as compile input: chapters and scenes in order, research left
 * out, and locked scenes left out (their text is sealed; the compile sheet says so first). A
 * chapter that is one locked note goes with it; a chapter folder stays, with the scenes it can show.
 */
fun com.daffyderp.rhylotic.core.data.ManuscriptState.toManuscript(): Manuscript = Manuscript(
    folder.name, plan.author,
    planned.chapters.filter { it.isFolder || it.scenes.none { n -> n.locked } }
        .map { c -> ManuscriptChapter(c.title, c.scenes.filterNot { it.locked }.map { n -> ManuscriptScene(n.title, bodies[n.id].orEmpty()) }) },
)

/**
 * The compiled book laid out for the print dialog (PDF): pictures go through [exportImage], as in
 * EPUB and Word, so a full-size photo is set at most [EXPORT_MAX_PX] on its long edge (and keeps
 * its transparency as a PNG) instead of being inlined whole. [file] finds an attachment's file.
 */
internal fun printableBook(m: Manuscript, o: CompileOptions, language: String, file: (String) -> java.io.File?): String =
    ManuscriptExport.html(m, o, language) { id -> exportImage(file(id))?.dataUri() }

/**
 * A note's picture for EPUB and Word, read off the main thread: the file as it is when it is a
 * PNG, JPEG or GIF of a sensible size (at most 2400 px a side, 4 MB), else decoded and written
 * again at most [EXPORT_MAX_PX] on its long edge (PNG when it has transparency, JPEG otherwise),
 * so a WebP or HEIC photo still opens in every reader and in Word. Null when it can't be read.
 */
internal fun exportImage(file: java.io.File?): ExportImage? {
    if (file == null || !file.isFile) return null
    if (file.length() <= 4_000_000) ExportImage.sniff(file.readBytes())?.let { if (maxOf(it.width, it.height) <= 2400) return it }
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= EXPORT_MAX_PX) sample *= 2
    val decoded = android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val long = maxOf(decoded.width, decoded.height)
    val bmp = if (long > EXPORT_MAX_PX) android.graphics.Bitmap.createScaledBitmap(decoded, decoded.width * EXPORT_MAX_PX / long, decoded.height * EXPORT_MAX_PX / long, true) else decoded
    val out = ByteArrayOutputStream()
    bmp.compress(if (bmp.hasAlpha()) android.graphics.Bitmap.CompressFormat.PNG else android.graphics.Bitmap.CompressFormat.JPEG, 88, out)
    if (bmp !== decoded) bmp.recycle()
    decoded.recycle()
    return ExportImage.sniff(out.toByteArray())
}

/** The long edge a re-encoded export picture gets: sharp across an A4 page, not a full-size photo. */
internal const val EXPORT_MAX_PX = 1800
