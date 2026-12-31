package com.davidhayesbc.slopespeak

import kotlin.math.abs
import kotlin.math.roundToInt

/** Per-announcement gain only. Never changes phone or music volume. */
object SpeechGain {
    const val DEFAULT_PERCENT = 120
    const val MIN_PERCENT = 10
    const val MAX_PERCENT = 150
    fun percent(value: Int): Int = value.coerceIn(MIN_PERCENT, MAX_PERCENT)
    // Preserve previously quieter settings; upgrade the old 100% ceiling to the modest new default.
    fun migrateLegacy(value: Int?): Int = if (value == null || value >= 100) DEFAULT_PERCENT else percent(value)
    fun linear(value: Int): Float = percent(value).coerceAtMost(100) / 100f

    /** Above unity, boost moderate PCM samples and smoothly limit peaks. A soft
     * knee avoids overflow/hard clipping; at or below unity leave PCM untouched. */
    fun boostPcm16(pcm: ByteArray, value: Int) {
        val requested = percent(value)
        if (requested <= 100) return
        val multiplier = requested / 100.0
        val peak = 32767.0
        val knee = peak * 0.78
        val room = peak - knee
        for (i in 0 until pcm.size - 1 step 2) {
            val input = ((pcm[i].toInt() and 255) or (pcm[i + 1].toInt() shl 8)).toShort().toInt()
            val boosted = abs(input.toDouble()) * multiplier
            val limited = if (boosted <= knee) boosted else {
                val excess = boosted - knee
                knee + room * excess / (room + excess)
            }
            val output = (if (input < 0) -limited else limited).roundToInt().coerceIn(-32767, 32767)
            pcm[i] = output.toByte()
            pcm[i + 1] = (output shr 8).toByte()
        }
    }
}