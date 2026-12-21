package com.daffyderp.rhylotic.feature.notes

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.daffyderp.rhylotic.core.designsystem.Rhy
import com.daffyderp.rhylotic.core.designsystem.RhyPalette
import com.daffyderp.rhylotic.core.designsystem.RhySheet
import com.daffyderp.rhylotic.core.designsystem.icons.RhyIcons
import com.daffyderp.rhylotic.core.designsystem.palette
import com.daffyderp.rhylotic.core.model.PlainText
import com.daffyderp.rhylotic.core.model.scan
import java.io.File

/** The ways a note can leave the app through the share sheet. */
enum class ShareFormat(val label: String, val detail: String) {
    TEXT("Text", "The words, for a message or an email"),
    MARKDOWN("Markdown file", "A .md file, with its marks"),
    PDF("PDF", "Pages, as printed, to send"),
    IMAGE("Picture", "The note as one image"),
    /** Not a share: Android's print dialog, with Save as PDF to keep the pages on the phone or in Drive. */
    PRINT("Print or save as PDF", "To a printer, or a PDF kept on the phone"),
}

/**
 * A note's More options → Share…: a sheet of the four ways, each said with what it gives, and Print
 * or save as PDF last. Picking a way closes the sheet and hands the note to Android's share sheet;
 * the last opens Android's print dialog (a printer, or Save as PDF).
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ShareNoteSheet(onPick: (ShareFormat) -> Unit, onDismiss: () -> Unit) {
    val s = Rhy.spacing
    val p = Rhy.palette
    RhySheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = s.xl).testTag("share-sheet")) {
            Text("Share the note", style = MaterialTheme.typography.headlineSmall, color = p.ink, modifier = Modifier.padding(horizontal = s.gutter).padding(bottom = s.sm).semantics { heading() })
            ShareFormat.entries.forEach { f ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClickLabel = if (f == ShareFormat.PRINT) f.label else "Share as ${f.label}") { onPick(f) }.padding(horizontal = s.gutter, vertical = s.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        when (f) { ShareFormat.TEXT -> RhyIcons.Quote; ShareFormat.MARKDOWN -> RhyIcons.Note; ShareFormat.PDF -> RhyIcons.Book; ShareFormat.IMAGE -> RhyIcons.Image; ShareFormat.PRINT -> RhyIcons.Download },
                        contentDescription = null, tint = p.inkSoft, modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.size(s.md))
                    Column(Modifier.weight(1f)) {
                        Text(f.label, style = MaterialTheme.typography.titleMedium, color = p.ink)
                        Text(f.detail, style = Rhy.type.caption, color = p.inkSoft)
                    }
                }
            }
        }
    }
}

/**
 * Writing a note out for sharing: plain words, a Markdown file, PDF pages or one picture, in the
 * app's share cache (served by the FileProvider), then the share sheet. Locked notes are only
 * shared while open, by their reader's own choice.
 */
object NoteShare {
    /** [paper] lays out the PDF (always Paper, as printed); [screen] colours the picture as the note looks now. */
    suspend fun share(context: Context, title: String, body: String, format: ShareFormat, pictures: (String) -> File?, attachmentName: suspend (String) -> String?, screen: RhyPalette) {
        val name = MarkdownZip.safeName(title.ifBlank { "Untitled" })
        val dir = File(context.cacheDir, "exports/note").apply { deleteRecursively(); mkdirs() }
        when (format) {
            ShareFormat.TEXT -> ShareOut.text(context, PlainText.of(title, body), subject = title.ifBlank { "Untitled" }, chooserTitle = "Share the note")
            ShareFormat.MARKDOWN -> {
                val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { markdown(dir.resolve("$name.md"), body, attachmentName) }
                ShareOut.file(context, f, "text/markdown", subject = title.ifBlank { "Untitled" }, chooserTitle = "Share the note")
            }
            ShareFormat.PDF -> {
                val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { pdf(context, dir.resolve("$name.pdf"), title, body, pictures) }
                ShareOut.file(context, f, "application/pdf", subject = title.ifBlank { "Untitled" }, chooserTitle = "Share the note")
            }
            ShareFormat.IMAGE -> {
                val f = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { image(context, dir.resolve("$name.png"), title, body, pictures, Colors.of(screen)) }
                ShareOut.file(context, f, "image/png", subject = title.ifBlank { "Untitled" }, chooserTitle = "Share the note")
            }
            // Printing goes through the editor's own printer (NotePrinter), never through here.
            ShareFormat.PRINT -> Unit
        }
    }

