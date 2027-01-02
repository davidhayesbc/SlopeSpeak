package com.davidhayesbc.slopespeak

import org.junit.Assert.*
import org.junit.Test

class MountainRulesTest {
    private val epic = MountainSource.Epic
    private val peak = MountainSource.PeakLive
    private fun alert(source: MountainSource = epic, title: String = "Whistler Blackcomb: Lift update",
        body: String = "Glacier Express is now open") =
        MountainRules.classify(source, title, body)

    @Test fun verifiedPackagesOnlyAndExplicitWhistlerContext() {
        assertEquals(epic, MountainSource.fromPackage("com.vailresorts.epicmix"))
        assertEquals(peak, MountainSource.fromPackage("io.gonative.android.eobkdz"))
        assertNull(MountainSource.fromPackage("com.example.epic"))
        assertEquals(MountainAlert.Lift(epic, AlpineLift.Glacier, LiftStatus.Open), alert())
        assertNull(alert(title = "Lift update")) // My Epic covers other resorts too.
        assertEquals(MountainAlert.Lift(peak, AlpineLift.Glacier, LiftStatus.Open), alert(peak, "Lift update"))
        assertEquals(MountainAlert.Lift(epic, AlpineLift.Glacier, LiftStatus.Open),
            alert(title = "Whistler Blackcomb: Glacier Express", body = "Now open"))
        assertEquals(MountainAlert.Lift(epic, AlpineLift.Seventh, LiftStatus.Hold),
            alert(body = "7th Heaven Express is on wind hold"))
        assertEquals(MountainAlert.Lift(epic, AlpineLift.Harmony, LiftStatus.Closed),
            alert(body = "Harmony 6 Express closed"))
        assertEquals(MountainAlert.Lift(epic, AlpineLift.Showcase, LiftStatus.Open),
            alert(body = "Showcase Quad has reopened"))
    }

    @Test fun rejectsSpeculationNegationUnrelatedAndMixedReports() {
        listOf("Glacier Express may open", "Glacier Express is not open", "Glacier Express opening soon",
            "Glacier Express expected to open", "Glacier Express closed then open",
            "Glacier Express open at 10am", "Glacier Express open and Peak Express closed",
            "Glacier Express open if wind drops", "Glacier Express open?", "Glacier Express open to ticket holders",
            "Unknown lift open", "Content hidden", "Your verification code 123456").forEach {
            assertNull(it, alert(body = it))
        }
        assertNull(alert(title = "Glacier Express is open", source = peak, body = "Glacier Express is closed"))
        assertNull(alert(title = "Whistler Blackcomb: Special offer", body = "Glacier Express is open"))
        assertNull(alert(title = "My Epic lesson alert", body = "Whistler Blackcomb: Glacier Express is open"))
        assertNull(alert(title = "Whistler Blackcomb account", body = "Your payment is due"))
        assertNull(alert(title = "WBOPS", body = "Glacier Express may open soon")) // No ops fallback.
        assertNull(MountainRules.classify(epic, "WBOPS", null))
    }

    @Test fun expandedTextCannotBypassHiddenOrConflictingCompactText() {
        assertNull(MountainRules.visibleBody(null, "Glacier Express open"))
        assertNull(MountainRules.visibleBody("Content hidden", "Glacier Express open"))
        assertNull(MountainRules.visibleBody("Glacier Express closed", "Glacier Express open"))
        assertNull(MountainRules.visibleBody("...", "Glacier Express open"))
        assertEquals("Glacier Express open", MountainRules.visibleBody("Glacier Express...", "Glacier Express open"))
        assertEquals("Glacier Express open", MountainRules.visibleBody("Glacier Express open", null))
        assertEquals("Glacier Express open", MountainRules.visibleBody("Glacier Express open", "Glacier Express open"))
    }

