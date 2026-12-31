package com.davidhayesbc.slopespeak

import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class WaveFailure(val reason: String) {
    SIZE("Speech audio size out of bounds"),
    HEADER("Invalid speech audio header"),
    CHUNK("Truncated speech audio"),
    FORMAT("Unsupported speech audio encoding"),
    EMPTY("No speech samples"),
    DURATION("Speech exceeds ten-second limit")
}
sealed interface WaveResult {
    data class Valid(val wave: Wave) : WaveResult
    data class Invalid(val failure: WaveFailure) : WaveResult
}

/** Strict bounded RIFF PCM parser. Classification exports only fixed technical reasons. */
data class Wave(val rate: Int, val channels: Int, val pcm: ByteArray) {
    val frameBytes get() = channels * 2
    val frames get() = pcm.size / frameBytes
    companion object {
        const val MAX_BYTES = 2_000_000
        const val MAX_SECONDS = 10
        fun parse(data: ByteArray): Wave? = (inspect(data) as? WaveResult.Valid)?.wave
        fun inspect(data: ByteArray): WaveResult {
            fun invalid(failure: WaveFailure) = WaveResult.Invalid(failure)
            if (data.size !in 44..MAX_BYTES) return invalid(WaveFailure.SIZE)
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            fun tag(i: Int) = String(data, i, 4, Charsets.US_ASCII)
            if (tag(0) != "RIFF" || tag(8) != "WAVE") return invalid(WaveFailure.HEADER)
            var rate = 0
            var channels = 0
            var sampleStart = -1
            var sampleLength = 0
            var pos = 12
            while (pos <= data.size - 8) {
                val length = b.getInt(pos + 4)
                val start = pos + 8
                if (length < 0 || length > data.size - start) return invalid(WaveFailure.CHUNK)
                when (tag(pos)) {
                    "fmt " -> {
                        if (length < 16 || b.getShort(start).toInt() != 1 ||
                            b.getShort(start + 14).toInt() != 16) return invalid(WaveFailure.FORMAT)
                        channels = b.getShort(start + 2).toInt()
                        rate = b.getInt(start + 4)
                    }
                    "data" -> { sampleStart = start; sampleLength = length }
                }
                pos = start + length + (length and 1)
            }
            if (rate !in 8000..48000 || channels !in 1..2) return invalid(WaveFailure.FORMAT)
            if (sampleStart < 0 || sampleLength == 0) return invalid(WaveFailure.EMPTY)
            if (sampleLength % (channels * 2) != 0) return invalid(WaveFailure.FORMAT)
            if (sampleLength > rate * channels * 2 * MAX_SECONDS) return invalid(WaveFailure.DURATION)
            return WaveResult.Valid(Wave(rate, channels, data.copyOfRange(sampleStart, sampleStart + sampleLength)))
        }
    }
}