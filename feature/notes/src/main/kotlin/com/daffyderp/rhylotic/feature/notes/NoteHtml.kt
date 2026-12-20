package com.daffyderp.rhylotic.feature.notes

import com.daffyderp.rhylotic.core.model.scan

/**
 * A note as a printable HTML page, from the same block parser the editor uses, so a printout
 * or PDF shows what the note shows. Pictures come in through [image] as data URIs.
 */
object NoteHtml {
    fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun inline(text: String, footnotes: Map<String, Int> = emptyMap()): String {
        val sb = StringBuilder()
        var last = 0
        for (m in inlineRe.scan(text)) {
            sb.append(escape(text.substring(last, m.range.first)))
            val g = m.groupValues
            sb.append(when {
                g[1].isNotEmpty() -> "<span class=\"wiki\">${escape(g[2].ifEmpty { g[1] })}</span>"
                g[4].isNotEmpty() -> if (g[4].startsWith("att:")) escape(g[3].ifEmpty { "Attachment" }) else "<a href=\"${escape(g[4])}\">${escape(g[3].ifEmpty { g[4] })}</a>"
                g[5].isNotEmpty() || g[6].isNotEmpty() -> "<strong>${escape(g[5] + g[6])}</strong>"
                g[7].isNotEmpty() || g[8].isNotEmpty() -> "<em>${escape(g[7] + g[8])}</em>"
                g[9].isNotEmpty() -> "<code>${escape(g[9])}</code>"
                g[10].isNotEmpty() -> "<s>${escape(g[10])}</s>"
                g[11].isNotEmpty() -> "<mark>${escape(g[11])}</mark>"
                g[12].isNotEmpty() -> "<sup class=\"fn\">${footnotes[g[12]] ?: escape(g[12])}</sup>"
                g[13].isNotEmpty() -> "<u>${escape(g[13])}</u>"
                else -> "<mark${if (g[14].isNotEmpty()) " class=\"${escape(g[14].lowercase())}\"" else ""}>${escape(g[15])}</mark>"
            })
            last = m.range.last + 1
        }
        return sb.append(escape(text.substring(last))).toString()
    }

    fun render(title: String, body: String, image: (String) -> String? = { null }): String {
        val out = StringBuilder()
        out.append("<!doctype html><html><head><meta charset=\"utf-8\"><title>").append(escape(title.ifBlank { "Untitled" })).append("</title><style>").append(CSS).append("</style></head><body>")
        out.append("<h1 class=\"title\">").append(escape(title.ifBlank { "Untitled" })).append("</h1>")
        out.append(bodyHtml(body, image))
        return out.append("</body></html>").toString()
    }

    /**
     * A note's text as HTML blocks (no page, no title), for [render] and for compiled manuscripts.
     * [headingShift] moves headings down (a chapter's `#` becomes `<h3>` under the chapter's `<h2>`).
     */
    fun bodyHtml(body: String, image: (String) -> String? = { null }, headingShift: Int = 1): String {
        val out = StringBuilder()
        var list: String? = null
        fun closeList() { list?.let { out.append("</$it>") }; list = null }
        val notes = footnoteNumbers(body)
        fun inline(t: String) = inline(t, notes)
        for (b in parseBlocks(body)) {
            if (b !is MdBlock.ListItem) closeList()
            when (b) {
                is MdBlock.Heading -> (b.level + headingShift).coerceAtMost(6).let { h -> out.append("<h$h>").append(inline(b.text)).append("</h$h>") }
                is MdBlock.Paragraph -> out.append("<p>").append(inline(b.text)).append("</p>")
                is MdBlock.ListItem -> {
                    val tag = if (b.checked == null && b.marker.first().isDigit()) "ol" else "ul"
                    if (list != tag) { closeList(); out.append(if (b.checked != null) "<ul class=\"tasks\">" else "<$tag>"); list = tag }
                    val box = when (b.checked) { true -> "<span class=\"box\">☑</span> "; false -> "<span class=\"box\">☐</span> "; null -> "" }
                    out.append("<li style=\"margin-left:${b.depth * 18}px\"${if (b.checked == true) " class=\"done\"" else ""}>").append(box).append(inline(b.text)).append("</li>")
                }
                is MdBlock.Quote -> out.append("<blockquote>").append(inline(b.text).replace("\n\n", "<br><br>")).append("</blockquote>")
                is MdBlock.Callout -> out.append("<aside class=\"callout ${b.kind.name.lowercase()}\"><strong>").append(inline(b.title)).append("</strong>")
                    .append(if (b.text.isNotEmpty()) "<p>${inline(b.text)}</p>" else "").append("</aside>")
                is MdBlock.Code -> out.append("<pre>").append(escape(b.text)).append("</pre>")
                // Maths as Read sets it (one line, in the text face), or its source where Read can't set it.
                is MdBlock.Math -> MathText.typeset(b.source)?.let { out.append("<p class=\"math\">").append(escape(it.text)).append("</p>") }
                    ?: out.append("<pre class=\"math\">").append(escape(b.source)).append("</pre>")
                is MdBlock.Table -> {
                    out.append("<table>")
                    b.rows.forEachIndexed { i, row ->
                        val c = if (i == 0) "th" else "td"
                        out.append("<tr>").append(row.joinToString("") { "<$c>${inline(it)}</$c>" }).append("</tr>")
                    }
                    out.append("</table>")
                }
                is MdBlock.Footnotes -> {
                    out.append("<hr class=\"fn\"><ol class=\"notes\">")
                    b.notes.forEach { (n, _, text) -> out.append("<li value=\"$n\">").append(inline(text)).append("</li>") }
                    out.append("</ol>")
                }
                is MdBlock.Embed -> out.append("<p class=\"embed\">↳ ").append(escape(b.title)).append(b.heading?.let { " › " + escape(it) } ?: "").append("</p>")
                is MdBlock.Image -> {
                    val src = if (b.target.startsWith("att:")) image(b.target.removePrefix("att:")) else null
                    // `![Caption|60](att:id)`: the caption is the alt text (and set under the picture), 60 its width in percent.
                    val (caption, width) = com.daffyderp.rhylotic.core.model.ImageMarkup.splitAlt(b.alt)
                    if (src != null) out.append("<figure><img src=\"").append(src).append("\" alt=\"").append(escape(caption)).append("\"")
                        .append(width?.let { " style=\"width:$it%\"" } ?: "").append(">")
                        .append(if (caption.isNotBlank()) "<figcaption>${escape(caption)}</figcaption>" else "").append("</figure>")
                    else out.append("<p class=\"missing\">[").append(escape(caption.ifBlank { "Picture" })).append("]</p>")
                }
                MdBlock.Rule -> out.append("<hr>")
            }
        }
        closeList()
        return out.toString()
    }

    /** Paper-like and plain: serif text, moss accents, nothing that wastes ink. */
    private const val CSS = """
        @page { margin: 18mm 16mm; }
        mark { background: #f6e8a6; } mark.green { background: #d9eacb; } mark.blue { background: #d5e4f4; } mark.pink { background: #f5d7e0; } mark.purple { background: #e4d9f2; } sup.fn { font-size: 0.7em; color: #7b2c30; }
        hr.fn { width: 28%; margin: 18pt 0 6pt; border: 0; border-top: 0.6pt solid #b9b2a6; } ol.notes { font-size: 10pt; color: #4a4741; padding-left: 18pt; }
        body { font-family: 'Noto Serif', Georgia, serif; font-size: 11.5pt; line-height: 1.5; color: #1d1f1c; }
        h1.title { font-size: 22pt; margin: 0 0 12pt; } h2 { font-size: 16pt; } h3 { font-size: 13.5pt; } h4, h5, h6, h7 { font-size: 12pt; }
        h2, h3, h4 { margin: 14pt 0 6pt; page-break-after: avoid; }
        p { margin: 0 0 8pt; } a { color: #2f4a3a; } .wiki { color: #2f4a3a; border-bottom: 1px dotted #2f4a3a; }
        ul, ol { margin: 0 0 8pt; padding-left: 18pt; } ul.tasks { list-style: none; padding-left: 0; } li.done { color: #6b6f68; text-decoration: line-through; }
        blockquote { margin: 0 0 8pt; padding-left: 10pt; border-left: 3px solid #b5523b; font-style: italic; color: #3c3f3a; }
        aside.callout { margin: 0 0 10pt; padding: 8pt 10pt; border-radius: 6pt; background: #eef1ea; } aside.tip { background: #e5efe3; } aside.warning { background: #f5ecd9; } aside.danger { background: #f6e1dc; }
        aside.callout p { margin: 4pt 0 0; }
        pre, code { font-family: 'Noto Sans Mono', monospace; font-size: 10pt; } pre { background: #f2f0ea; padding: 8pt; white-space: pre-wrap; }
        table { border-collapse: collapse; margin: 0 0 10pt; } th, td { border: 1px solid #c9c6bd; padding: 4pt 8pt; text-align: left; } th { background: #f2f0ea; }
        figure { margin: 0 0 10pt; text-align: center; } figcaption { font-style: italic; font-size: 10pt; color: #4a4741; margin-top: 4pt; } img { max-width: 100%; page-break-inside: avoid; } .missing, .embed { color: #6b6f68; } hr { border: 0; border-top: 1px solid #c9c6bd; }
    """
}
