package com.davidhayesbc.slopespeak

import org.junit.Assert.*
import org.junit.Test

class GroupAnnouncementTest {
    private val key = ConversationKey(MessageSource.WhatsApp, "shortcut:synthetic-group")
    private val rule = ConversationRule(key, "Example group", RuleMode.Both, ReadStyle.Message, isGroup = true)

    @Test fun optionalGroupPrefixForShortAndSenderOnlyButNotBrief() {
        assertEquals("Example group, Alex: hello", ReaderRules.phrase(rule, "Alex", "hello", "Example group", true))
        assertEquals("Alex: hello", ReaderRules.phrase(rule, "Alex", "hello", "Example group", false))
        assertEquals("Alex: hello", ReaderRules.phrase(rule, "Alex", "hello", null, true))
        assertEquals("WhatsApp, Example group: Alex",
            ReaderRules.phrase(rule.copy(style = ReadStyle.Sender), "Alex", "hello", "Example group", true))
        assertEquals("WhatsApp: new message",
            ReaderRules.phrase(rule.copy(style = ReadStyle.Brief), "Alex", "hello", "Example group", true))
        assertEquals("Alex: hello", ReaderRules.phrase(rule, "Alex", "hello", "Alex", true))
    }
    @Test fun unsafeGroupNeverSpokenAndSecretsStillSuppressWholeMessage() {
        assertEquals("Alex: hello", ReaderRules.phrase(rule, "Alex", "hello", "One-time code", true))
        assertEquals("Alex: hello", ReaderRules.phrase(rule, "Alex", "hello", "content hidden", true))
        assertNull(ReaderRules.phrase(rule, "Alex", "verification code 123456", "Example group", true))
        assertTrue(defaultAppPolicy(MessageSource.WhatsApp).announceGroup)
        assertTrue(defaultAppPolicy(MessageSource.WhatsAppBusiness).announceGroup)
        assertFalse(defaultAppPolicy(MessageSource.Messenger).announceGroup)
    }
    @Test fun twoIdenticallyNamedGroupsKeepIndependentStableRules() {
        val other = ConversationKey(MessageSource.WhatsApp, "shortcut:other-synthetic-group")
        val work = rule.copy(tag = ConversationTag.Work)
        val personal = rule.copy(key = other, tag = ConversationTag.Important)
        val settings = defaultAppPolicy(MessageSource.WhatsApp).copy(style = ReadStyle.Message)
        assertNull(ReaderRules.resolve(settings, listOf(work, personal), emptyMap(), key, Mode.Leisure))
        assertNotNull(ReaderRules.resolve(settings, listOf(work, personal), emptyMap(), other, Mode.Leisure))
        assertNotNull(ReaderRules.resolve(settings.copy(announceGroup = false), listOf(work, personal), emptyMap(), key, Mode.Work))
    }
}