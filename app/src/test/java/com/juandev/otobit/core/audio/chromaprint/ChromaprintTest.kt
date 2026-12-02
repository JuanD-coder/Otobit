package com.juandev.otobit.core.audio.chromaprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromaprintTest {
    private fun fingerprintOf(samples: ShortArray) = Chromaprint().also { it.feed(samples) }.fingerprint

    /** Expected values: `fpcalc -plain` 1.6.2 (Windows release) on the WAV files TestSignals writes (35 s, 11025 Hz mono). */
    private val expected = listOf(
        "AQABBYmSaEkST8JxHMPRf8CJRwdzHMBx-AVqI-fxg9PxecP0wz9-XDl-HEbd4EY45hDjXMh_nD9-HPjxEMVPPMQRqpoHHd-BH8eBHcU_4FHA2McBHMfho8d35AGn43uGXehp-HiO7zgOl8EtIYea5jpywhyrDsdx_PjxosePS8c5hKoLHT-O4ziGHv-AE48O5jiAH_ALdPORg5OOH_eG6Q58_Lhy_Dj845SS4Mj7QxVz5Ffh8_hx_Phx9MNxuniGsHKh4jvw4ziwo_gHPAoY-ziA4zh89Phy5OB0fM-wC81pHM_xHcfhMjoqSwh_yM2FNOLx8cWP48fxo8eH45GMfKjqDjp-HMcD7Cj-ASceHcxxAD_gF-jmIwcnHT9uZZhu-HiO7_gB_7iU4EXiHrFzwbuK8_hxHD-OfvhwGg_C14N6fMdxHAd29MOBRwFjHwdwHIePHqSQVAAho5woClCEpWNAGOMIQhoFDAQDDAgnQbKUCcMkQkgrxChAwIkClhLWcCc0sUYRjFBAgAjnQrJGUM0EQoY4BJNCiAKEjHIEKoWwQ5QJ4whC2hIFFBCIEAWgkyBZIyhliCGEtEKMAgScKGApQQ13QgtxFMHIEqABMcBZdxhLQHlmGHEIJsQoQMgoR6BSCDtEmTCMIKSJQgADxqCToCVAqUEMIIRgUohhioATBSwF",
        "AQABBYmkSEmiTMUeFDyeH8cf5A-OA1eKf_hxJyQOHT8ufD_Oo8dT5Ehu_AWeHncO4-h9RMrxHGZOPDh-PMCeBhdlMKETCz2KKejQ-Phx_Dhw7EEN4jl-GX-Q48KB41Y0PD6OP4SO5_jxBw8-9HgK3fhx3MfTHA169MeUB_lhJsdx4DmO3bgypWidJ2DyHDAGi_hx_MSBH3tQED-eH3-QH8cD4EpxZ8eJP0iOPMfxRzj-occL3cQP_Hj8o2iO_pjyIIeZHD8OPMdxY1amFK3zBM1zgMLQiKiO48QP_NiDgvjx_PiDHzkeAFeKOztO_EFy5DmOX_iO80OPF7qJHzje_OjRHP0x5UEOL8lxHQee4zjmTSnuB_4DosGERgsqHseJHzj2oAaBP8cfHHnwALhS3Nlx4k6Q_MjxHL_wHeeHHi-SE3kOHG9-HD5--IgeNFNQJs_wAj8eYN-Kx4d_gAmKyUHTAyEBEoAJDVzLDmgEmHuMHQEI9eAjp4gh0iphEXLkVUUFURSAVoXpAiigmFCrdcYQCMA1xiwHBF2QHDXFEMmUo0ZR8yqiggAEgHdVmGQEYAAJJrRwKzuAAXCLMQ4MsVYkRwklBCjlqKcIuoooAgh4VypBRgAGkGCCC7ayAxgAtxjjwkDirEiOmkOAUcpRTwl0FVFqhALWlUq4EAgwwdXKDmCAsGKMCwOJs6Iqag4BUFFHtSNVUUKEEhY",
        "AQABBUmSREwSRZGKYDh-HMcJ96h_HMdx1B9-_EB_HEd95OQhFscj9MdxCHsCKUZw4IcP3zhw9Pjx4QzyddAeXDjy4sBx4CwOf0cJHniO00j2HikugMfx4wd-FMdx5Dl0oVWWB9_BI_pxAHjgHkd9_Hh64Ed4P3AHGYdx-MR36EFw9KKEHwdeTM_BHxZ-hEeC4_7R4zB6HEdeXNGgPbhwPvgR4MeBHz98lMdx3DnyHsl6GBfw4_jx4ziK48iPMzn0ok3CBzxyDMBxnIeLnseHBz-uCD_CHwm14Thw_MWHL_xwXEGv4Djyr1CuHJqDIwOB4wcOXAeD5Mhb3OgVvAePH4cPHDfgr_CP4sDxD3kHbUiP4_hxgsePg-hx4kDuQ0qj4dEOHjmGA8dX_HD3oudxPLiO70D4wx2OC2GZRUIBIZdVC0khgUJaAGG5EFYKIcRSYDKstFOSOVKKfFA4whATwnEogmEEVAabAAApBwVMynKnFEFKAIWcEIQjJiwCDDAxmBUGWMccoxgyJywgBkZhHfJMGqEEcw5BEQwjsjJliSDAuJkUIAwpixCjwriFnEECYOuYhUAYJ6cAkynFHRTEKbKIJcgRWQXlUg4KtWHENDAIEsYNORRSRCAlEZLCCAU",
    )

    @Test fun matchesFpcalcBitForBit() {
        TestSignals.dumpIfRequested()
        (0..2).forEach { kind ->
            assertEquals("signal $kind", expected[kind], Chromaprint.encode(fingerprintOf(TestSignals.signal(kind))))
        }
    }

    @Test fun anyChunkingGivesTheSameFingerprint() {
        val s = TestSignals.signal(0, seconds = 12)
        val chunked = Chromaprint().also { c -> s.toList().chunked(1001).forEach { c.feed(it.toShortArray()) } }
        assertTrue(fingerprintOf(s).contentEquals(chunked.fingerprint))
    }

    @Test fun silenceAndTooShortInputGiveNoFingerprint() {
        assertEquals(0, fingerprintOf(ShortArray(2000)).size)
        assertTrue(fingerprintOf(ShortArray(11025 * 5)).all { it == fingerprintOf(ShortArray(11025 * 5)).first() })
    }

    @Test fun fftOfAPureToneHasOneBin() {
        val re = DoubleArray(4096) { Math.cos(2 * Math.PI * 64 * it / 4096) }
        val im = DoubleArray(4096)
        Chromaprint.fft(re, im)
        val peak = (0 until 2048).maxByOrNull { re[it] * re[it] + im[it] * im[it] }
        assertEquals(64, peak)
        assertEquals(2048.0, re[64], 1e-6)
    }

    // Reference vectors from chromaprint's tests/test_fingerprint_compressor.cpp: [algorithm, size(3 bytes), packed data].
    @Test fun compressorMatchesTheReferenceVectors() {
        fun bytes(fp: IntArray) = java.util.Base64.getUrlDecoder().decode(Chromaprint.encode(fp))
        assertEquals(listOf<Byte>(1, 0, 0, 1, 1), bytes(intArrayOf(1)).toList())
        assertEquals(listOf<Byte>(1, 0, 0, 1, 73, 0), bytes(intArrayOf(7)).toList())
        assertEquals(listOf<Byte>(1, 0, 0, 1, 7, 0), bytes(intArrayOf(1 shl 6)).toList())
        assertEquals(listOf<Byte>(1, 0, 0, 1, 7, 2), bytes(intArrayOf(1 shl 8)).toList())
        assertEquals(listOf<Byte>(1, 0, 0, 2, 65, 0), bytes(intArrayOf(1, 0)).toList())
        assertEquals(listOf<Byte>(1, 0, 0, 2, 1, 0), bytes(intArrayOf(1, 1)).toList())
    }
}
