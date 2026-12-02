package com.juandev.otobit.core.audio.chromaprint

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * PCM of any sample rate and channel count in, Chromaprint fingerprint out, streaming (no whole-audio buffer).
 * Channels are averaged; other rates go through a windowed-sinc low-pass resampler to 11025 Hz. fpcalc's own
 * resampler differs per build, so only input already at 11025 Hz is bit-exact; AcoustID tolerates the rest.
 */
class FingerprintStream(private val sampleRate: Int, private val channels: Int) {
    private val chroma = Chromaprint()
    private val ratio = sampleRate.toDouble() / Chromaprint.SAMPLE_RATE
    private val cutoff = min(1.0, 0.9 / ratio) // fraction of the input Nyquist
    private val halfWidth = (HALF_TAPS / cutoff)
    private val kernel = FloatArray((halfWidth * PHASES).toInt() + 2) { // kernel[|x| * PHASES]
        val x = it.toDouble() / PHASES
        val arg = Math.PI * cutoff * x
        val sinc = if (x == 0.0) 1.0 else sin(arg) / arg
        (cutoff * sinc * (0.5 + 0.5 * kotlin.math.cos(PI * x / halfWidth))).toFloat()
    }

    private var mono = FloatArray(0) // pending input, index 0 is input sample [base]
    private var monoSize = 0
    private var base = 0L
    private var outIndex = 0L
    private val shorts = ShortArray(CHUNK)

    /** Interleaved 16-bit PCM, [frames] frames. */
    fun addPcm16(data: ShortArray, frames: Int) = addMono(FloatArray(frames) { f ->
        var sum = 0
        for (c in 0 until channels) sum += data[f * channels + c]
        sum.toFloat() / channels
    })

    /** Interleaved float PCM in -1..1, [frames] frames. */
    fun addPcmFloat(data: FloatArray, frames: Int) = addMono(FloatArray(frames) { f ->
        var sum = 0f
        for (c in 0 until channels) sum += data[f * channels + c]
        sum / channels * 32767f
    })

    private fun addMono(samples: FloatArray) {
        if (sampleRate == Chromaprint.SAMPLE_RATE) {
            var i = 0
            while (i < samples.size) {
                val n = min(CHUNK, samples.size - i)
                for (k in 0 until n) shorts[k] = Math.round(samples[i + k]).coerceIn(-32768, 32767).toShort()
                chroma.feed(shorts, n)
                i += n
            }
            return
        }
        if (monoSize + samples.size > mono.size) mono = mono.copyOf(maxOf(mono.size * 2, monoSize + samples.size))
        samples.copyInto(mono, monoSize)
        monoSize += samples.size
        resample()
    }

    private fun resample() {
        var n = 0
        while (true) {
            val centre = outIndex * ratio
            if (centre + halfWidth >= base + monoSize) break
            var acc = 0.0
            for (i in ceil(centre - halfWidth).toLong()..floor(centre + halfWidth).toLong()) {
                if (i < base) continue // before the start: silence
                val pos = Math.abs(i - centre) * PHASES
                val k = pos.toInt()
                val w = kernel[k] + (kernel[k + 1] - kernel[k]) * (pos - k).toFloat()
                acc += w * mono[(i - base).toInt()]
            }
            shorts[n++] = Math.round(acc).coerceIn(-32768, 32767).toShort()
            outIndex++
            if (n == CHUNK) { chroma.feed(shorts, n); n = 0 }
        }
        if (n > 0) chroma.feed(shorts, n)
        // Drop input no later output can reach.
        val keepFrom = (floor(outIndex * ratio - halfWidth).toLong() - 1).coerceAtLeast(base)
        val drop = (keepFrom - base).toInt()
        if (drop > 0) {
            mono.copyInto(mono, 0, drop, monoSize)
            monoSize -= drop
            base += drop
        }
    }

    internal val raw: IntArray get() = chroma.fingerprint

    /** The compressed fingerprint of everything added so far, or null when it was too short for even one item. */
    fun result(): String? = chroma.fingerprint.takeIf { it.isNotEmpty() }?.let(Chromaprint::encode)

    private companion object {
        const val HALF_TAPS = 16.0 // zero crossings of the sinc on each side
        const val PHASES = 256 // kernel samples per input sample
        const val CHUNK = 8192
    }
}
