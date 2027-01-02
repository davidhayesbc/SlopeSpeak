package com.davidhayesbc.slopespeak

import org.junit.Assert.*
import org.junit.Test

class MessagePostGateTest {
    @Test fun permitsUncategorisedAndSocialCandidatesButNotUnrelatedCategories() {
        listOf(null, "msg", "social").forEach { assertNull(MessagePostGate.reject(it, false, false, false)) }
        listOf("call", "status", "service", "promo", "alarm", "event", "progress", "email").forEach {
            assertNotNull(MessagePostGate.reject(it, false, false, false))
        }
    }
    @Test fun privacyAndSummaryGatesAlwaysWin() {
        listOf(null, "msg", "social").forEach {
            assertEquals("Secret notification ignored", MessagePostGate.reject(it, true, false, false))
            assertEquals("Group summary notification ignored", MessagePostGate.reject(it, false, true, false))
            assertEquals("Ongoing notification ignored", MessagePostGate.reject(it, false, false, true))
        }
    }
}
