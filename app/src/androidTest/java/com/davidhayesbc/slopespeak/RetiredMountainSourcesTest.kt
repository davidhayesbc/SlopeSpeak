package com.davidhayesbc.slopespeak

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RetiredMountainSourcesTest {
    @Test fun previousSourcesAreIgnoredWithoutLosingDirectSettings() {
        val old = JSONObject("""{"modes":{"Epic":"Both","PeakLive":"Both","Direct":"Work"},
            "lifts":["Peak","Glacier"],"statuses":["Open"],"operations":["Operations"],"pollInterval":"Five"}""")
        val policy = RuleStore.readMountain(old)
        assertEquals(mapOf(MountainSource.Direct to RuleMode.Work), policy.modes)
        assertEquals(setOf(AlpineLift.Peak, AlpineLift.Glacier), policy.lifts)
        assertEquals(setOf(LiftStatus.Open), policy.statuses)
        assertEquals(LiftPollInterval.Five, policy.pollInterval)
        assertTrue(policy.operations.isEmpty())
        assertFalse(policy.enabled(MountainSource.Epic, Mode.Work))
        assertFalse(policy.enabled(MountainSource.PeakLive, Mode.Work))
        assertFalse(RuleStore.readMountain(JSONObject("""{"modes":{"Epic":"Both","PeakLive":"Both"}}"""))
            .enabled(MountainSource.Direct, Mode.Work))
    }
}