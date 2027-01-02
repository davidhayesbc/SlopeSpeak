package com.davidhayesbc.slopespeak

import android.os.Handler
import android.os.Looper
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

/** Exercise the actual Android XML implementation rather than relying only on JVM parsing. */
class LiftFeedAndroidTest {
    @Test fun actualAndroidParserHandlesStructuredFeed() {
        val xml = """<?xml version="1.0" encoding="utf-8"?><Lifts updated="1/2/2027 9:30:00 AM">
            <Lift mountain="Whistler" name="PEAK EXPRESS" status="STANDBY"/>
            <Lift mountain="Blackcomb" name="GLACIER EXPRESS" status="OPEN"/>
            </Lifts>"""
        val parsed = requireNotNull(WbLiftXml.parse(xml.toByteArray()))
        assertEquals(LiftStatus.Hold, parsed.states[AlpineLift.Peak])
        assertEquals(LiftStatus.Open, parsed.states[AlpineLift.Glacier])
    }

    @Test fun stoppedRideDiscardsLatePollAndDisabledRideDoesNotFetch() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val returned = CountDownLatch(1)
        val count = AtomicInteger()
        val delivered = AtomicInteger()
        var allowed = true
        lateinit var poller: LiftFeedPoller
        val provider = object : LiftFeedProvider {
            override fun fetch(): LiftSnapshot {
                count.incrementAndGet()
                started.countDown()
                try { release.await(5, TimeUnit.SECONDS) } catch (_: InterruptedException) { }
                returned.countDown()
                return LiftSnapshot(System.currentTimeMillis(), mapOf(AlpineLift.Peak to LiftStatus.Open))
            }
        }
        try {
            instrumentation.runOnMainSync {
                poller = LiftFeedPoller(Handler(Looper.getMainLooper()), provider, { allowed },
                    { if (it.startsWith("Live:")) delivered.incrementAndGet() }, { _, _ -> delivered.incrementAndGet() }, { delivered.incrementAndGet() })
                poller.start(LiftPollInterval.Fast)
            }
            assertTrue(started.await(5, TimeUnit.SECONDS))
            instrumentation.runOnMainSync {
                allowed = false
                poller.stop()
                poller.start(LiftPollInterval.Fast) // Guard false: no new request.
            }
            release.countDown()
            assertTrue(returned.await(5, TimeUnit.SECONDS))
            instrumentation.waitForIdleSync()
            assertEquals(1, count.get())
            assertEquals(0, delivered.get())
        } finally {
            release.countDown()
            instrumentation.runOnMainSync { poller.close() }
        }
    }
}