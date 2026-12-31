package com.davidhayesbc.slopespeak

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class ProbeTest {
    @Test fun speechGainDefaultsToFullAndClampsToValidRange() {
        assertEquals(100, SpeechGain.DEFAULT_PERCENT)
        assertEquals(1f, SpeechGain.linear(100), 0.0001f)
        assertEquals(0.5f, SpeechGain.linear(50), 0.0001f)
        assertEquals(0.1f, SpeechGain.linear(-1), 0.0001f)
        assertEquals(1f, SpeechGain.linear(200), 0.0001f)
    }
    @Test fun routeGuardRequiresExactlySelectedConnectedOutput() {
        assertTrue(RouteGate.permits(7, setOf(7), listOf(7)))
        assertFalse(RouteGate.permits(null, setOf(7), listOf(7)))
        assertFalse(RouteGate.permits(7, emptySet(), listOf(7)))
        assertFalse(RouteGate.permits(7, setOf(7), emptyList()))
        assertFalse(RouteGate.permits(7, setOf(7, 8), listOf(8)))
        assertFalse(RouteGate.permits(7, setOf(7, 8), listOf(7, 8)))
    }
    private fun wave(): ByteArray = ByteBuffer.allocate(48).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt(40); put("WAVEfmt ".toByteArray()); putInt(16)
        putShort(1); putShort(1); putInt(16000); putInt(32000); putShort(2); putShort(16)
        put("data".toByteArray()); putInt(4); putInt(0)
    }.array()
    @Test fun parsesBoundedPcm() {
        val parsed = requireNotNull(Wave.parse(wave()))
        assertEquals(16000, parsed.rate)
        assertEquals(1, parsed.channels)
        assertEquals(2, parsed.frames)
    }
    @Test fun malformedAndUnsupportedWavFailClosed() {
        assertNull(Wave.parse(wave().copyOf(43)))
        assertNull(Wave.parse(wave().also { it[20] = 3 }))
        assertNull(Wave.parse(wave().also { it[34] = 8 }))
        assertNull(Wave.parse(wave().also { it[40] = 100 }))
    }
}