    @Test fun operationsAreExplicitAndBounded() {
        val ops = alert(title = "WBOPS", body = "High winds are affecting mountain operations.")
        assertTrue(ops is MountainAlert.Operations)
        assertEquals(OperationsKind.Operations, (ops as MountainAlert.Operations).kind)
        assertTrue(ops.phrase.contains("High winds"))
        val zone = alert(title = "Whistler Blackcomb: Alpine zone update", body = "Alpine visibility is improving.")
        assertTrue(zone is MountainAlert.Operations)
        assertEquals(OperationsKind.Zone, (zone as MountainAlert.Operations).kind)
        assertNull(alert(title = "WBOPS", body = "x".repeat(79)))
        assertNull(alert(title = "WBOPS", body = "See https://example.com for details"))
        assertNull(alert(title = "My Epic", body = "Whistler Blackcomb lunch special"))
    }

    @Test fun defaultsOffAndAllFiltersApply() {
        val a = requireNotNull(alert())
        val p = MountainPolicy()
        assertFalse(MountainRules.allowed(p, a, Mode.Leisure))
        val enabled = p.copy(modes = mapOf(epic to RuleMode.Work))
        assertTrue(MountainRules.allowed(enabled, a, Mode.Work))
        assertFalse(MountainRules.allowed(enabled, a, Mode.Leisure))
        assertFalse(MountainRules.allowed(enabled.copy(lifts = emptySet()), a, Mode.Work))
        assertFalse(MountainRules.allowed(enabled.copy(statuses = setOf(LiftStatus.Closed)), a, Mode.Work))
        assertFalse(MountainRules.allowed(enabled, requireNotNull(alert(peak, "Lift update")), Mode.Work))
        val op = requireNotNull(alert(title = "WBOPS", body = "Wind is increasing."))
        assertFalse(MountainRules.allowed(enabled.copy(operations = emptySet()), op, Mode.Work))
        assertTrue(MountainRules.allowed(enabled, op, Mode.Work))
    }

    @Test fun mountainFreshnessDeduplicatesAcrossSourcesWithoutLosingChanges() {
        val gate = FreshMountainAlerts()
        val open = requireNotNull(alert())
        val otherOpen = requireNotNull(alert(peak, "Lift update"))
        val close = requireNotNull(alert(body = "Glacier Express closed"))
        assertFalse(gate.accept(open, 100, 100, 200))
        assertFalse(gate.accept(open, 201, 100, 200))
        assertTrue(gate.accept(open, 120, 100, 200))
        assertFalse(gate.accept(otherOpen, 130, 100, 200))
        assertFalse(gate.accept(close, 125, 100, 200)) // Out of order even after duplicate.
        assertTrue(gate.accept(close, 140, 100, 200))
        assertTrue(gate.accept(otherOpen, 150, 100, 200))
        assertFalse(gate.accept(close, 160, 100, 40_000))
        val ops = requireNotNull(alert(title = "WBOPS", body = "Wind is increasing."))
        assertTrue(gate.accept(ops, 170, 100, 200))
        assertFalse(gate.accept(ops, 180, 100, 200))
        gate.clear()
        assertTrue(gate.accept(open, 180, 100, 200))
    }

    @Test fun openingOnlyObservesMutedClosureOrHoldAndAnnouncesReopeningOnce() {
        val policy = MountainPolicy(modes = mapOf(epic to RuleMode.Both, peak to RuleMode.Both),
            statuses = setOf(LiftStatus.Open))
        for (muted in listOf(LiftStatus.Closed, LiftStatus.Hold)) {
            val gate = FreshMountainAlerts()
            val open = MountainAlert.Lift(epic, AlpineLift.Glacier, LiftStatus.Open)
            val close = open.copy(status = muted)
            val reopen = open.copy(source = peak)
            val spoken = mutableListOf<MountainAlert>()
            val superseded = mutableListOf<AlpineLift>()
            fun dispatch(a: MountainAlert, t: Long): MountainDelivery {
                // Same observation filter as the listener, followed by the service delivery path.
                assertTrue(MountainRules.observes(policy, a, Mode.Leisure))
                return gate.receive(policy, a, Mode.Leisure, t, 100, 1000,
                    { superseded.add(it) }, { spoken.add(a) })
            }
            assertEquals(MountainDelivery.Announce, dispatch(open, 200))
            assertEquals(MountainDelivery.DuplicateOrStale, dispatch(reopen, 250))
            assertEquals(MountainDelivery.SilentTransition, dispatch(close, 300))
            assertEquals(MountainDelivery.DuplicateOrStale, dispatch(close.copy(source = peak), 350))
            assertEquals(MountainDelivery.Announce, dispatch(reopen, 400))
            assertEquals(MountainDelivery.DuplicateOrStale, dispatch(open, 450))
            assertEquals(listOf(open, reopen), spoken)
            assertEquals(List(3) { AlpineLift.Glacier }, superseded)
        }
    }

