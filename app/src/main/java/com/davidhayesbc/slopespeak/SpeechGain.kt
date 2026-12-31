package com.davidhayesbc.slopespeak

/** Per-announcement, linear gain only; never changes the system media volume. */
object SpeechGain {
    const val DEFAULT_PERCENT = 100
    const val MIN_PERCENT = 10
    const val MAX_PERCENT = 100
    fun percent(value: Int): Int = value.coerceIn(MIN_PERCENT, MAX_PERCENT)
    fun linear(value: Int): Float = percent(value) / 100f
}
