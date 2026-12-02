package com.juandev.otobit.core.audio.chromaprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FingerprintStreamTest {
    @Test fun elevenKilohertzMonoIsExactlyTheDirectFingerprint() {
        val s = TestSignals.signal(0, seconds = 12)
        val stream = FingerprintStream(11025, 1).also { it.addPcm16(s, s.size) }
        assertEquals(Chromaprint.encode(Chromaprint().also { it.feed(s) }.fingerprint), stream.result())
    }

    @Test fun channelsAreAveragedBeforeFingerprinting() {
        val s = TestSignals.signal(1, seconds = 12)
        val stereo = ShortArray(s.size * 2) { i -> if (i % 2 == 0) (s[i / 2] + 100).toShort() else (s[i / 2] - 100).toShort() }
        assertEquals(
            FingerprintStream(11025, 1).also { it.addPcm16(s, s.size) }.result(),
            FingerprintStream(11025, 2).also { it.addPcm16(stereo, s.size) }.result(),
        )
    }

    @Test fun floatPcmMatchesSixteenBitPcm() {
        val s = TestSignals.signal(0, seconds = 12)
        val f = FloatArray(s.size) { s[it] / 32767f }
        assertEquals(
            FingerprintStream(11025, 1).also { it.addPcm16(s, s.size) }.result(),
            FingerprintStream(11025, 1).also { it.addPcmFloat(f, f.size) }.result(),
        )
    }

    @Test fun tooShortAudioHasNoResult() {
        assertNull(FingerprintStream(11025, 1).also { it.addPcm16(ShortArray(3000), 3000) }.result())
    }

    /** 44.1 kHz audio resampled to 11025 Hz gives a fingerprint close to the native one (small bit error rate). */
    @Test fun resamplingKeepsTheFingerprintClose() {
        for (kind in 0..2) {
            val native = Chromaprint().also { it.feed(TestSignals.signal(kind, seconds = 20)) }.fingerprint
            val hi = TestSignals.signal(kind, seconds = 20, rate = 44100)
            val stream = FingerprintStream(44100, 1)
            hi.toList().chunked(7919).forEach { stream.addPcm16(it.toShortArray(), it.size) }
            val resampled = stream.raw
            val n = minOf(native.size, resampled.size)
            assertTrue(n > 100)
            val errors = (0 until n).sumOf { Integer.bitCount(native[it] xor resampled[it]) }
            assertTrue("signal $kind: bit error rate ${errors.toDouble() / (n * 32)}", errors.toDouble() / (n * 32) < 0.15)
        }
    }
}
