package com.juandev.otobit.core.audio.chromaprint

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Deterministic 11025 Hz mono test audio (StrictMath only, so every JVM produces the same samples). */
internal object TestSignals {
    const val RATE = 11025
    private const val TWO_PI = 2 * Math.PI
    private val CHORDS = listOf(
        doubleArrayOf(261.63, 329.63, 392.0), doubleArrayOf(220.0, 261.63, 329.63),
        doubleArrayOf(174.61, 220.0, 261.63), doubleArrayOf(196.0, 246.94, 293.66),
    )

    /** 0 = chord progression, 1 = logarithmic sweep plus a held tone, 2 = noise plus changing tones. */
    fun signal(kind: Int, seconds: Int = 35, rate: Int = RATE): ShortArray {
        val out = ShortArray(seconds * rate)
        var seed = 12345L
        var phase = 0.0
        for (i in out.indices) {
            val t = i.toDouble() / rate
            val v = when (kind) {
                0 -> CHORDS[(t / 1.5).toInt() % CHORDS.size].sumOf { StrictMath.sin(TWO_PI * it * t) } / 3 *
                    (0.6 + 0.4 * StrictMath.sin(TWO_PI * 0.5 * t))
                1 -> {
                    phase += TWO_PI * 100.0 * StrictMath.pow(40.0, t / seconds) / rate
                    0.5 * StrictMath.sin(phase) + 0.3 * StrictMath.sin(TWO_PI * 440.0 * t)
                }
                else -> {
                    seed = (seed * 1103515245L + 12345L) and 0x7fffffffL
                    0.25 * (seed / 1073741824.0 - 1.0) +
                        0.3 * StrictMath.sin(TWO_PI * (300.0 + 100.0 * ((t / 2).toInt() % 5)) * t) +
                        0.2 * StrictMath.sin(TWO_PI * (1200.0 - 50.0 * ((t / 3).toInt() % 4)) * t)
                }
            }
            out[i] = Math.round(v * 20000).toShort()
        }
        return out
    }

    fun wav(samples: ShortArray, rate: Int = RATE): ByteArray {
        val b = ByteBuffer.allocate(44 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + samples.size * 2).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(samples.size * 2)
        samples.forEach { b.putShort(it) }
        return b.array()
    }

    /** Writes the signals as WAV files for `fpcalc` when FP_DUMP_DIR is set (how the expected values were made). */
    fun dumpIfRequested() {
        val dir = System.getenv("FP_DUMP_DIR") ?: return
        (0..2).forEach { File(dir, "signal$it.wav").writeBytes(wav(signal(it))) }
    }
}
