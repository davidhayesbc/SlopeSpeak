package com.davidhayesbc.slopespeak

import android.Manifest
import android.content.pm.PackageManager
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class PreviewPermissionsTest {
    @Suppress("DEPRECATION")
    @Test fun optionalInternetIsPresentAndPrivateCapabilitiesAreAbsent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val requested = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toSet()
        assertTrue(Manifest.permission.INTERNET in requested)
        val denied = setOf("RECORD_AUDIO", "ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION",
            "ACCESS_BACKGROUND_LOCATION", "READ_SMS", "SEND_SMS", "RECEIVE_SMS", "READ_CONTACTS",
            "READ_CALL_LOG", "QUERY_ALL_PACKAGES", "BLUETOOTH_CONNECT", "BLUETOOTH_SCAN", "BIND_NOTIFICATION_LISTENER_SERVICE")
            .map { "android.permission.$it" }.toSet()
        assertTrue(requested.intersect(denied).isEmpty())
    }
}