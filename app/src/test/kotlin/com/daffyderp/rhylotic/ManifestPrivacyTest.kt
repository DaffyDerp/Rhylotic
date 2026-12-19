package com.daffyderp.rhylotic

import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The merged manifest (what ships) holds nothing that would upload data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ManifestPrivacyTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Suppress("DEPRECATION")
    private val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_PERMISSIONS)

    @Test fun noTelemetryTransportShips() {
        val components = (info.services.orEmpty().map { it.name } + info.receivers.orEmpty().map { it.name })
        assertEquals(emptyList<String>(), components.filter { "datatransport" in it })
    }

    @Test fun permissionsAreOnlyTheOnesWeExplain() {
        val asked = info.requestedPermissions.orEmpty().toSet()
        // Ours: update check (internet), installing the update, reminders, voice notes.
        for (p in listOf("android.permission.INTERNET", "android.permission.REQUEST_INSTALL_PACKAGES", "android.permission.POST_NOTIFICATIONS", "android.permission.RECORD_AUDIO")) assertTrue(p, p in asked)
        // Never: location, contacts, camera (the system camera app takes photos), storage.
        for (p in listOf("android.permission.ACCESS_FINE_LOCATION", "android.permission.READ_CONTACTS", "android.permission.CAMERA", "android.permission.READ_EXTERNAL_STORAGE")) assertTrue(p, p !in asked)
    }

    /** The text and barcode readers come from Play services, downloaded at install rather than bundled. */
    @Test fun scanReadersAreRequestedAtInstall() {
        @Suppress("DEPRECATION")
        val app = ctx.packageManager.getApplicationInfo(ctx.packageName, PackageManager.GET_META_DATA)
        assertEquals("ocr,barcode", app.metaData?.getString("com.google.mlkit.vision.DEPENDENCIES"))
    }
}
