package com.daffyderp.rhylotic.feature.notes

import android.content.Context
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reads text and barcodes from a photo, on the phone, with ML Kit's bundled models. */
object Scanner {
    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }

    /** The photo's text, in reading order, paragraphs kept; empty when there is none. */
    suspend fun text(context: Context, photo: Uri): String {
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val result = client.process(InputImage.fromFilePath(context, photo)).await()
            return result.textBlocks.joinToString("\n\n") { it.text.trim() }.trim()
        } finally { client.close() }
    }

    /** Every code in the photo, as text worth keeping in a note. */
    suspend fun codes(context: Context, photo: Uri): List<String> {
        val client = BarcodeScanning.getClient()
        try {
            return client.process(InputImage.fromFilePath(context, photo)).await().mapNotNull(::describe).distinct()
        } finally { client.close() }
    }

    /** A code as a note line: links stay links, books say ISBN, Wi-Fi says its network. */
    fun describe(b: Barcode): String? = describe(b.valueType, b.rawValue, b.url?.url, b.wifi?.ssid)

    internal fun describe(type: Int, raw: String?, url: String?, ssid: String?): String? {
        val value = raw?.trim()?.ifEmpty { null } ?: return null
        return when (type) {
            Barcode.TYPE_URL -> url ?: value
            Barcode.TYPE_ISBN -> "ISBN $value"
            Barcode.TYPE_WIFI -> ssid?.let { "Wi-Fi network: $it" } ?: value
            Barcode.TYPE_PRODUCT -> "Product code $value"
            else -> value
        }
    }
}
