package com.juandev.otobit.core.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchStagesTest {
    private fun cand(title: String, artist: String, score: Double = 0.0) = MetadataCandidate(title, artist, score = score)

    @Test fun searchTitleStripsFileNameNoise() {
        assertEquals("Yume Utsutsu", searchTitle("Yume Utsutsu (320kbps) [Official Video]"))
        assertEquals("Song", searchTitle("Song feat. Someone"))
        assertEquals("Song", searchTitle("Song 320 kbps"))
        assertEquals("(Intro)", searchTitle("(Intro)")) // never empty
    }

    @Test fun artistDashTitleIsSplitOnlyWhenTheArtistIsUnknown() {
        val split = splitArtistTitle(queryFrom("03 - Arbol - Yume Utsutsu.mp3", null))!!
        assertEquals("Arbol", split.artist)
        assertEquals("Yume Utsutsu", split.title)
        assertNull(splitArtistTitle(queryFrom("Arbol - Yume Utsutsu", "Arbol")))
        assertNull(splitArtistTitle(queryFrom("Yume Utsutsu", null)))
        assertNull(splitArtistTitle(queryFrom("Self-titled", null))) // no spaced dash
    }

    @Test fun rankingUsesTheBestReadingAndSortsBestFirst() {
        val queries = listOfNotNull(queryFrom("Arbol - Yume Utsutsu", null)).let { it + splitArtistTitle(it.first())!! }
        val ranked = MatchScorer.rank(queries, listOf(cand("Other", "Nobody"), cand("Yume Utsutsu", "Arbol")))
        assertEquals("Yume Utsutsu", ranked.first().title)
        assertTrue(ranked.first().score >= MatchScorer.DEFAULT_THRESHOLD)
        assertEquals(ranked.sortedByDescending { it.score }, ranked)
    }

    @Test fun theSameTitleAndLengthByAnotherArtistIsNeverAutoApplied() {
        val q = MetadataQuery("Funny Bunny", "the pillow", durationMs = 120_000)
        val other = cand("Funny Bunny", "The Blue Birds").copy(durationMs = 120_000)
        val real = cand("Funny Bunny", "the pillows").copy(durationMs = 253_000)
        assertNull(MatchScorer.bestMatch(q, listOf(other)))
        assertEquals("the pillows", MatchScorer.rank(q, listOf(other, real)).first().artist)
        // A collaboration with the artist, and a file without one, still match.
        assertTrue(MatchScorer.score(q.copy(artist = "Queen"), cand("Funny Bunny", "Queen & David Bowie").copy(durationMs = 120_000)) >= MatchScorer.DEFAULT_THRESHOLD)
        assertTrue(MatchScorer.score(q.copy(artist = null), other) >= MatchScorer.DEFAULT_THRESHOLD)
    }

    @Test fun weakResultsAreLabelledAndNeverAutoApplied() {
        val q = MetadataQuery("Yume Utsutsu", "Lamp")
        val weak = listOf(cand("Zzz", "Lamp"), cand("Qqq", "Lamp"))
        val ranked = MatchScorer.rank(q, weak)
        assertTrue(ranked.all { MatchScorer.isWeak(it) })
        assertNull(MatchScorer.bestMatch(q, weak)) // the strict threshold is unchanged
        assertEquals(70.0, MatchScorer.DEFAULT_THRESHOLD, 0.0)
        assertFalse(MatchScorer.isWeak(cand("a", "b", score = 60.0)))
    }
}
