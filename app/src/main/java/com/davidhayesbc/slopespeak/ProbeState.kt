package com.davidhayesbc.slopespeak

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Ephemeral diagnostic state, never stores notification titles, bodies or sender IDs. */
object ProbeState {
    var listenerConnected by mutableStateOf(false)
    var probeReceived by mutableStateOf(0)
    var busy by mutableStateOf(false)
    var result by mutableStateOf("Not tested")
    var voice by mutableStateOf("Not tested")
    var route by mutableStateOf("Not tested")
    var appliedGain by mutableStateOf("Not prepared")
}

object RouteGate {
    fun permits(selected: Int?, connected: Set<Int>, routed: List<Int>): Boolean =
        selected != null && selected in connected && routed.size == 1 && routed.single() == selected
}
