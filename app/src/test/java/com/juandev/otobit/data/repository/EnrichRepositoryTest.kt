package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.MetadataIds
import com.juandev.otobit.data.remote.CoverArtChecker
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.FakeWeb
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.data.remote.resource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class EnrichRepositoryTest {
    private fun repo(web: FakeWeb) =
        MetadataSearchRepositoryImpl(MusicBrainzClient(web.http, { 0L }, {}), DeezerClient(web.http), CoverArtChecker(web.http), com.juandev.otobit.presentation.fakeSpotifyClient(web.http), com.juandev.otobit.data.remote.ITunesClient(web.http))

    private val mb = MetadataCandidate(
        title = "恋人と雨雲", artist = "Lamp", album = "東京ユウトピア通信", year = 2011,
        ids = MetadataIds(recording = "57564ecf-1f7e-4b92-ac0a-1503e98cb1e6", release = "aa81e8ae-68be-4445-b392-4d31e0ea61ae"),
    )
    private val dz = MetadataCandidate(
        title = "Yume Utsutsu", artist = "Lamp", source = "deezer", ids = MetadataIds(deezerTrack = 499360512, deezerAlbum = 63464932),
    )

    @Test fun musicBrainzReleaseIsFetchedOnceThenServedFromTheSessionCache() = runTest {
        val web = FakeWeb(mapOf("musicbrainz.org/ws/2/release/" to (200 to resource("musicbrainz_release.json"))))
        val r = repo(web)
        val first = r.enrich(mb)
        val second = r.enrich(mb)
        assertEquals(1, web.requests.size)
        assertEquals(first, second)
        assertEquals(8, first.trackNumber)
        assertTrue(web.requests.single().url.toString().contains("inc=recordings+artist-credits+genres+labels+release-groups"))
        assertEquals("Otobit/1.0 ( https://github.com/JuanD-coder )", web.requests.single().header("User-Agent"))
    }

    @Test fun deezerEnrichmentUsesTrackAndAlbumRequests() = runTest {
        val web = FakeWeb(mapOf("track/499360512" to (200 to resource("deezer_track_detail.json")), "album/63464932" to (200 to resource("deezer_album_detail.json"))))
        val e = repo(web).enrich(dz)
        assertEquals(5, e.trackNumber); assertEquals("Pop", e.genre)
        assertEquals(2, web.requests.size)
    }

    @Test fun anAlbumFailureStillKeepsTheTrackDetails() = runTest {
        val web = FakeWeb(mapOf("track/499360512" to (200 to resource("deezer_track_detail.json"))))
        val e = repo(web).enrich(dz)
        assertEquals(5, e.trackNumber); assertEquals(1, e.discNumber)
    }

    @Test fun offlineThrowsIOExceptionAndIsNotCached() {
        val offline = FakeWeb(emptyMap())
        assertThrows(IOException::class.java) { kotlinx.coroutines.test.runTest { repo(offline).enrich(mb) } }
        assertThrows(IOException::class.java) { kotlinx.coroutines.test.runTest { repo(offline).enrich(dz) } }
    }

    @Test fun aCandidateWithNothingToLookUpIsReturnedAsIs() = runTest {
        val web = FakeWeb(emptyMap())
        val bare = MetadataCandidate(title = "T", artist = "A")
        assertEquals(bare, repo(web).enrich(bare))
        assertFalse(web.requests.isNotEmpty())
    }
}
