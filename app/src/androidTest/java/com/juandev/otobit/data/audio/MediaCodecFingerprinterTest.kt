package com.juandev.otobit.data.audio

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.juandev.otobit.core.audio.chromaprint.Chromaprint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Decodes a generated 11025 Hz mono WAV on a device: the fingerprint must equal the pure-Kotlin one. */
@RunWith(AndroidJUnit4::class)
class MediaCodecFingerprinterTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun samples(seconds: Int) = ShortArray(seconds * RATE) { i ->
        val t = i.toDouble() / RATE
        (9000 * Math.sin(2 * Math.PI * 440 * t) + 6000 * Math.sin(2 * Math.PI * (300 + 40 * (t.toInt() % 5)) * t)).toInt().toShort()
    }

    private fun wav(name: String, s: ShortArray): Uri {
        val b = ByteBuffer.allocate(44 + s.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + s.size * 2).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(s.size * 2)
        s.forEach { b.putShort(it) }
        return Uri.fromFile(File(context.cacheDir, name).apply { writeBytes(b.array()) })
    }

    @Test fun decodedWavGivesTheSameFingerprintAsTheSamples() = runBlocking {
        val s = samples(20)
        val expected = Chromaprint.encode(Chromaprint().also { it.feed(s) }.fingerprint)
        assertEquals(expected, MediaCodecFingerprinter(context).fingerprint(wav("fp_test.wav", s).toString()))
    }

    @Test fun onlyTheFirstTwoMinutesAreFingerprinted() = runBlocking {
        val s = samples(130)
        val expected = Chromaprint.encode(Chromaprint().also { it.feed(s, 120 * RATE) }.fingerprint)
        assertEquals(expected, MediaCodecFingerprinter(context).fingerprint(wav("fp_long.wav", s).toString()))
    }

    @Test fun anUnreadableFileFails() = runBlocking {
        val bad = Uri.fromFile(File(context.cacheDir, "fp_bad.wav").apply { writeText("not audio") })
        val failed = runCatching { MediaCodecFingerprinter(context).fingerprint(bad.toString()) }.exceptionOrNull()
        assertTrue(failed != null)
    }

    private companion object { const val RATE = 11025 }
}