    @Test fun mutedTransitionInvalidatesOnlyItsLiftAndDoesNotEnqueueSpeech() {
        val policy = MountainPolicy(modes = mapOf(epic to RuleMode.Both), statuses = setOf(LiftStatus.Open))
        val gate = FreshMountainAlerts()
        val open = MountainAlert.Lift(epic, AlpineLift.Glacier, LiftStatus.Open)
        val unrelated = open.copy(lift = AlpineLift.Peak)
        val queued = mutableListOf<MountainAlert.Lift>()
        var playing: AlpineLift? = null
        fun dispatch(a: MountainAlert.Lift, t: Long) = gate.receive(policy, a, Mode.Leisure, t, 100, 1000,
            { lift ->
                queued.removeAll { it.lift == lift }
                if (playing == lift) playing = null
            }, { queued.add(a) })
        assertEquals(MountainDelivery.Announce, dispatch(unrelated, 120))
        assertEquals(MountainDelivery.Announce, dispatch(open, 140))
        assertEquals(MountainDelivery.SilentTransition, dispatch(open.copy(status = LiftStatus.Closed), 150))
        assertEquals(listOf(unrelated), queued)
        assertEquals(MountainDelivery.Announce, dispatch(open, 160))
        playing = queued.removeAt(1).lift
        assertEquals(AlpineLift.Glacier, playing)
        assertEquals(MountainDelivery.SilentTransition, dispatch(open.copy(status = LiftStatus.Hold), 170))
        assertNull(playing)
        assertEquals(listOf(unrelated), queued)
        assertEquals(MountainDelivery.Announce, dispatch(open, 180))
        assertEquals(listOf(unrelated, open), queued)
    }

    @Test fun filteredOrStaleStatesCannotResetDeduplicationOrInvalidateSpeech() {
        val policy = MountainPolicy(modes = mapOf(epic to RuleMode.Leisure),
            lifts = setOf(AlpineLift.Glacier), statuses = setOf(LiftStatus.Open), operations = emptySet())
        val gate = FreshMountainAlerts()
        val open = MountainAlert.Lift(epic, AlpineLift.Glacier, LiftStatus.Open)
        val close = open.copy(status = LiftStatus.Closed)
        var invalidations = 0
        var announcements = 0
        fun dispatch(a: MountainAlert, t: Long, mode: Mode = Mode.Leisure, now: Long = 1000) =
            gate.receive(policy, a, mode, t, 100, now, { invalidations++ }, { announcements++ })
        assertEquals(MountainDelivery.Announce, dispatch(open, 300))
        assertEquals(MountainDelivery.Filtered, dispatch(close.copy(source = peak), 350))
        assertEquals(MountainDelivery.Filtered, dispatch(close, 360, Mode.Work))
        assertEquals(MountainDelivery.Filtered, dispatch(close.copy(lift = AlpineLift.Peak), 370))
        assertEquals(MountainDelivery.Filtered, dispatch(
            MountainAlert.Operations(epic, OperationsKind.Operations, "Wind increasing."), 380))
        assertEquals(MountainDelivery.DuplicateOrStale, dispatch(close, 290))
        assertEquals(MountainDelivery.DuplicateOrStale, dispatch(close, 400, now = 31_000))
        assertEquals(MountainDelivery.DuplicateOrStale, dispatch(close, 1100))
        assertEquals(MountainDelivery.DuplicateOrStale, dispatch(close, 100))
        assertEquals(MountainDelivery.DuplicateOrStale, dispatch(open, 500))
        assertEquals(1, invalidations)
        assertEquals(1, announcements)
    }
}
