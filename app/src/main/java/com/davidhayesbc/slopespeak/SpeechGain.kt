package com.davidhayesbc.slopespeak

import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

/** Per-announcement gain only. Never changes phone or music volume. */
object SpeechGain {
    const val DEFAULT_PERCENT = 120
    const val MIN_PERCENT = 10
    const val MAX_PERCENT = 300
    const val SLIDER_STEPS = (MAX_PERCENT - MIN_PERCENT) / 10 - 1
    fun percent(value: Int): Int = value.coerceIn(MIN_PERCENT, MAX_PERCENT)
    // Preserve previously quieter settings; upgrade the old 100% ceiling to the modest new default.
    fun migrateLegacy(value: Int?): Int = if (value == null || value >= 100) DEFAULT_PERCENT else percent(value)
    fun linear(value: Int): Float = percent(value).coerceAtMost(100) / 100f

    data class Applied(val requested: Int, val effectiveDb: Double?) {
        /** Local signal measurement, not actual SPL or music-ducking measurement. */
        fun label(): String = if (effectiveDb == null) "$requested% (silent PCM)"
            else String.format(Locale.US, "%d%% (%+.1f dB estimated signal gain)", requested, effectiveDb)
    }

    /** Above unity, boost moderate samples and smoothly limit peaks. Never attenuate
     * a sample when requesting a boost, or introduce a newly full-scale sample.
     * Return the measured RMS change including track attenuation below unity.
     * No PCM, audio history or identifying content is retained in the result.
     */
    fun boostPcm16(pcm: ByteArray, value: Int): Applied {
        val requested = percent(value)
        val multiplier = requested / 100.0
        val peak = 32767.0
        val knee = peak * 0.78
        val room = peak - knee
        var beforeEnergy = 0.0
        var afterEnergy = 0.0
        for (i in 0 until pcm.size - 1 step 2) {
            val input = ((pcm[i].toInt() and 255) or (pcm[i + 1].toInt() shl 8)).toShort().toInt()
            val magnitude = abs(input)
            val output = if (requested <= 100 || magnitude >= 32767) input else {
                val boosted = magnitude * multiplier
                val limited = if (boosted <= knee) boosted else {
                    val excess = boosted - knee
                    knee + room * excess / (room + excess)
                }
                val bounded = maxOf(magnitude, limited.roundToInt().coerceAtMost(32766))
                if (input < 0) -bounded else bounded
            }
            beforeEnergy += input.toDouble() * input
            afterEnergy += output.toDouble() * output
            if (output != input) {
                pcm[i] = output.toByte()
                pcm[i + 1] = (output shr 8).toByte()
            }
        }
        val track = linear(requested).toDouble()
        val effective = if (beforeEnergy > 0 && afterEnergy > 0)
            10 * log10(afterEnergy / beforeEnergy) + 20 * log10(track) else null
        return Applied(requested, effective)
    }
}
