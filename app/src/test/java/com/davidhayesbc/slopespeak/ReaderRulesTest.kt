package com.davidhayesbc.slopespeak

import org.junit.Assert.*
import org.junit.Test

class ReaderRulesTest {
    private val work = ConversationKey(MessageSource.WhatsApp, "shortcut:sample-work")
    private val home = ConversationKey(MessageSource.WhatsApp, "shortcut:sample-home")
    private val rule = ConversationRule(work, "Example group", RuleMode.Work, ReadStyle.Message)
    @Test fun exactAllowlistAndManualMode() {
        assertNull(ReaderRules.allowed(listOf(rule), work, Mode.Leisure))
        assertEquals(rule, ReaderRules.allowed(listOf(rule), work, Mode.Work))
        assertNull(ReaderRules.allowed(listOf(rule), home, Mode.Work))
        assertNull(ReaderRules.allowed(listOf(rule, rule.copy(mode = RuleMode.Off)), work, Mode.Work))
        assertNull(ReaderRules.allowed(listOf(rule.copy(mode = RuleMode.Off)), work, Mode.Work))
        assertNull(ReaderRules.allowed(listOf(rule), ConversationKey(MessageSource.Messenger, work.id), Mode.Work))
    }
    @Test fun speechIsBoundedAndSensitiveTextSuppressed() {
        assertEquals("Example sender: Hello there", ReaderRules.phrase(rule, "Example sender", "Hello there"))
        assertEquals("WhatsApp: new message", ReaderRules.phrase(rule.copy(style = ReadStyle.Brief), "Example sender", "Hello"))
        assertEquals("WhatsApp: Example sender", ReaderRules.phrase(rule.copy(style = ReadStyle.Sender), "Example sender", "Hello"))
        assertNull(ReaderRules.phrase(rule, "Example sender", "Your verification code is 123456"))
        assertNull(ReaderRules.phrase(rule, "Example sender", "1 2 3 4"))
        assertNull(ReaderRules.phrase(rule, "Example sender", "Content hidden"))
        assertNull(ReaderRules.phrase(rule, "Example sender", null))
        assertNull(ReaderRules.phrase(rule, null, "Hello"))
        assertTrue(requireNotNull(ReaderRules.phrase(rule, "A".repeat(100), "B".repeat(200))).length <= 105)
    }
    @Test fun freshEventsRejectBacklogDuplicatesAndClockSkew() {
        val gate = FreshEvents()
        assertFalse(gate.accept(work, 100, 100, 200))
        assertFalse(gate.accept(work, 201, 100, 200))
        assertTrue(gate.accept(work, 150, 100, 200))
        assertFalse(gate.accept(work, 150, 100, 210))
        assertFalse(gate.accept(work, 140, 100, 210))
        assertTrue(gate.accept(work, 160, 100, 210))
        assertTrue(gate.accept(home, 150, 100, 210))
        assertFalse(gate.accept(home, 300, 100, 31_000))
        gate.clear()
        assertTrue(gate.accept(work, 150, 100, 200))
    }
}
