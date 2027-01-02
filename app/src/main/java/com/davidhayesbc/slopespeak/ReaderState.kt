package com.davidhayesbc.slopespeak

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class Candidate(val key: ConversationKey, val alias: String)

/** Main-thread, process-local controls. No message body is retained in UI state. */
object ReaderState {
    var armed by mutableStateOf(false)
    var deviceId by mutableStateOf<Int?>(null)
    var realEnabled by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var mode by mutableStateOf(Mode.Leisure)
    var queueDepth by mutableStateOf(0)
    var announced by mutableStateOf(0)
    var skipped by mutableStateOf(0)
    var unidentified by mutableStateOf(0)
    var received by mutableStateOf(0)
    var mountainReceived by mutableStateOf(0)
    var mountainQueued by mutableStateOf(0)
    var liftFeedStatus by mutableStateOf("Not polling")
    var liftFeedTransitions by mutableStateOf(0)
    var lastDecision by mutableStateOf("No message received yet")
    var reasons by mutableStateOf<Map<String, Int>>(emptyMap())
        private set
    fun resetReasons() { reasons = emptyMap() }
    var changeMode: ((Mode) -> Unit)? = null
    var status by mutableStateOf("Reader off")
    var recent by mutableStateOf<List<Candidate>>(emptyList())
        private set
    var receiveMessage: ((ConversationKey, Long, String, String) -> Unit)? = null
    var receiveMountain: ((MountainAlert, Long, String) -> Unit)? = null
    var cancelNotification: ((String) -> Unit)? = null
    var policyChanged: (() -> Unit)? = null
    var stop: ((String) -> Unit)? = null
    var enabledAt = Long.MAX_VALUE
    fun observe(candidate: Candidate) {
        if (!realEnabled) return
        recent = (recent.filterNot { it.key == candidate.key } + candidate).takeLast(48)
    }
    fun clearRecent() { recent = emptyList() }
    fun suppressed(reason: String) {
        skipped++
        lastDecision = reason
        reasons = reasons + (reason to ((reasons[reason] ?: 0) + 1))
    }
}