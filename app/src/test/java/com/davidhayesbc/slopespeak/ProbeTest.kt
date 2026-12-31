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
        assertEquals(150, SpeechGain.percent(200))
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
        assertTrue(result.short.toInt() in 25000..32766)
        assertTrue(result.short.toInt() in -32766..-25000)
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
