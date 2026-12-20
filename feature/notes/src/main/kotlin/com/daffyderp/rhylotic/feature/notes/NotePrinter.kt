package com.daffyderp.rhylotic.feature.notes

import android.app.Activity
import android.graphics.Bitmap
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayOutputStream

/**
 * Prints a note through Android's print dialog, which also offers "Save as PDF".
 * The page is laid out by a WebView that never touches the network (no base URL,
 * pictures inlined), so printing needs no permission.
 */
object NotePrinter {
    /** The WebView must live until the print job has read it. */
    private var holding: WebView? = null

    /** Returns the WebView laying out the page (tests read what it loaded). */
    fun print(activity: Activity, title: String, body: String, attachments: AttachmentResolver?): WebView =
        printHtml(activity, title.ifBlank { "Untitled" }, NoteHtml.render(title, body) { id -> attachments?.file(id)?.let(::dataUri) })

    /** A picture attachment as a data URI for a printed page, or null when it can't be read. */
    fun imageUri(attachments: AttachmentResolver?, id: String): String? = attachments?.file(id)?.let(::dataUri)

    /** Prints a page already laid out as HTML (a compiled manuscript, for one), as [job]. */
    fun printHtml(activity: Activity, job: String, html: String): WebView {
        val title = job
        val view = WebView(activity)
        view.settings.apply { javaScriptEnabled = false; allowFileAccess = false; blockNetworkLoads = true }
        view.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView, url: String?) {
                val job = title.ifBlank { "Untitled" }
                val pm = activity.getSystemService(PrintManager::class.java)
                pm.print(job, v.createPrintDocumentAdapter(job), PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
                holding = null
            }
        }
        holding = view
        view.loadDataWithBaseURL(null, html, "text/html", "utf-8", null)
        return view
    }

    /** A picture as a JPEG data URI, sized for paper (sharp at A4 width, not the full photo). */
    private fun dataUri(file: java.io.File): String? {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1800) sample *= 2
        val bmp = android.graphics.BitmapFactory.decodeFile(file.path, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        bmp.recycle()
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
