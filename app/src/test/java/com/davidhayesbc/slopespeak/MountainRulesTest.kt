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
}
