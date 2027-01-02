package com.davidhayesbc.slopespeak

import org.junit.Assert.*
import org.junit.Test

class MessageSourceTest {
    @Test fun sourceIdentityUsesPackageNotLabelAndDefaultsAreConservative() {
        val signal = requireNotNull(MessageSource.forPackage("org.thoughtcrime.securesms"))
        assertEquals("Signal", signal.label)
        assertFalse(defaultAppPolicy(signal).enabled)
        assertTrue(defaultAppPolicy(MessageSource.WhatsApp).enabled)
        assertEquals(MessageSource.WhatsApp, MessageSource.fromStorage("WhatsApp"))
        assertEquals(MessageSource.Messages, MessageSource.fromStorage("Messages"))
        val a = requireNotNull(MessageSource.forPackage("com.example.chat", "Chat"))
        val renamed = requireNotNull(MessageSource.forPackage("com.example.chat", "Renamed"))
        val sameLabel = requireNotNull(MessageSource.forPackage("com.example.other", "Chat"))
        assertEquals(a, renamed)
        assertEquals(a.hashCode(), renamed.hashCode())
        assertNotEquals(a, sameLabel)
        assertEquals(a, MessageSource.fromStorage(a.name, a.label))
        assertNull(MessageSource.forPackage("not a package"))
        assertNull(MessageSource.fromStorage("unknown"))
        val key = ConversationKey(a, "shortcut:chat")
        val rule = ConversationRule(key, "Example", tag = ConversationTag.Work)
        assertNull(ReaderRules.resolve(defaultAppPolicy(a), listOf(rule), emptyMap(), key, Mode.Work))
        val enabled = AppPolicy(enabled = true, style = ReadStyle.Message)
        assertNull(ReaderRules.resolve(enabled, listOf(rule), emptyMap(), key, Mode.Leisure))
        assertNotNull(ReaderRules.resolve(enabled, listOf(rule), emptyMap(), key, Mode.Work))
        assertTrue(key != ConversationKey(sameLabel, key.id))
    }
}
