package com.juandev.otobit.presentation.screens.player

import com.juandev.otobit.domain.model.LyricsCandidate
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsSearchTest {
    private fun result(synced: String?, plain: String?) = LyricsCandidate(1, "t", "a", "", 100.0, synced, plain, false)

    @Test fun lengthDifference_saysHowFarTheResultIsFromTheSong() {
        assertEquals("Same length", lengthDifference(200.4, 200_000))
        assertEquals("12 s longer", lengthDifference(212.0, 200_000))
        assertEquals("5 s shorter", lengthDifference(195.0, 200_000))
        assertEquals("03:20", lengthDifference(200.0, 0))
    }

    @Test fun preview_isTheFirstLinesWithWords_withoutTimes() {
        assertEquals(listOf("one", "two"), lyricsPreview(result("[00:01.00] one\n[00:02.00]\n[00:03.00] two", null)))
        assertEquals((1..6).map { "line $it" }, lyricsPreview(result(null, (1..9).joinToString("\n\n") { "line $it" })))
    }
}
