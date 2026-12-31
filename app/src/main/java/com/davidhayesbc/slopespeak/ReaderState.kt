package com.davidhayesbc.slopespeak

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class Candidate(val key: ConversationKey, val alias: String)

/** Main-thread, process-local controls. No message content is retained in UI state. */
object ReaderState {
    var armed by mutableStateOf(false)
    var realEnabled by mutableStateOf(false)
    var gatePassed by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var mode by mutableStateOf(Mode.Leisure)
    var queueDepth by mutableStateOf(0)
    var announced by mutableStateOf(0)
    var skipped by mutableStateOf(0)
    var status by mutableStateOf("Reader off")
    var discovery by mutableStateOf<MessageSource?>(null)
        private set
    var candidates by mutableStateOf<List<Candidate>>(emptyList())
        private set
    private var discoveryUntil = 0L
    var scheduleProbe: (() -> Unit)? = null
    var confirmGate: (() -> Unit)? = null
    var receiveProbe: ((String?) -> Unit)? = null
    var receiveMessage: ((ConversationKey, Long, String, String) -> Unit)? = null
    var cancelNotification: ((String) -> Unit)? = null
    var stop: ((String) -> Unit)? = null
    var enabledAt = Long.MAX_VALUE
    fun discover(source: MessageSource) {
        if (armed) return
        candidates = emptyList()
        discovery = source
        discoveryUntil = SystemClock.elapsedRealtime() + 60_000
        status = "Waiting for a new conversation notification"
    }
    fun expireDiscovery() {
        if (discovery != null && SystemClock.elapsedRealtime() >= discoveryUntil) {
            discovery = null
            candidates = emptyList()
            status = "Discovery expired; try again"
        }
    }
    fun endDiscovery() {
        discovery = null
        candidates = emptyList()
    }
    fun observe(candidate: Candidate) {
        expireDiscovery()
        if (discovery != candidate.key.source || armed) return
        candidates = (candidates.filterNot { it.key == candidate.key } + candidate).takeLast(8)
        status = "Select the matching conversation"
    }
    fun suppressed(reason: String) {
        skipped++
        status = reason
    }
}
