package com.davidhayesbc.slopespeak

import org.junit.Assert.*
import org.junit.Test

class HeadsetSetupTest {
    @Test fun identityRequiresNonPlaceholderAddress() {
        assertNull(HeadsetSetup.fingerprint(8, null))
        assertNull(HeadsetSetup.fingerprint(8, " "))
        assertNull(HeadsetSetup.fingerprint(8, "00:00:00:00:00:00"))
        assertNull(HeadsetSetup.fingerprint(8, "02:00:00:00:00:00"))
        val first = HeadsetSetup.fingerprint(8, "AA:11:22:33:44:55")
        assertEquals(64, first?.length)
        assertEquals(first, HeadsetSetup.fingerprint(8, "aa:11:22:33:44:55"))
        assertNotEquals(first, HeadsetSetup.fingerprint(8, "AA:11:22:33:44:56"))
        assertNotEquals(first, HeadsetSetup.fingerprint(26, "AA:11:22:33:44:55"))
    }
}