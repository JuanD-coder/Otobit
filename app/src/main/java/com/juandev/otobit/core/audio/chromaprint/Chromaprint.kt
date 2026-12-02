package com.juandev.otobit.core.audio.chromaprint

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin port of Chromaprint's default algorithm (TEST2, algorithm 1), bit-exact with fpcalc for
 * 11025 Hz mono input. Ported from https://github.com/acoustid/chromaprint (MIT License,
 * Copyright (C) 2010-2016 Lukas Lalinsky): fingerprinter_configuration.cpp, fft.cpp, chroma.cpp,
 * chroma_filter.cpp, chroma_normalizer.h, rolling_integral_image.h, filter_utils.h, quantizer.h,
 * fingerprint_calculator.cpp, fingerprint_compressor.cpp and base64.h.
 *
 * Feed 16-bit samples with [feed]; [fingerprint] is the raw list of 32-bit subfingerprints.
 */
class Chromaprint {
    private val window = FloatArray(FRAME) { (1.0 / 32767 * (0.54 - 0.46 * cos(it * 2.0 * PI / (FRAME - 1)))).toFloat() }
    private val ring = ShortArray(FRAME)
    private var total = 0L
    private val re = DoubleArray(FRAME)
    private val im = DoubleArray(FRAME)

    private val chromaHistory = Array(FILTER_COEFFS.size) { DoubleArray(BANDS) }
    private var chromaRows = 0

    // Integral image over the last MAX_ROWS rows of (time x 12 chroma bins), as RollingIntegralImage.
    private val image = Array(MAX_ROWS) { DoubleArray(BANDS) }
    private var imageRows = 0
    private val out = ArrayList<Int>()

    val fingerprint: IntArray get() = out.toIntArray()

    fun feed(samples: ShortArray, length: Int = samples.size) {
        for (i in 0 until length) {
            ring[(total % FRAME).toInt()] = samples[i]
            total++
            if (total >= FRAME && (total - FRAME) % INCREMENT == 0L) frame()
        }
    }

    private fun frame() {
        val start = (total % FRAME).toInt() // oldest sample of the last FRAME
        for (i in 0 until FRAME) {
            re[i] = (ring[(start + i) % FRAME] * window[i]).toDouble() // float product, as fpcalc's float FFT input
            im[i] = 0.0
        }
        fft(re, im)
        val chroma = DoubleArray(BANDS)
        for (i in MIN_INDEX until MAX_INDEX) chroma[NOTES[i].toInt()] += re[i] * re[i] + im[i] * im[i]
        chromaFilter(chroma)
    }

    private fun chromaFilter(features: DoubleArray) {
        chromaHistory[chromaRows % FILTER_COEFFS.size] = features
        chromaRows++
        if (chromaRows < FILTER_COEFFS.size) return
        val result = DoubleArray(BANDS)
        for (i in 0 until BANDS) for (j in FILTER_COEFFS.indices) {
            result[i] += chromaHistory[(chromaRows - FILTER_COEFFS.size + j) % FILTER_COEFFS.size][i] * FILTER_COEFFS[j]
        }
        normalize(result)
        addRow(result)
    }

    private fun normalize(v: DoubleArray) {
        var squares = 0.0
        for (x in v) squares += x * x
        val norm = if (squares > 0) sqrt(squares) else 0.0
        if (norm < 0.01) v.fill(0.0) else for (i in v.indices) v[i] /= norm
    }

    private fun addRow(row: DoubleArray) {
        val cur = image[imageRows % MAX_ROWS]
        var sum = 0.0
        for (c in 0 until BANDS) { sum += row[c]; cur[c] = sum }
        if (imageRows > 0) {
            val last = image[(imageRows - 1) % MAX_ROWS]
            for (c in 0 until BANDS) cur[c] = last[c] + cur[c]
        }
        imageRows++
        if (imageRows >= MAX_FILTER_WIDTH) out.add(subfingerprint(imageRows - MAX_FILTER_WIDTH))
    }

    private fun area(r1: Int, c1: Int, r2: Int, c2: Int): Double {
        if (r1 == r2 || c1 == c2) return 0.0
        val row2 = image[(r2 - 1) % MAX_ROWS]
        if (r1 == 0) return if (c1 == 0) row2[c2 - 1] else row2[c2 - 1] - row2[c1 - 1]
        val row1 = image[(r1 - 1) % MAX_ROWS]
        return if (c1 == 0) row2[c2 - 1] - row1[c2 - 1] else row2[c2 - 1] - row1[c2 - 1] - row2[c1 - 1] + row1[c1 - 1]
    }

    private fun subfingerprint(x: Int): Int {
        var bits = 0
        for (c in CLASSIFIERS) {
            val v = c.apply(x)
            val q = if (v < c.t1) (if (v < c.t0) 0 else 1) else (if (v < c.t2) 2 else 3)
            bits = (bits shl 2) or GRAY[q]
        }
        return bits
    }

