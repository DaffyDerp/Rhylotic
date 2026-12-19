package com.daffyderp.rhylotic.feature.notes

import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Status
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScannerTest {
    @Test fun codesBecomeUsefulNoteLines() {
        assertEquals("https://soteraworksllc.com", Scanner.describe(Barcode.TYPE_URL, "HTTPS://SOTERAWORKSLLC.COM", "https://soteraworksllc.com", null))
        assertEquals("ISBN 9780151446476", Scanner.describe(Barcode.TYPE_ISBN, "9780151446476", null, null))
        assertEquals("Wi-Fi network: Shop", Scanner.describe(Barcode.TYPE_WIFI, "WIFI:S:Shop;T:WPA;P:secret;;", null, "Shop"))
        assertEquals("Product code 012345678905", Scanner.describe(Barcode.TYPE_PRODUCT, "012345678905", null, null))
        assertEquals("Plain words", Scanner.describe(Barcode.TYPE_TEXT, " Plain words ", null, null))
        assertNull(Scanner.describe(Barcode.TYPE_TEXT, "  ", null, null))
    }

    @Test fun readerStillDownloadingSaysSoAndToRetry() {
        val e = MlKitException("Waiting for the text optional module to be downloaded. Please wait.", MlKitException.UNAVAILABLE)
        val text = Scanner.unavailableMessage(e, Scanner.Kind.TEXT)!!
        assertTrue(text, text.startsWith("Text reading is still being downloaded by Google Play services"))
        assertTrue(text, "try again" in text)
        assertTrue(Scanner.unavailableMessage(e, Scanner.Kind.CODES)!!.startsWith("Code scanning is still being downloaded"))
    }

    @Test fun missingOrOldPlayServicesIsExplained() {
        assertNull(Scanner.playServicesMessage(ConnectionResult.SUCCESS, Scanner.Kind.TEXT))
        assertEquals("Text reading needs Google Play services, which isn't available on this phone.", Scanner.playServicesMessage(ConnectionResult.SERVICE_MISSING, Scanner.Kind.TEXT))
        assertEquals("Code scanning needs Google Play services, which isn't available on this phone.", Scanner.playServicesMessage(ConnectionResult.SERVICE_INVALID, Scanner.Kind.CODES))
        assertTrue(Scanner.playServicesMessage(ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED, Scanner.Kind.TEXT)!!.contains("Update it from the Play Store"))
        assertTrue(Scanner.playServicesMessage(ConnectionResult.SERVICE_DISABLED, Scanner.Kind.TEXT)!!.contains("turned off"))
        // The same problems arriving as a failed Play services call.
        assertEquals(Scanner.playServicesMessage(ConnectionResult.SERVICE_MISSING, Scanner.Kind.TEXT),
            Scanner.unavailableMessage(ApiException(Status(ConnectionResult.SERVICE_MISSING)), Scanner.Kind.TEXT))
        assertEquals(Scanner.playServicesMessage(ConnectionResult.SERVICE_MISSING, Scanner.Kind.CODES),
            Scanner.unavailableMessage(ApiException(Status(CommonStatusCodes.API_NOT_CONNECTED)), Scanner.Kind.CODES))
        assertTrue(Scanner.unavailableMessage(ApiException(Status(ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED)), Scanner.Kind.TEXT)!!.contains("newer"))
    }

    @Test fun otherFailuresAreLeftAlone() {
        // A bad photo or an internal error is not "unavailable": the screen's usual message stands.
        assertNull(Scanner.unavailableMessage(java.io.IOException("No such file"), Scanner.Kind.TEXT))
        assertNull(Scanner.unavailableMessage(MlKitException("bad image", MlKitException.INVALID_ARGUMENT), Scanner.Kind.TEXT))
        assertNull(Scanner.unavailableMessage(ApiException(Status(CommonStatusCodes.INTERNAL_ERROR)), Scanner.Kind.CODES))
        val passthrough = Scanner.Unavailable("Already explained")
        assertEquals("Already explained", Scanner.unavailableMessage(passthrough, Scanner.Kind.TEXT))
    }
}
