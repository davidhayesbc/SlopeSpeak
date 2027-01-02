package com.davidhayesbc.slopespeak

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SourceMigrationAndroidTest {
    @Test fun oldPoliciesRetainDefaultsAndNewPackageSettingsRoundTrip() {
        val prior = JSONObject("""{"WhatsApp":{"enabled":true,"style":"Message"},
            "WhatsAppBusiness":{"enabled":false,"style":"Brief"},
            "Messages":{"enabled":true,"style":"Sender","announceGroup":false},
            "com.example.newchat":{"enabled":true,"style":"Message","label":"Example chat","announceGroup":true}}""")
        val decoded = RuleStore.readApps(prior)
        assertEquals(ReadStyle.Message, decoded.getValue(MessageSource.WhatsApp).style)
        assertTrue(decoded.getValue(MessageSource.WhatsApp).announceGroup)
        assertFalse(decoded.getValue(MessageSource.WhatsAppBusiness).enabled)
        assertEquals(ReadStyle.Sender, decoded.getValue(MessageSource.Messages).style)
        val other = requireNotNull(MessageSource.forPackage("com.example.newchat"))
        assertTrue(decoded.getValue(other).enabled)
        assertEquals("Example chat", decoded.keys.single { it == other }.label)
        assertFalse(defaultAppPolicy(requireNotNull(MessageSource.forPackage("com.example.unconfigured"))).enabled)
    }
}