    private fun log(a: Double, b: Double) = ln((1.0 + a) / (1.0 + b))

    /** Filter(type, y, height, width) of the reference, applied at time offset x. */
    private inner class Classifier(
        val type: Int, val y: Int, val h: Int, val w: Int, val t0: Double, val t1: Double, val t2: Double,
    ) {
        fun apply(x: Int): Double {
            val w2 = w / 2; val h2 = h / 2; val w3 = w / 3; val h3 = h / 3
            return when (type) {
                0 -> log(area(x, y, x + w, y + h), 0.0)
                1 -> log(area(x, y + h2, x + w, y + h), area(x, y, x + w, y + h2))
                2 -> log(area(x + w2, y, x + w, y + h), area(x, y, x + w2, y + h))
                3 -> log(
                    area(x, y + h2, x + w2, y + h) + area(x + w2, y, x + w, y + h2),
                    area(x, y, x + w2, y + h2) + area(x + w2, y + h2, x + w, y + h),
                )
                4 -> log(
                    area(x, y + h3, x + w, y + 2 * h3),
                    area(x, y, x + w, y + h3) + area(x, y + 2 * h3, x + w, y + h),
                )
                else -> log(
                    area(x + w3, y, x + 2 * w3, y + h),
                    area(x, y, x + w3, y + h) + area(x + 2 * w3, y, x + w, y + h),
                )
            }
        }
    }

    private val CLASSIFIERS = listOf(
        Classifier(0, 4, 3, 15, 1.98215, 2.35817, 2.63523),
        Classifier(4, 4, 6, 15, -1.03809, -0.651211, -0.282167),
        Classifier(1, 0, 4, 16, -0.298702, 0.119262, 0.558497),
        Classifier(3, 8, 2, 12, -0.105439, 0.0153946, 0.135898),
        Classifier(3, 4, 4, 8, -0.142891, 0.0258736, 0.200632),
        Classifier(4, 0, 3, 5, -0.826319, -0.590612, -0.368214),
        Classifier(1, 2, 2, 9, -0.557409, -0.233035, 0.0534525),
        Classifier(2, 7, 3, 4, -0.0646826, 0.00620476, 0.0784847),
        Classifier(2, 6, 2, 16, -0.192387, -0.029699, 0.215855),
        Classifier(2, 1, 3, 2, -0.0397818, -0.00568076, 0.0292026),
        Classifier(5, 10, 1, 15, -0.53823, -0.369934, -0.190235),
        Classifier(3, 6, 2, 10, -0.124877, 0.0296483, 0.139239),
        Classifier(2, 1, 1, 14, -0.101475, 0.0225617, 0.231971),
        Classifier(3, 5, 6, 4, -0.0799915, -0.00729616, 0.063262),
        Classifier(1, 9, 2, 12, -0.272556, 0.019424, 0.302559),
        Classifier(3, 4, 2, 14, -0.164292, -0.0321188, 0.0846339),
    )

    companion object {
        const val SAMPLE_RATE = 11025
        const val ALGORITHM = 1
        private const val FRAME = 4096
        private const val INCREMENT = FRAME / 3
        private const val BANDS = 12
        private const val MAX_FILTER_WIDTH = 16
        private const val MAX_ROWS = 257
        private val FILTER_COEFFS = doubleArrayOf(0.25, 0.75, 1.0, 0.75, 0.25)
        private val GRAY = intArrayOf(0, 1, 3, 2)
        private const val MIN_INDEX = 10 // round(28 Hz * 4096 / 11025)
        private const val MAX_INDEX = 1308 // round(3520 Hz * 4096 / 11025), exclusive

        /** Chroma bin of every FFT index: (char)(12 * frac(log2(freq / (440 / 16)))). */
        private val NOTES = ByteArray(FRAME).also {
            for (i in MIN_INDEX until MAX_INDEX) {
                val octave = ln(i.toDouble() * SAMPLE_RATE / FRAME / (440.0 / 16.0)) / ln(2.0)
                it[i] = (BANDS * (octave - floor(octave))).toInt().toByte()
            }
        }

        private val COS = DoubleArray(FRAME / 2) { cos(2 * PI * it / FRAME) }
        private val SIN = DoubleArray(FRAME / 2) { -sin(2 * PI * it / FRAME) }

        /** In-place radix-2 complex FFT of size [FRAME]. */
        internal fun fft(re: DoubleArray, im: DoubleArray) {
            val n = re.size
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                j = j xor bit
                if (i < j) { re[i] = re[j].also { re[j] = re[i] }; im[i] = im[j].also { im[j] = im[i] } }
            }
            var len = 2
            while (len <= n) {
                val step = n / len
                for (i in 0 until n step len) for (k in 0 until len / 2) {
                    val wr = COS[k * step]; val wi = SIN[k * step]
                    val a = i + k; val b = a + len / 2
                    val tr = re[b] * wr - im[b] * wi; val ti = re[b] * wi + im[b] * wr
                    re[b] = re[a] - tr; im[b] = im[a] - ti
                    re[a] += tr; im[a] += ti
                }
                len = len shl 1
            }
        }

