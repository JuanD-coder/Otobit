package com.juandev.otobit.core.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataTest {

    private fun rel(id: String, title: String, date: String?, type: String? = "Album", secondary: List<String> = emptyList(), status: String? = "Official") =
        MbRelease(id, title, date, "JP", status, 10, 3, 1, "rg-$id", type, secondary)

    private fun rec(vararg releases: MbRelease, first: String? = null) =
        MbRecording("rec1", "Song", 200_000, "Lamp", "art1", first, releases.toList(), emptyList(), listOf("city pop", "jazz"))

    @Test
    fun prefersOfficialAlbumOverCompilationAndBootleg() {
        val out = rec(
            rel("comp", "Best Of", "2015-01-01", secondary = listOf("Compilation")),
            rel("boot", "Bootleg", "2001-01-01", status = "Bootleg"),
            rel("single", "Song", "2009-01-01", type = "Single"),
            rel("album", "Album", "2010-05-05"),
        ).toCandidates()
        assertEquals(listOf("Album", "Song", "Best Of"), out.map { it.album })
    }

    @Test
    fun yearIsEarliestDateAndCoverUrlsComeFromTheRelease() {
        val c = rec(rel("album", "Album", "2010-05-05"), first = "2008-02-02").toCandidates().single()
        assertEquals(2008, c.year)
        assertEquals("https://coverartarchive.org/release/album/front-500", c.coverUrl)
        assertEquals("https://coverartarchive.org/release/album/front-1200", c.coverUrlLarge)
        assertEquals("city pop", c.genre)
        assertEquals(3, c.trackNumber)
        assertEquals(MetadataIds("rec1", "album", "rg-album", "art1"), c.ids)
        assertEquals("musicbrainz", c.source)
        assertEquals("https://coverartarchive.org/release-group/g/front-250", CoverArt.releaseGroup("g", 250))
    }

    @Test
    fun recordingWithoutReleasesStillYieldsOneCandidate() {
        val c = rec(first = "2001").toCandidates().single()
        assertEquals("", c.album)
        assertNull(c.coverUrl)
        assertEquals(2001, c.year)
    }

    private fun cand(title: String, artist: String, ms: Long?, album: String = "", rec: String = title) =
        MetadataCandidate(title, artist, album, durationMs = ms, ids = MetadataIds(recording = rec))

    private val q = MetadataQuery("Yume Utsutsu", "Lamp", durationMs = 308_000)

    @Test
    fun exactMatchScoresNearMaximum() {
        assertTrue(MatchScorer.score(q, cand("Yume Utsutsu", "Lamp", 308_000)) >= 99)
    }

    @Test
    fun decorationsAndPunctuationAreIgnored() {
        assertEquals("yumeutsutsu", MatchScorer.normalize("Yume Utsutsu (feat. Someone) [Remastered]"))
        assertEquals("yumeutsutsu", MatchScorer.normalize("YUME-UTSUTSU!"))
        assertEquals("intro", MatchScorer.normalize("(Intro)"))
        assertTrue(MatchScorer.score(q, cand("Yume-Utsutsu (2010 Remaster)", "LAMP", 308_000)) >= 99)
    }

    @Test
    fun durationOffByTwoSecondsBeatsOffByThirty() {
        val near = MatchScorer.score(q, cand("Yume Utsutsu", "Lamp", 310_000))
        val far = MatchScorer.score(q, cand("Yume Utsutsu", "Lamp", 338_000))
        val mid = MatchScorer.score(q, cand("Yume Utsutsu", "Lamp", 316_000))
        assertTrue(near >= 99)
        assertTrue(far < 85 && far >= 75)
        assertTrue(mid in far..near)
    }

    @Test
    fun differentSongByTheSameArtistStaysBelowTheThreshold() {
        assertTrue(MatchScorer.score(q, cand("Totally Another Thing", "Lamp", 250_000)) < MatchScorer.DEFAULT_THRESHOLD)
    }

    @Test
    fun kanjiAliasWithMatchingDurationIsAcceptedButNotWithoutIt() {
        val kq = MetadataQuery("Koibito to Amagumo", "Lamp", durationMs = 408_000)
        val withDuration = MatchScorer.score(kq, cand("恋人と雨雲", "Lamp", 408_000))
        val wrongDuration = MatchScorer.score(kq, cand("恋人と雨雲", "Lamp", 300_000))
        assertTrue(withDuration >= MatchScorer.DEFAULT_THRESHOLD)
        assertTrue(wrongDuration < MatchScorer.DEFAULT_THRESHOLD)
    }

    @Test
    fun kanaTitleMeetsRomanizedCandidate() {
        val kq = MetadataQuery("ゆめうつつ", "Lamp", durationMs = 308_000)
        assertTrue(MatchScorer.score(kq, cand("Yume Utsutsu", "Lamp", 308_000)) >= 95)
    }

    @Test
    fun albumMatchAddsABonusCappedAt100() {
        val aq = q.copy(album = "Album X")
        val withAlbum = MatchScorer.score(aq.copy(durationMs = 340_000), cand("Yume Utsutsu", "Lamp", 308_000, album = "Album X"))
        val without = MatchScorer.score(aq.copy(durationMs = 340_000), cand("Yume Utsutsu", "Lamp", 308_000, album = "Other"))
        assertEquals(5.0, withAlbum - without, 0.001)
        assertEquals(100.0, MatchScorer.score(aq, cand("Yume Utsutsu", "Lamp", 308_000, album = "Album X")), 0.001)
    }

    @Test
    fun missingArtistAndDurationAreLeftOutOfTheScore() {
        assertTrue(MatchScorer.score(MetadataQuery("Yume Utsutsu"), cand("Yume Utsutsu", "Whoever", null)) >= 99)
    }

    @Test
    fun bestMatchNeedsThresholdAndALeadOverOtherRecordings() {
        val good = cand("Yume Utsutsu", "Lamp", 308_000, rec = "a")
        val sameRecordingOtherRelease = good.copy(album = "Comp")
        val rival = cand("Yume Utsutsu", "Lamp", 308_000, rec = "b")
        assertEquals("a", MatchScorer.bestMatch(q, listOf(good, sameRecordingOtherRelease))!!.ids.recording)
        assertNull(MatchScorer.bestMatch(q, listOf(good, rival)))
        assertNull(MatchScorer.bestMatch(q, listOf(cand("Nothing alike", "Someone", 100_000))))
        assertNull(MatchScorer.bestMatch(q, emptyList()))
    }

    @Test
    fun rankSortsBestFirstAndFillsScore() {
        val ranked = MatchScorer.rank(q, listOf(cand("Other", "Zzz", 1_000, rec = "x"), cand("Yume Utsutsu", "Lamp", 308_000, rec = "y")))
        assertEquals("y", ranked.first().ids.recording)
        assertTrue(ranked.first().score > ranked.last().score)
    }

    @Test
    fun queryFromCleansMediaStoreNoise() {
        assertEquals("Yume Utsutsu", queryFrom("01 - Yume Utsutsu.mp3", "Lamp").title)
        assertEquals("Song", queryFrom("Song (Official Video)", "A").title)
        assertEquals("Song", queryFrom("12. Song [Lyrics]", "A").title)
        assertEquals("99 Luftballons", queryFrom("99 Luftballons", "Nena").title)
        assertEquals("my song", queryFrom("my_song", "A").title)
        assertNull(queryFrom("t", "<unknown>").artist)
        assertNull(queryFrom("t", "  ").artist)
        assertNull(queryFrom("t", "A", "<unknown>").album)
        assertNull(queryFrom("t", "A", durationMs = 0).durationMs)
        assertEquals("Lamp", queryFrom("t", " Lamp ").artist)
    }
}
