package com.davidhayesbc.slopespeak

/** Pure policy: recover only before playback for an already authorized ride. */
object SpeechFailurePolicy {
    fun canContinue(startup: Boolean, announcing: Boolean, contextAllowed: Boolean,
                    headsetConnected: Boolean, playbackStarted: Boolean): Boolean =
        !startup && announcing && contextAllowed && headsetConnected && !playbackStarted
}