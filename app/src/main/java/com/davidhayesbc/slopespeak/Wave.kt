package com.davidhayesbc.slopespeak

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Strict bounded RIFF PCM parser. No arbitrary media or notification text accepted. */
data class Wave(val rate: Int, val channels: Int, val pcm: ByteArray) {
    val frameBytes get() = channels * 2
    val frames get() = pcm.size / frameBytes
    companion object {
        fun parse(data: ByteArray): Wave? {
            if (data.size !in 44..2_000_000) return null
            val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            fun tag(i: Int) = String(data, i, 4, Charsets.US_ASCII)
            if (tag(0) != "RIFF" || tag(8) != "WAVE") return null
            var rate = 0
            var channels = 0
            var pcm: ByteArray? = null
            var pos = 12
            while (pos <= data.size - 8) {
                val length = b.getInt(pos + 4)
                val start = pos + 8
                if (length < 0 || length > data.size - start) return null
                when (tag(pos)) {
                    "fmt " -> {
                        if (length < 16 || b.getShort(start).toInt() != 1 ||
                            b.getShort(start + 14).toInt() != 16) return null
                        channels = b.getShort(start + 2).toInt()
                        rate = b.getInt(start + 4)
                    }
                    "data" -> pcm = data.copyOfRange(start, start + length)
                }
                pos = start + length + (length and 1)
            }
            val samples = pcm ?: return null
            if (rate !in 8000..48000 || channels !in 1..2 || samples.isEmpty() ||
                samples.size % (channels * 2) != 0 || samples.size > rate * channels * 2 * 10) return null
            return Wave(rate, channels, samples)
        }
    }
}