    /** The note's Markdown as it is, with its pictures' and files' links naming the file instead of the app's own `att:` id. */
    suspend fun markdown(out: File, body: String, attachmentName: suspend (String) -> String?): File {
        var text = body
        for (id in Regex("""att:([\w.-]+)""").scan(body).map { it.groupValues[1] }.distinct().toList()) {
            val n = attachmentName(id) ?: continue
            text = text.replace("att:$id", n.replace(" ", "%20"))
        }
        out.writeText(text)
        return out
    }

    /** Ink, paper and accent as Android colours. */
    data class Colors(val page: Int, val ink: Int, val soft: Int, val accent: Int, val wash: Int) {
        companion object {
            fun of(p: RhyPalette) = Colors(p.page.toArgb(), p.ink.toArgb(), p.inkSoft.toArgb(), p.accent.toArgb(), p.giltWash.toArgb())
            val PAPER get() = of(com.daffyderp.rhylotic.core.model.ThemeChoice.LIGHT.palette(false))
        }
    }

    /** A4 at 72 points an inch, with book margins. */
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 60

    fun pdf(context: Context, out: File, title: String, body: String, pictures: (String) -> File?): File {
        val colors = Colors.PAPER
        val items = layOut(context, title, body, PAGE_W - 2 * MARGIN, scale = 1f, colors, pictures, maxPicture = PAGE_H - 2 * MARGIN)
        try {
            // Android's own PDF writer: real text, selectable and sharp at any size.
            val doc = PdfDocument()
            try {
                var page: PdfDocument.Page? = null
                var n = 0
                drawPages(items, colors, start = { page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++n).create()); page!!.canvas }, finish = { doc.finishPage(page) })
                out.outputStream().use { doc.writeTo(it) }
            } finally { doc.close() }
        } catch (e: IllegalStateException) {
            // Where the platform's writer isn't there (a stripped system), the same pages as pictures in a PDF.
            val pages = ArrayList<ByteArray>()
            var bmp: Bitmap? = null
            drawPages(items, colors,
                start = { bmp = Bitmap.createBitmap(PAGE_W * 2, PAGE_H * 2, Bitmap.Config.ARGB_8888); Canvas(bmp!!).apply { drawColor(android.graphics.Color.WHITE); scale(2f, 2f) } },
                finish = { val o = java.io.ByteArrayOutputStream(); bmp!!.compress(Bitmap.CompressFormat.JPEG, 90, o); bmp!!.recycle(); pages += o.toByteArray() })
            ImagePdf.write(out, pages, PAGE_W, PAGE_H, PAGE_W * 2, PAGE_H * 2)
        } finally {
            items.filterIsInstance<Item.Picture>().forEach { it.bitmap.recycle() }
        }
        return out
    }

    /** Lays [items] onto A4 pages: text split between pages at a line, pictures kept whole. */
    private fun drawPages(items: List<Item>, colors: Colors, start: () -> Canvas, finish: () -> Unit) {
        val width = PAGE_W - 2 * MARGIN
        var canvas = start()
        var y = MARGIN.toFloat()
        val bottom = (PAGE_H - MARGIN).toFloat()
        fun newPage() { finish(); canvas = start(); y = MARGIN.toFloat() }
        for (item in items) {
            if (y > MARGIN) y += item.spaceBefore
            when (item) {
                is Item.Text -> {
                    var from = 0
                    val l = item.layout
                    while (from < l.lineCount) {
                        val top = l.getLineTop(from).toFloat()
                        var to = from
                        while (to < l.lineCount && y + (l.getLineBottom(to) - top) <= bottom) to++
                        if (to == from) { if (y > MARGIN) { newPage(); continue } else to = from + 1 }
                        canvas.save(); canvas.translate(MARGIN + item.indent, y - top); canvas.clipRect(-item.indent, top, width.toFloat(), l.getLineBottom(to - 1).toFloat())
                        item.decorate(canvas, l, from, to)
                        l.draw(canvas); canvas.restore()
                        y += l.getLineBottom(to - 1) - top
                        from = to
                        if (from < l.lineCount) newPage()
                    }
                }
                is Item.Picture -> {
                    if (y + item.height > bottom && y > MARGIN) newPage()
                    canvas.drawBitmap(item.bitmap, null, android.graphics.RectF(MARGIN.toFloat(), y, MARGIN + item.width, y + item.height), Paint(Paint.FILTER_BITMAP_FLAG))
                    y += item.height
                }
                is Item.Rule -> {
                    if (y + 12 > bottom) newPage()
                    canvas.drawLine(MARGIN + width * 0.35f, y + 6, MARGIN + width * 0.65f, y + 6, Paint().apply { color = colors.soft; strokeWidth = 0.8f })
                    y += 12
                }
            }
        }
        finish()
    }

    /** One picture of the note: 1080 pixels wide, as tall as the note up to [MAX_IMAGE_H] (a longer note ends with a line saying so). */
    fun image(context: Context, out: File, title: String, body: String, pictures: (String) -> File?, colors: Colors): File {
        val w = 1080
        val margin = 84
        val width = w - 2 * margin
        val items = layOut(context, title, body, width, scale = 2.6f, colors, pictures, maxPicture = 1400)
        var height = margin.toFloat()
        for (i in items) height += i.spaceBefore + i.height
        height += margin
        val cut = height > MAX_IMAGE_H
        val h = if (cut) MAX_IMAGE_H else height.toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(colors.page)
        var y = margin.toFloat()
        val limit = (h - margin - if (cut) 120 else 0).toFloat()
        for (item in items) {
            if (y > margin) y += item.spaceBefore
            if (y + item.height > limit) { if (item is Item.Text) { c.save(); c.clipRect(0f, 0f, w.toFloat(), limit); c.translate(margin + item.indent, y); item.decorate(c, item.layout, 0, item.layout.lineCount); item.layout.draw(c); c.restore() }; break }
            when (item) {
                is Item.Text -> { c.save(); c.translate(margin + item.indent, y); item.decorate(c, item.layout, 0, item.layout.lineCount); item.layout.draw(c); c.restore() }
                is Item.Picture -> c.drawBitmap(item.bitmap, null, android.graphics.RectF(margin.toFloat(), y, margin + item.width, y + item.height), Paint(Paint.FILTER_BITMAP_FLAG))
                is Item.Rule -> c.drawLine(margin + width * 0.35f, y + 15, margin + width * 0.65f, y + 15, Paint().apply { color = colors.soft; strokeWidth = 2f })
            }
            y += item.height
        }
        if (cut) {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.soft; textSize = 30f; typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC) }
            c.drawText("… the rest is in Rhylotic", margin.toFloat(), (h - margin).toFloat(), p)
        }
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        items.filterIsInstance<Item.Picture>().forEach { it.bitmap.recycle() }
        return out
    }

    /** The tallest picture shared: about five phone screens, under 30 MB to draw. */
    const val MAX_IMAGE_H = 6400

    private sealed class Item(val spaceBefore: Float) {
        abstract val height: Float
        class Text(val layout: StaticLayout, space: Float, val indent: Float = 0f, val bar: Int? = null) : Item(space) {
            override val height get() = layout.height.toFloat()
            /** A quote's bar down its left side. */
            fun decorate(c: Canvas, l: StaticLayout, from: Int, to: Int) {
                val color = bar ?: return
                c.drawRect(-indent * 0.6f, l.getLineTop(from).toFloat(), -indent * 0.6f + 2.5f, l.getLineBottom(to - 1).toFloat(), Paint().apply { this.color = color })
            }
        }
        class Picture(val bitmap: Bitmap, val width: Float, override val height: Float, space: Float) : Item(space)
        class Rule(space: Float) : Item(space) { override val height get() = 12f }
    }

    private fun typeface(context: Context, bold: Boolean = false, italic: Boolean = false): Typeface {
        val base = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, if (italic) com.daffyderp.rhylotic.core.designsystem.R.font.literata_italic_variable else com.daffyderp.rhylotic.core.designsystem.R.font.literata_variable) }.getOrNull() ?: Typeface.SERIF
        return if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(base, if (bold) 650 else 400, italic) else Typeface.create(base, (if (bold) Typeface.BOLD else 0) or (if (italic) Typeface.ITALIC else 0))
    }

    private fun layout(text: CharSequence, paint: TextPaint, width: Int, spacing: Float = 1.35f): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, spacing).setIncludePad(false).build()

    /** The note as blocks laid out [width] wide; [scale] is pixels per point (1 for PDF). */
    private fun layOut(context: Context, title: String, body: String, width: Int, scale: Float, colors: Colors, pictures: (String) -> File?, maxPicture: Int): List<Item> {
        val serif = typeface(context)
        val bold = typeface(context, bold = true)
        val italic = typeface(context, italic = true)
        fun paint(size: Float, face: Typeface = serif, color: Int = colors.ink) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size * scale; typeface = face; this.color = color }
        val bodyPaint = paint(11f)
        val items = ArrayList<Item>()
        if (title.isNotBlank()) items += Item.Text(layout(title.trim(), paint(22f, bold), width, 1.15f), 0f)
        val text = body.replace("\r\n", "\n").replaceFirst(Regex("^---\\n[\\s\\S]*?\\n---\\n?"), "")
        val lines = text.split("\n")
        var i = 0
        val gap = 8f * scale
        val para = StringBuilder()
        fun flush() {
            if (para.isEmpty()) return
            items += Item.Text(layout(styled(para.toString().trimEnd(), colors, italic, bold), bodyPaint, width), gap)
            para.setLength(0)
        }
        val first = lines.indexOfFirst { it.isNotBlank() }
        while (i < lines.size) {
            val raw = lines[i].replace(Regex("\\s\\^[a-z0-9][a-z0-9-]{0,31}\\s*$"), "")
            val line = raw.trimEnd()
            when {
                Regex("^\\s*(```|~~~)").containsMatchIn(line) -> {
                    flush()
                    val code = StringBuilder()
                    i++
                    while (i < lines.size && !Regex("^\\s*(```|~~~)").containsMatchIn(lines[i])) { code.append(lines[i]).append('\n'); i++ }
                    items += Item.Text(layout(code.toString().trimEnd(), paint(9.5f, Typeface.MONOSPACE, colors.ink), width, 1.25f), gap)
                }
                line.isBlank() -> flush()
                Regex("^#{1,6}\\s+").containsMatchIn(line) -> {
                    flush()
                    val level = line.takeWhile { it == '#' }.length
                    val words = line.replace(Regex("^#{1,6}\\s+"), "")
                    // A first heading that repeats the title isn't set twice.
                    if (!(i == first && words.trim().equals(title.trim(), true))) items += Item.Text(layout(styled(words, colors, italic, bold), paint(when (level) { 1 -> 17f; 2 -> 14.5f; else -> 12.5f }, bold), width, 1.2f), gap * 1.8f)
                }
                Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$").matches(line) -> { flush(); items += Item.Rule(gap) }
                Regex("^\\s*!\\[[^\\]]*]\\(att:([\\w.-]+)[^)]*\\)\\s*$").matches(line) -> {
                    flush()
                    val id = Regex("att:([\\w.-]+)").find(line)!!.groupValues[1]
                    pictures(id)?.let { f -> com.daffyderp.rhylotic.feature.notes.editor.Pictures.decode(f, width) }?.let { b ->
                        var pw = minOf(width.toFloat(), b.width.toFloat())
                        var ph = pw * b.height / b.width
                        if (ph > maxPicture) { ph = maxPicture.toFloat(); pw = ph * b.width / b.height }
                        items += Item.Picture(b, pw, ph, gap)
                    }
                }
                Regex("^\\s*[-*+]\\s+(\\[[ xX]]\\s+)?").containsMatchIn(line) || Regex("^\\s*\\d+[.)]\\s+").containsMatchIn(line) -> {
                    flush()
                    val depth = line.takeWhile { it == ' ' || it == '\t' }.replace("\t", "  ").length / 2
                    val task = Regex("^\\s*[-*+]\\s+\\[([ xX])]\\s+").find(line)
                    val number = Regex("^\\s*(\\d+[.)])\\s+").find(line)
                    val mark = when { task != null -> if (task.groupValues[1] == " ") "☐\t" else "☑\t"; number != null -> number.groupValues[1] + "\t"; else -> "•\t" }
                    val words = line.replace(Regex("^\\s*([-*+]\\s+(\\[[ xX]]\\s+)?|\\d+[.)]\\s+)"), "").replace(Regex("""\s*\[[\w-]+::\s*[^\]\n]*]"""), "")
                    val sb = SpannableStringBuilder(mark).apply { setSpan(ForegroundColorSpan(colors.accent), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }.append(styled(words, colors, italic, bold))
                    if (task?.groupValues?.get(1)?.isNotBlank() == true) sb.setSpan(ForegroundColorSpan(colors.soft), mark.length, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    // The words start at one tab stop whatever the mark, and lines that wrap start there too.
                    val tab = (if (number != null) 20f else 15f) * scale
                    sb.setSpan(android.text.style.TabStopSpan.Standard(tab.toInt()), 0, sb.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
                    sb.setSpan(android.text.style.LeadingMarginSpan.Standard(0, tab.toInt()), 0, sb.length, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
                    val indent = (depth * 16f + 4f) * scale
                    items += Item.Text(layout(sb, bodyPaint, (width - indent).toInt()), if (items.lastOrNull() is Item.Text && lines.getOrNull(i - 1)?.isNotBlank() == true) gap / 3 else gap, indent)
                }
                Regex("^\\s*>").containsMatchIn(line) -> {
                    flush()
                    val q = StringBuilder()
                    while (i < lines.size && Regex("^\\s*>").containsMatchIn(lines[i])) { q.append(lines[i].replace(Regex("^\\s*>\\s?"), "")).append('\n'); i++ }
                    i--
                    val indent = 14f * scale
                    items += Item.Text(layout(styled(q.toString().trimEnd(), colors, italic, bold), paint(11f, italic, colors.soft), (width - indent).toInt()), gap, indent, bar = colors.accent)
                }
                else -> { if (para.isNotEmpty()) para.append('\n'); para.append(line) }
            }
            i++
        }
        flush()
        return items
    }

    private val INLINE = Regex("""!\[\[([^\]|#\n]+)[^\]\n]*]]|!\[([^\]\n]*)]\([^)\n]*\)|\[\[([^\]|\n]+?)(?:\|([^\]\n]+))?]]|\[([^\]\n]+)]\(([^)\s]+)\)|\*\*([^*\n]+)\*\*|__([^_\n]+)__|(?<![\w*])\*([^*\n]+)\*(?!\w)|(?<![\w_])_([^_\n]+)_(?!\w)|`([^`\n]+)`|~~([^~\n]+)~~|==([^=\n]+)==|\[\^([^\]\s]+)](?!:)""")

    /** One run of words with its marks as styles: bold, italic, code, struck, highlighted, and links in the accent. */
    private fun styled(text: String, colors: Colors, italic: Typeface, bold: Typeface): CharSequence {
        val out = SpannableStringBuilder()
        var last = 0
        fun add(s: String, vararg spans: Any) {
            val start = out.length
            out.append(s)
            spans.forEach { out.setSpan(it, start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
        }
        for (m in INLINE.scan(text)) {
            out.append(text, last, m.range.first)
            val g = m.groupValues
            when {
                g[1].isNotEmpty() -> add(g[1].trim(), ForegroundColorSpan(colors.accent))
                m.value.startsWith("![") -> if (g[2].isNotBlank()) add("[${g[2]}]", ForegroundColorSpan(colors.soft))
                g[3].isNotEmpty() -> add(g[4].ifBlank { g[3].substringBefore("#^").replace("#", " › ").trim() }, ForegroundColorSpan(colors.accent), UnderlineSpan())
                g[5].isNotEmpty() -> add(g[5], ForegroundColorSpan(colors.accent), UnderlineSpan())
                g[7].isNotEmpty() || g[8].isNotEmpty() -> add(g[7] + g[8], StyleSpan(Typeface.BOLD))
                g[9].isNotEmpty() || g[10].isNotEmpty() -> add(g[9] + g[10], StyleSpan(Typeface.ITALIC))
                g[11].isNotEmpty() -> add(g[11], TypefaceSpan("monospace"))
                g[12].isNotEmpty() -> add(g[12], StrikethroughSpan())
                g[13].isNotEmpty() -> add(g[13], BackgroundColorSpan(colors.wash))
                g[14].isNotEmpty() -> add(g[14], ForegroundColorSpan(colors.accent), android.text.style.SuperscriptSpan(), android.text.style.RelativeSizeSpan(0.7f))
            }
            last = m.range.last + 1
        }
        out.append(text, last, text.length)
        return out
    }
}

/** A PDF of whole-page pictures (JPEG), for when the platform's PDF writer isn't available. */
internal object ImagePdf {
    fun write(out: File, pages: List<ByteArray>, pageW: Int, pageH: Int, pxW: Int, pxH: Int) {
        val buf = java.io.ByteArrayOutputStream()
        val offsets = ArrayList<Int>()
        fun obj(body: () -> Unit) { offsets += buf.size(); buf.write("${offsets.size} 0 obj\n".toByteArray()); body(); buf.write("\nendobj\n".toByteArray()) }
        fun w(s: String) = buf.write(s.toByteArray(Charsets.ISO_8859_1))
        w("%PDF-1.4\n")
        // 1: catalog, 2: pages, then per page: page, contents, image.
        obj { w("<< /Type /Catalog /Pages 2 0 R >>") }
        val kids = pages.indices.joinToString(" ") { "${3 + it * 3} 0 R" }
        obj { w("<< /Type /Pages /Kids [$kids] /Count ${pages.size} >>") }
        pages.forEachIndexed { i, jpeg ->
            val page = 3 + i * 3
            obj { w("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageW $pageH] /Contents ${page + 1} 0 R /Resources << /XObject << /Im0 ${page + 2} 0 R >> >> >>") }
            val content = "q $pageW 0 0 $pageH 0 0 cm /Im0 Do Q"
            obj { w("<< /Length ${content.length} >>\nstream\n$content\nendstream") }
            obj { w("<< /Type /XObject /Subtype /Image /Width $pxW /Height $pxH /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${jpeg.size} >>\nstream\n"); buf.write(jpeg); w("\nendstream") }
        }
        val xref = buf.size()
        w("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { w("%010d 00000 n \n".format(it)) }
        w("trailer\n<< /Size ${offsets.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        out.writeBytes(buf.toByteArray())
    }
}
