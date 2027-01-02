package com.davidhayesbc.slopespeak

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class LiftFeedTest {
    private val t = Instant.parse("2027-01-02T16:30:00Z").toEpochMilli()
    private fun xml(rows: String, stamp: String = "1/2/2027 9:30:00 AM") =
        """<?xml version="1.0" encoding="utf-8"?><Lifts updated="$stamp">$rows</Lifts>""".toByteArray()
    private fun row(name: String, state: String, mountain: String = "Whistler") =
        """<Lift mountain="$mountain" name="$name" status="$state" speed="0" waitstatus="Open Light"/>"""
    private fun snap(at: Long, vararg states: Pair<AlpineLift, LiftStatus>) = LiftSnapshot(at, mapOf(*states))
    @Test fun parsesExactMountainAndStatusNotWaitStatusOrSpeed() {
        val payload = xml(row("PEAK EXPRESS", "STANDBY") + row("T-BARS", "OPEN") +
            row("7TH HEAVEN EXPRESS", "CLOSED", "Blackcomb") +
            row("SHOWCASE T-BAR", "OPEN", "Blackcomb") + row("GLACIER EXPRESS", "UNKNOWN", "Blackcomb") +
            row("CRYSTAL RIDGE EXPRESS", "OPEN", "Whistler"))
        val parsed = requireNotNull(WbLiftXml.parse(payload))
        assertEquals(t, parsed.updatedMs)
        assertEquals(mapOf(AlpineLift.Peak to LiftStatus.Hold, AlpineLift.Tbars to LiftStatus.Open,
            AlpineLift.Seventh to LiftStatus.Closed, AlpineLift.Showcase to LiftStatus.Open), parsed.states)
    }
    @Test fun rejectsBadTimeSchemaDuplicateAndEntity() {
        assertNull(WbLiftXml.parse(xml(row("PEAK EXPRESS", "OPEN"), "invalid")))
        assertNull(WbLiftXml.parse(xml(row("PEAK EXPRESS", "OPEN") + row("PEAK EXPRESS", "CLOSED"))))
        assertNull(WbLiftXml.parse("<html>blocked</html>".toByteArray()))
        assertNull(WbLiftXml.parse("""<!DOCTYPE Lifts [<!ENTITY x SYSTEM "file:///etc/passwd">]><Lifts updated="1/2/2027 9:30:00 AM">&x;</Lifts>""".toByteArray()))
        assertNull(WbLiftXml.parse(ByteArray(WbLiftXml.MAX_BYTES + 1)))
    }
    @Test fun quietBaselineAndActualReopeningOnly() {
        val tracker = LiftTransitions(150_000)
        fun observe(at: Long, state: LiftStatus) = tracker.observe(snap(at, AlpineLift.Peak to state), at)
        assertEquals(emptyList<MountainAlert.Lift>(), observe(t, LiftStatus.Open))
        assertEquals(emptyList<MountainAlert.Lift>(), observe(t + 60_000, LiftStatus.Open))
        assertEquals(listOf(MountainAlert.Lift(MountainSource.Direct, AlpineLift.Peak, LiftStatus.Hold)),
            observe(t + 120_000, LiftStatus.Hold))
        assertEquals(listOf(MountainAlert.Lift(MountainSource.Direct, AlpineLift.Peak, LiftStatus.Open)),
            observe(t + 180_000, LiftStatus.Open))
        assertEquals(emptyList<MountainAlert.Lift>(), observe(t + 180_000, LiftStatus.Open))
    }
    @Test fun missingStaleInvalidAndOutageNeverInventTransitions() {
        val tracker = LiftTransitions(150_000)
        tracker.observe(snap(t, AlpineLift.Peak to LiftStatus.Closed, AlpineLift.Glacier to LiftStatus.Open), t)
        assertEquals(emptyList<MountainAlert.Lift>(),
            tracker.observe(snap(t + 60_000, AlpineLift.Glacier to LiftStatus.Open), t + 60_000))
        assertEquals(emptyList<MountainAlert.Lift>(),
            tracker.observe(snap(t + 120_000, AlpineLift.Peak to LiftStatus.Open), t + 120_000))
        assertNull(tracker.observe(snap(t, AlpineLift.Peak to LiftStatus.Closed), t + 180_000))
        assertEquals(emptyList<MountainAlert.Lift>(),
            tracker.observe(snap(t + 180_000, AlpineLift.Peak to LiftStatus.Closed), t + 180_000))
        tracker.invalidate()
        assertEquals(emptyList<MountainAlert.Lift>(),
            tracker.observe(snap(t + 240_000, AlpineLift.Peak to LiftStatus.Open), t + 240_000))
        assertNull(tracker.observe(snap(t + 600_000, AlpineLift.Peak to LiftStatus.Open), t + 300_000))
        assertNull(tracker.observe(snap(t + 250_000, AlpineLift.Peak to LiftStatus.Closed), t + 500_000))
        assertEquals(emptyList<MountainAlert.Lift>(),
            tracker.observe(snap(t + 500_000, AlpineLift.Peak to LiftStatus.Open), t + 500_000))
    }
    @Test fun pollingIntervalsAndBackoffNeverSpeedUpLongIntervals() {
        assertEquals(listOf(30L, 60L, 120L, 300L, 600L, 900L, 1800L, 3600L),
            LiftPollInterval.entries.map { it.seconds })
        LiftPollInterval.entries.forEach { interval ->
            assertEquals(interval.seconds * 1000, interval.delayMs(0))
            assertTrue(interval.delayMs(1) >= interval.delayMs(0))
            assertTrue(interval.delayMs(4) >= interval.delayMs(1))
            assertTrue(interval.delayMs(99) <= 7_200_000L)
        }
        assertEquals(7_200_000L, LiftPollInterval.Hour.delayMs(1))
    }
    @Test fun directSourceCannotBeImpersonatedByNotificationsAndIsOffByDefault() {
        val direct = MountainAlert.Lift(MountainSource.Direct, AlpineLift.Peak, LiftStatus.Open)
        assertNull(MountainSource.fromPackage(""))
        assertNull(MountainRules.classify(MountainSource.Direct, "Lift update", "Peak Express open"))
        assertFalse(MountainRules.allowed(MountainPolicy(), direct, Mode.Leisure))
        val work = MountainPolicy(modes = mapOf(MountainSource.Direct to RuleMode.Work))
        assertTrue(MountainRules.allowed(work, direct, Mode.Work))
        assertFalse(MountainRules.allowed(work, direct, Mode.Leisure))
        assertEquals(LiftPollInterval.Standard, MountainPolicy().pollInterval)
    }
}
