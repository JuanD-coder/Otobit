package com.juandev.otobit.core.metadata

import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.FakeWeb
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.data.remote.resource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EnrichmentTest {
    private val rec = "57564ecf-1f7e-4b92-ac0a-1503e98cb1e6"
    private val rel = "aa81e8ae-68be-4445-b392-4d31e0ea61ae"
    private val base = MetadataCandidate(
        title = "恋人と雨雲", artist = "Lamp", album = "東京ユウトピア通信", year = 2011, genre = "city pop",
        ids = MetadataIds(recording = rec, release = rel),
    )

    private suspend fun mbDetail(json: String): MbReleaseDetail =
        MusicBrainzClient(FakeWeb(mapOf("musicbrainz.org" to (200 to json))).http, { 0L }, {}).release(rel)

    @Test fun realReleaseGivesDiscTrackTotalsAlbumArtistLabelAndType() = runTest {
        val e = base.enrichedWith(mbDetail(resource("musicbrainz_release.json")))
        assertEquals(1, e.discNumber); assertEquals(8, e.trackNumber)
        assertEquals(8, e.totalTracks); assertEquals(1, e.totalDiscs)
        assertEquals("Lamp", e.albumArtist); assertEquals("P.S.C", e.label); assertEquals("Album", e.releaseType)
        assertEquals(2011, e.year)
        assertTrue(e.enriched)
        // This release has no genres at all: the recording's tag stays.
        assertEquals("city pop", e.genre)
        // Without a recording tag the artist's own top genre is the last resort.
        assertEquals("bossa nova", base.copy(genre = null).enrichedWith(mbDetail(resource("musicbrainz_release.json"))).genre)
    }

    private fun release(medium: String, genres: String = "[]", groupGenres: String = "[]", date: String = "2011-02-09", groupFirst: String = "2011-02-09") = """
        {"id":"$rel","title":"T","date":"$date","genres":$genres,
         "artist-credit":[{"name":"Lamp","joinphrase":" & ","artist":{"id":"a"}},{"name":"Friend","joinphrase":"","artist":{"id":"b"}}],
         "label-info":[{"label":null},{"label":{"name":"Lbl"}}],
         "release-group":{"id":"g","primary-type":"EP","first-release-date":"$groupFirst","genres":$groupGenres},
         "media":[$medium]}""".trimIndent()

    private val twoDiscs = """
        {"position":1,"track-count":2,"tracks":[{"position":1,"number":"1","recording":{"id":"x"}},{"position":2,"number":"2","recording":{"id":"y"}}]},
        {"position":2,"track-count":3,"tracks":[{"position":1,"number":"1","recording":{"id":"z"}},{"position":3,"number":"B3","recording":{"id":"$rec"}}]}"""

    @Test fun theRecordingIsFoundOnTheRightDiscAndAlbumArtistIsTheJoinedCredit() = runTest {
        val e = base.enrichedWith(mbDetail(release(twoDiscs)))
        assertEquals(2, e.discNumber); assertEquals(3, e.trackNumber)
        assertEquals(3, e.totalTracks); assertEquals(2, e.totalDiscs)
        assertEquals("Lamp & Friend", e.albumArtist); assertEquals("EP", e.releaseType); assertEquals("Lbl", e.label)
    }

    @Test fun releaseGenresWinByCountThenGroupGenresThenTheRecordingTag() = runTest {
        val fromRelease = release(twoDiscs, genres = """[{"name":"jazz","count":1},{"name":"bossa nova","count":5}]""", groupGenres = """[{"name":"pop","count":9}]""")
        assertEquals("bossa nova", base.enrichedWith(mbDetail(fromRelease)).genre)
        val fromGroup = release(twoDiscs, groupGenres = """[{"name":"pop","count":2},{"name":"shibuya-kei","count":4}]""")
        assertEquals("shibuya-kei", base.enrichedWith(mbDetail(fromGroup)).genre)
        assertEquals("city pop", base.enrichedWith(mbDetail(release(twoDiscs))).genre)
    }

    @Test fun yearIsTheEarliestOfCandidateReleaseAndGroupFirstReleaseDate() = runTest {
        assertEquals(2008, base.enrichedWith(mbDetail(release(twoDiscs, groupFirst = "2008-10-02"))).year)
        assertEquals(2011, base.copy(year = null).enrichedWith(mbDetail(release(twoDiscs, date = "2011", groupFirst = ""))).year)
    }

    @Test fun anUnmatchedRecordingKeepsTheSearchTrackAndDisc() = runTest {
        val e = base.copy(trackNumber = 4, discNumber = 1, ids = base.ids.copy(recording = "nope")).enrichedWith(mbDetail(release(twoDiscs)))
        assertEquals(4, e.trackNumber); assertEquals(1, e.discNumber); assertNull(e.totalTracks)
        assertEquals("Lamp & Friend", e.albumArtist)
    }

    @Test fun deezerTrackAndAlbumGiveDiscTrackGenreYearLabelAndType() = runTest {
        val web = FakeWeb(mapOf("track/499360512" to (200 to resource("deezer_track_detail.json")), "album/63464932" to (200 to resource("deezer_album_detail.json"))))
        val dz = DeezerClient(web.http)
        val c = MetadataCandidate(title = "Yume Utsutsu", artist = "Lamp", album = "Lamp Genso", source = "deezer", ids = MetadataIds(deezerTrack = 499360512, deezerAlbum = 63464932))
        val e = c.enrichedWith(dz.trackDetail(499360512), dz.albumDetail(63464932))
        assertEquals(1, e.discNumber); assertEquals(5, e.trackNumber); assertEquals(11, e.totalTracks)
        assertEquals("Pop", e.genre); assertEquals(2008, e.year); assertEquals("In The Garden Records", e.label)
        assertEquals("Album", e.releaseType); assertEquals("Lamp", e.albumArtist)
        assertEquals("JPG100800130", dz.trackDetail(499360512).isrc)
    }

    @Test fun deezerEpAndMissingAlbumDegradeGracefully() {
        val c = MetadataCandidate(title = "T", artist = "A", source = "deezer", year = 2010)
        val e = c.enrichedWith(DzTrackDetail(1, 2, 3, "2009-05-01", null), null)
        assertEquals(2, e.discNumber); assertEquals(3, e.trackNumber); assertEquals(2009, e.year); assertNull(e.genre)
        assertEquals("EP", c.enrichedWith(null, DzAlbumDetail(emptyList(), null, null, "ep", null, null)).releaseType)
    }
}
