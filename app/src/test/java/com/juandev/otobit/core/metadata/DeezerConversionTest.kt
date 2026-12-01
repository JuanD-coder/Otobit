package com.juandev.otobit.core.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeezerConversionTest {
    private val track = DzTrack(1, "Yume Utsutsu", 315, "Lamp", 63464932, "Lamp Genso", "big.jpg", "xl.jpg")

    @Test fun convertsATrackToADeezerCandidateWithTheLargeCover() {
        val c = track.toCandidate(year = 2008)
        assertEquals("deezer", c.source)
        assertEquals("Yume Utsutsu", c.title)
        assertEquals("Lamp", c.artist)
        assertEquals("Lamp Genso", c.album)
        assertEquals(2008, c.year)
        assertEquals(315_000L, c.durationMs)
        assertEquals("big.jpg", c.coverUrl)
        assertEquals("xl.jpg", c.coverUrlLarge)
        assertEquals(null, track.toCandidate().year)
    }

    private fun scored(source: String, score: Double) = MetadataCandidate("t", "a", source = source, score = score)

    @Test fun fallbackIsNeededOnlyWhenNothingClearsTheThreshold() {
        assertTrue(needsFallback(emptyList()))
        assertTrue(needsFallback(listOf(scored("musicbrainz", 69.9))))
        assertFalse(needsFallback(listOf(scored("musicbrainz", 40.0), scored("musicbrainz", 70.0))))
    }

    @Test fun mergeOrdersByScoreAndKeepsMusicBrainzFirstOnATie() {
        val merged = mergeFallback(
            listOf(scored("musicbrainz", 50.0), scored("musicbrainz", 30.0)),
            listOf(scored("deezer", 90.0), scored("deezer", 50.0)),
        )
        assertEquals(listOf("deezer" to 90.0, "musicbrainz" to 50.0, "deezer" to 50.0, "musicbrainz" to 30.0), merged.map { it.source to it.score })
    }
}
