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
    @Test fun appDefaultsAndConversationOverrides() {
        val app = AppPolicy(true, ReadStyle.Brief)
        val tags = ConversationTag.entries.associateWith(::defaultTagPolicy)
        assertEquals(ReadStyle.Brief, ReaderRules.resolve(app, emptyList(), tags, home, Mode.Leisure)?.style)
        assertEquals(ReadStyle.Message, ReaderRules.resolve(app.copy(style = ReadStyle.Message),
            emptyList(), tags, home, Mode.Work)?.style)
        assertNull(ReaderRules.resolve(app.copy(enabled = false), listOf(rule), tags, work, Mode.Work))
        assertNull(ReaderRules.resolve(app, listOf(rule), tags, work, Mode.Leisure))
        assertEquals(rule, ReaderRules.resolve(app, listOf(rule), tags, work, Mode.Work))
        assertNull(ReaderRules.resolve(app, listOf(rule.copy(mode = RuleMode.Off)), tags, work, Mode.Work))
        assertNull(ReaderRules.resolve(app, listOf(rule, rule.copy(mode = RuleMode.Off)), tags, work, Mode.Work))
        // Same title or ID string in another app must not inherit a tag.
        assertEquals(ReadStyle.Brief, ReaderRules.resolve(app, listOf(rule), tags,
            ConversationKey(MessageSource.Messenger, work.id), Mode.Leisure)?.style)
    }

    @Test fun sharedTagsNeverBypassMuteOrWorkRestrictions() {
        val app = AppPolicy(true, ReadStyle.Brief)
        val tags = mapOf(ConversationTag.Work to TagPolicy(RuleMode.Both, ReadStyle.Sender),
            ConversationTag.Important to TagPolicy(RuleMode.Both, ReadStyle.Message),
            ConversationTag.Muted to TagPolicy(RuleMode.Both, ReadStyle.Message))
        val workRule = rule.copy(tag = ConversationTag.Work)
        val muted = rule.copy(key = home, tag = ConversationTag.Muted)
        assertNull(ReaderRules.resolve(app, listOf(workRule, muted), tags, work, Mode.Leisure))
        assertEquals(ReadStyle.Sender, ReaderRules.resolve(app, listOf(workRule, muted), tags, work, Mode.Work)?.style)
        assertNull(ReaderRules.resolve(app, listOf(workRule, muted), tags, home, Mode.Work))
        assertNull(ReaderRules.resolve(app, listOf(workRule, muted), tags, home, Mode.Leisure))
        val important = rule.copy(tag = ConversationTag.Important)
        assertEquals(ReadStyle.Message, ReaderRules.resolve(app, listOf(important), tags, work, Mode.Leisure)?.style)
        assertNull(ReaderRules.resolve(app, listOf(important),
            tags + (ConversationTag.Important to TagPolicy(RuleMode.Off)), work, Mode.Leisure))
        assertEquals(ReadStyle.Brief, ReaderRules.resolve(app, listOf(important),
            mapOf(ConversationTag.Important to TagPolicy(RuleMode.Both)), work, Mode.Leisure)?.style)
        assertNull(ReaderRules.resolve(app.copy(enabled = false), listOf(important), tags, work, Mode.Leisure))
    }

    @Test fun unidentifiedBriefCannotBypassKnownRestrictions() {
        assertTrue(ReaderRules.unidentifiedBriefAllowed(AppPolicy(), emptyList(), work.source))
        assertFalse(ReaderRules.unidentifiedBriefAllowed(AppPolicy(false), emptyList(), work.source))
        assertFalse(ReaderRules.unidentifiedBriefAllowed(AppPolicy(true, ReadStyle.Message), emptyList(), work.source))
        assertFalse(ReaderRules.unidentifiedBriefAllowed(AppPolicy(), listOf(rule), work.source))
        assertFalse(ReaderRules.unidentifiedBriefAllowed(AppPolicy(), listOf(rule.copy(tag = ConversationTag.Muted)), work.source))
        assertTrue(ReaderRules.unidentifiedBriefAllowed(AppPolicy(), listOf(rule), MessageSource.Messenger))
        val channel = ConversationKey(work.source, "conversation:second")
        assertEquals(work, ReaderRules.stableKey(listOf(channel, work), listOf(rule)))
        assertNull(ReaderRules.stableKey(listOf(channel, work), listOf(rule, rule.copy(key = channel))))
    }
    @Test fun recentAliasesExcludeSensitiveAndHiddenMetadata() {
        assertEquals("Example group", ReaderRules.safeAlias(" Example   group "))
        assertNull(ReaderRules.safeAlias("Your verification code 123456"))
        assertNull(ReaderRules.safeAlias("Content hidden"))
        assertNull(ReaderRules.safeAlias(null))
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