        /** The compressed fingerprint of fpcalc: header, 3-bit values, 5-bit exceptions, URL-safe Base64 without padding. */
        fun encode(fp: IntArray): String {
            val normal = ArrayList<Int>()
            val exceptional = ArrayList<Int>()
            fun process(value: Int) {
                var x = value
                var bit = 1; var last = 0
                while (x != 0) {
                    if (x and 1 != 0) {
                        val v = bit - last
                        if (v >= 7) { normal.add(7); exceptional.add(v - 7) } else normal.add(v)
                        last = bit
                    }
                    x = x ushr 1; bit++
                }
                normal.add(0)
            }
            fp.forEachIndexed { i, v -> process(if (i == 0) v else v xor fp[i - 1]) }
            val head = byteArrayOf(ALGORITHM.toByte(), (fp.size shr 16).toByte(), (fp.size shr 8).toByte(), fp.size.toByte())
            return base64(head + pack(normal, 3) + pack(exceptional, 5))
        }

        /** Undoes [encode]; null for anything that isn't one of its fingerprints. The text may come from a file of someone else. */
        fun decode(text: String): IntArray? {
            val data = unbase64(text) ?: return null
            if (data.size < 4 || data[0].toInt() != ALGORITHM) return null
            val size = (data[1].toInt() and 255 shl 16) or (data[2].toInt() and 255 shl 8) or (data[3].toInt() and 255)
            // Every value takes three bits or more.
            if (size == 0 || size * 3L > (data.size - 4) * 8L) return null
            fun bits(start: Int, index: Int, width: Int): Int? {
                var v = 0
                for (b in 0 until width) {
                    val pos = index * width + b
                    val byte = data.getOrNull(start + (pos shr 3))?.toInt() ?: return null
                    v = v or ((byte shr (pos and 7) and 1) shl b)
                }
                return v
            }
            val normal = ArrayList<Int>()
            var ends = 0
            while (ends < size) {
                val v = bits(4, normal.size, 3) ?: return null
                normal.add(v)
                if (v == 0) ends++
            }
            val exceptions = 4 + (normal.size * 3 + 7) / 8
            val out = IntArray(size)
            var at = 0
            var bit = 0
            var taken = 0
            for (v in normal) {
                if (v == 0) {
                    if (at > 0) out[at] = out[at] xor out[at - 1]
                    at++; bit = 0
                    continue
                }
                bit += if (v == 7) 7 + (bits(exceptions, taken++, 5) ?: return null) else v
                if (bit > 32) return null
                out[at] = out[at] or (1 shl (bit - 1))
            }
            return out
        }

        /** How much two sounds are the same, 0..1 (about half for two that have nothing in common), wherever each one starts. */
        fun similarity(a: IntArray, b: IntArray): Double {
            var best = 0.0
            for (shift in -MAX_SHIFT..MAX_SHIFT) {
                val from = maxOf(0, -shift)
                val until = minOf(a.size, b.size - shift)
                if (until - from < MIN_OVERLAP) continue
                var wrong = 0L
                for (i in from until until) wrong += Integer.bitCount(a[i] xor b[i + shift])
                best = maxOf(best, 1.0 - wrong / (32.0 * (until - from)))
            }
            return best
        }

        private const val MAX_SHIFT = 60 // about 7 seconds
        private const val MIN_OVERLAP = 80 // about 10 seconds

        private fun unbase64(text: String): ByteArray? {
            val values = text.map { c -> B64.indexOf(c).also { if (it < 0) return null } }
            if (values.size % 4 == 1) return null
            return ByteArray(values.size * 6 / 8) { i ->
                val bit = i * 8
                val k = bit / 6
                val pair = (values[k] shl 6) or values[k + 1]
                (pair shr (4 - bit % 6)).toByte()
            }
        }

        /** Little-endian bit packing, [bits] per value, as PackInt3Array / PackInt5Array. */
        private fun pack(values: List<Int>, bits: Int): ByteArray {
            val out = ByteArray((values.size * bits + 7) / 8)
            var pos = 0
            for (v in values) for (b in 0 until bits) {
                if (v shr b and 1 != 0) out[pos shr 3] = (out[pos shr 3].toInt() or (1 shl (pos and 7))).toByte()
                pos++
            }
            return out
        }

        private const val B64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        private fun base64(data: ByteArray): String {
            val sb = StringBuilder()
            var i = 0
            while (i < data.size) {
                val b0 = data[i].toInt() and 255
                val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 255 else 0
                val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 255 else 0
                sb.append(B64[b0 shr 2]).append(B64[((b0 shl 4) or (b1 shr 4)) and 63])
                if (i + 1 < data.size) sb.append(B64[((b1 shl 2) or (b2 shr 6)) and 63])
                if (i + 2 < data.size) sb.append(B64[b2 and 63])
                i += 3
            }
            return sb.toString()
        }
    }
}
