package com.davidhayesbc.slopespeak

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class ProbeTest {
    @Test fun speechGainDefaultsToModestBoostAndClampsToValidRange() {
        assertEquals(120, SpeechGain.DEFAULT_PERCENT)
        assertEquals(1f, SpeechGain.linear(100), 0.0001f)
        assertEquals(0.5f, SpeechGain.linear(50), 0.0001f)
        assertEquals(0.1f, SpeechGain.linear(-1), 0.0001f)
        assertEquals(1f, SpeechGain.linear(200), 0.0001f)
        assertEquals(200, SpeechGain.percent(200))
        assertEquals(300, SpeechGain.percent(400))
        assertEquals(120, SpeechGain.migrateLegacy(100))
        assertEquals(50, SpeechGain.migrateLegacy(50))
        assertEquals(120, SpeechGain.migrateLegacy(null))
    }
    @Test fun speechBoostImprovesModerateSamplesAndLimitsPeaks() {
        val original = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0); putShort(10000); putShort(-10000); putShort(32767); putShort(-32768)
        }.array()
        val unchanged = original.copyOf()
        SpeechGain.boostPcm16(unchanged, 100)
        assertArrayEquals(original, unchanged)
        val boosted = original.copyOf()
        SpeechGain.boostPcm16(boosted, 150)
        val result = ByteBuffer.wrap(boosted).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0, result.short.toInt())
        assertEquals(15000, result.short.toInt())
        assertEquals(-15000, result.short.toInt())
        assertEquals(32767, result.short.toInt())
        assertEquals(-32768, result.short.toInt())
    }
    @Test fun strongestGainActuallyIncreasesSignalAndReportsMeasuredGain() {
        fun wave(vararg samples: Int) = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            .apply { samples.forEach { putShort(it.toShort()) } }.array()
        val quiet = wave(3000, -3000, 3000, -3000)
        val moderate = quiet.copyOf()
        val strong = quiet.copyOf()
        val a = SpeechGain.boostPcm16(moderate, 150)
        val b = SpeechGain.boostPcm16(strong, 300)
        assertEquals(3.5218, requireNotNull(a.effectiveDb), 0.01)
        assertEquals(9.5424, requireNotNull(b.effectiveDb), 0.01)
        assertEquals(9000, ByteBuffer.wrap(strong).order(ByteOrder.LITTLE_ENDIAN).short.toInt())
        val nearPeak = wave(30000, -32000)
        val limited = nearPeak.copyOf()
        SpeechGain.boostPcm16(limited, 300)
        val result = ByteBuffer.wrap(limited).order(ByteOrder.LITTLE_ENDIAN)
        assertTrue(result.short.toInt() in 30000..32766)
        assertTrue(result.short.toInt() in -32766..-32000)
        val quietTrack = quiet.copyOf()
        val attenuation = SpeechGain.boostPcm16(quietTrack, 50)
        assertArrayEquals(quiet, quietTrack)
        assertEquals(-6.0206, requireNotNull(attenuation.effectiveDb), 0.01)
        assertNull(SpeechGain.boostPcm16(wave(0, 0), 300).effectiveDb)
    }
    @Test fun routeGuardRequiresExactlySelectedConnectedOutput() {
        assertTrue(RouteGate.permits(7, setOf(7), listOf(7)))
        assertFalse(RouteGate.permits(null, setOf(7), listOf(7)))
        assertFalse(RouteGate.permits(7, emptySet(), listOf(7)))
        assertFalse(RouteGate.permits(7, setOf(7), emptyList()))
        assertFalse(RouteGate.permits(7, setOf(7, 8), listOf(8)))
        assertFalse(RouteGate.permits(7, setOf(7, 8), listOf(7, 8)))
    }
    private fun wave(samples: Int = 2): ByteArray = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt(36 + samples * 2); put("WAVEfmt ".toByteArray()); putInt(16)
        putShort(1); putShort(1); putInt(16000); putInt(32000); putShort(2); putShort(16)
        put("data".toByteArray()); putInt(samples * 2); repeat(samples) { putShort(0) }
    }.array()
    @Test fun parsesBoundedPcm() {
        val parsed = requireNotNull(Wave.parse(wave()))
        assertEquals(16000, parsed.rate)
        assertEquals(1, parsed.channels)
        assertEquals(2, parsed.frames)
    }
    @Test fun overlongSpeechRejectedAndNextValidMessageDecodes() {
        assertTrue(Wave.inspect(wave()) is WaveResult.Valid)
        assertEquals(WaveFailure.DURATION, (Wave.inspect(wave(16000 * 10 + 1)) as WaveResult.Invalid).failure)
        assertTrue(SpeechFailurePolicy.canContinue(false, true, true, true, false))
        assertTrue(Wave.inspect(wave()) is WaveResult.Valid)
    }
    @Test fun speechFailuresOnlyRecoverBeforePlaybackInEstablishedRide() {
        assertFalse(SpeechFailurePolicy.canContinue(true, true, true, true, false))
        assertFalse(SpeechFailurePolicy.canContinue(false, false, true, true, false))
        assertFalse(SpeechFailurePolicy.canContinue(false, true, false, true, false))
        assertFalse(SpeechFailurePolicy.canContinue(false, true, true, false, false))
        assertFalse(SpeechFailurePolicy.canContinue(false, true, true, true, true))
    }
    @Test fun malformedAndUnsupportedWavFailClosed() {
        assertNull(Wave.parse(wave().copyOf(43)))
        assertNull(Wave.parse(wave().also { it[20] = 3 }))
        assertNull(Wave.parse(wave().also { it[34] = 8 }))
        assertNull(Wave.parse(wave().also { it[40] = 100 }))
    }
}
