package com.daffyderp.rhylotic.feature.notes

import android.content.Context
import android.net.Uri
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.OptionalModuleApi
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads text and barcodes from a photo, on the phone, with ML Kit. The readers live in Google
 * Play services (unbundled, so the APK stays small); Play services fetches them when the app is
 * installed, as the manifest's `com.google.mlkit.vision.DEPENDENCIES` asks.
 */
object Scanner {
    /** What is being read, for messages. */
    enum class Kind(val label: String) { TEXT("Text reading"), CODES("Code scanning") }

    /** Reading can't happen right now (no Play services, or its reader is still downloading); [message] says why, for the user. */
    class Unavailable(message: String, cause: Throwable? = null) : Exception(message, cause)

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }

    /** The photo's text, in reading order, paragraphs kept; empty when there is none. Throws [Unavailable]. */
    suspend fun text(context: Context, photo: Uri): String {
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val result = read(context, client, Kind.TEXT) { client.process(InputImage.fromFilePath(context, photo)).await() }
            return result.textBlocks.joinToString("\n\n") { it.text.trim() }.trim()
        } finally { client.close() }
    }

    /** Every code in the photo, as text worth keeping in a note. Throws [Unavailable]. */
    suspend fun codes(context: Context, photo: Uri): List<String> {
        val client = BarcodeScanning.getClient()
        try {
            return read(context, client, Kind.CODES) { client.process(InputImage.fromFilePath(context, photo)).await() }.mapNotNull(::describe).distinct()
        } finally { client.close() }
    }

    /** Checks Play services and the reader first, then reads; turns "not available" failures into [Unavailable]. */
    private suspend fun <T> read(context: Context, api: OptionalModuleApi, kind: Kind, block: suspend () -> T): T {
        playServicesMessage(GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context), kind)?.let { throw Unavailable(it) }
        val installer = ModuleInstall.getClient(context)
        val ready = try { installer.areModulesAvailable(api).await().areModulesAvailable() } catch (e: Exception) {
            // A check that fails for another reason shouldn't block reading: try, and report what that says.
            unavailableMessage(e, kind)?.let { throw Unavailable(it, e) }
            true
        }
        if (!ready) {
            // Normally fetched at install; if it isn't there yet, ask for it now and let the user retry.
            runCatching { installer.installModules(ModuleInstallRequest.newBuilder().addApi(api).build()) }
            throw Unavailable(downloadingMessage(kind))
        }
        return try { block() } catch (e: Exception) {
            val message = unavailableMessage(e, kind) ?: throw e
            throw Unavailable(message, e)
        }
    }

    /**
     * Asks Play services for both readers ahead of the first scan. The manifest's install-time
     * request only works for Play Store installs; Rhylotic is installed from GitHub, so Capture
     * calls this when it opens. Quiet and best-effort: nothing is shown, nothing fails.
     */
    suspend fun prepare(context: Context) {
        runCatching {
            if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) != ConnectionResult.SUCCESS) return
            val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val codes = BarcodeScanning.getClient()
            try {
                val installer = ModuleInstall.getClient(context)
                if (!installer.areModulesAvailable(text, codes).await().areModulesAvailable()) {
                    installer.installModules(ModuleInstallRequest.newBuilder().addApi(text).addApi(codes).build()).await()
                }
            } finally { text.close(); codes.close() }
        }
    }

    internal fun downloadingMessage(kind: Kind) =
        "${kind.label} is still being downloaded by Google Play services. Stay online and try again in a minute."

    /** The user-facing reason for a Play services status, or null when Play services is fine. */
    internal fun playServicesMessage(status: Int, kind: Kind): String? = when (status) {
        ConnectionResult.SUCCESS -> null
        ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED, ConnectionResult.SERVICE_UPDATING ->
            "${kind.label} needs a newer Google Play services. Update it from the Play Store, then try again."
        ConnectionResult.SERVICE_DISABLED ->
            "${kind.label} needs Google Play services, which is turned off. Turn it on in the phone's settings, then try again."
        else -> "${kind.label} needs Google Play services, which isn't available on this phone."
    }

    /** The user-facing reason when [e] means the reader can't run yet, or null for any other failure. */
    internal fun unavailableMessage(e: Throwable, kind: Kind): String? = when {
        e is Unavailable -> e.message
        e is MlKitException && e.errorCode == MlKitException.UNAVAILABLE -> downloadingMessage(kind)
        // Status codes 1-3 mean the same in ConnectionResult and CommonStatusCodes: missing, too old, turned off.
        e is ApiException -> when (e.statusCode) {
            ConnectionResult.SERVICE_MISSING, ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED, ConnectionResult.SERVICE_DISABLED -> playServicesMessage(e.statusCode, kind)
            CommonStatusCodes.API_NOT_CONNECTED -> playServicesMessage(ConnectionResult.SERVICE_MISSING, kind)
            else -> null
        }
        else -> null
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
