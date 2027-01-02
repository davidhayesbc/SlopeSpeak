package com.davidhayesbc.slopespeak

import android.os.Handler
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Main-thread lifetime owner, exactly one in-flight provider call. Late results discarded; no new polls outside the ride. */
internal class LiftFeedPoller(
    private val handler: Handler,
    private val provider: LiftFeedProvider,
    private val canPoll: () -> Boolean,
    private val updateStatus: (String) -> Unit,
    private val onTransitions: (List<MountainAlert.Lift>, Long) -> Unit,
    private val onSnapshot: () -> Unit = {}
) {
    private val executor = Executors.newSingleThreadExecutor()
    private var generation = 0
    private var job: Future<*>? = null
    private var scheduled: Runnable? = null
    private var interval = LiftPollInterval.Standard
    private var tracker = LiftTransitions(150_000)
    private var failures = 0
    private var running = false

    fun start(selectedInterval: LiftPollInterval) {
        stop()
        interval = selectedInterval
        tracker = LiftTransitions(interval.seconds * 2_000 + 30_000)
        failures = 0
        running = true
        updateStatus("Waiting for first live snapshot")
        schedule(0)
    }
    private fun schedule(delay: Long) {
        val token = generation
        val task = Runnable {
            if (!running || token != generation || !canPoll()) return@Runnable
            job = executor.submit {
                val snapshot = runCatching { provider.fetch() }.getOrNull()
                handler.post {
                    if (!running || token != generation || !canPoll()) return@post
                    val now = System.currentTimeMillis()
                    val changes = snapshot?.let { tracker.observe(it, now) }
                    if (snapshot == null || changes == null) {
                        tracker.invalidate()
                        failures = (failures + 1).coerceAtMost(4)
                        updateStatus("Feed unavailable or stale; retrying quietly")
                        schedule(interval.delayMs(failures))
                    } else {
                        failures = 0
                        updateStatus("Live: ${snapshot.states.size} alpine lifts; every ${interval.label}")
                        onSnapshot()
                        onTransitions(changes, now)
                        if (running && token == generation && canPoll()) schedule(interval.delayMs(0))
                    }
                }
            }
        }
        scheduled = task
        handler.postDelayed(task, delay)
    }
    fun stop() {
        running = false
        generation++
        scheduled?.let(handler::removeCallbacks)
        scheduled = null
        job?.cancel(true)
        job = null
        tracker.invalidate()
        updateStatus("Not polling")
    }
    fun close() { stop(); executor.shutdownNow() }
}
