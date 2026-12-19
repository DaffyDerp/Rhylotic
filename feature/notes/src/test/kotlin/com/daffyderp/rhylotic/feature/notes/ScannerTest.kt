package com.daffyderp.rhylotic.feature.notes

import com.google.mlkit.vision.barcode.common.Barcode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScannerTest {
    @Test fun codesBecomeUsefulNoteLines() {
        assertEquals("https://soteraworksllc.com", Scanner.describe(Barcode.TYPE_URL, "HTTPS://SOTERAWORKSLLC.COM", "https://soteraworksllc.com", null))
        assertEquals("ISBN 9780151446476", Scanner.describe(Barcode.TYPE_ISBN, "9780151446476", null, null))
        assertEquals("Wi-Fi network: Shop", Scanner.describe(Barcode.TYPE_WIFI, "WIFI:S:Shop;T:WPA;P:secret;;", null, "Shop"))
        assertEquals("Product code 012345678905", Scanner.describe(Barcode.TYPE_PRODUCT, "012345678905", null, null))
        assertEquals("Plain words", Scanner.describe(Barcode.TYPE_TEXT, " Plain words ", null, null))
        assertNull(Scanner.describe(Barcode.TYPE_TEXT, "  ", null, null))
    }
}
