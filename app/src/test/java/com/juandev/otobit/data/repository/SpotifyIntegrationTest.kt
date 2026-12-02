package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.SpTrack
import com.juandev.otobit.core.metadata.toCandidate
import com.juandev.otobit.data.local.db.ArtistProfileDao
import com.juandev.otobit.data.local.db.ArtistProfileEntity
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.data.remote.CoverArtChecker
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.FakeWeb
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.data.remote.SpotifyAuth
import com.juandev.otobit.data.remote.SpotifyClient
import com.juandev.otobit.data.remote.WikidataClient
import com.juandev.otobit.data.remote.WikipediaClient
import com.juandev.otobit.data.remote.resource
import com.juandev.otobit.domain.repository.SpotifyCredentials
import com.juandev.otobit.presentation.FakeSpotifyCredentials
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody

private class SpDao : ArtistProfileDao {
    val rows = MutableStateFlow<Map<String, ArtistProfileEntity>>(emptyMap())
    override fun observeAll(): Flow<List<ArtistProfileEntity>> = rows.map { it.values.toList() }
    override fun observe(artistKey: String): Flow<ArtistProfileEntity?> = rows.map { it[artistKey] }
    override suspend fun upsert(profile: ArtistProfileEntity) { rows.value = rows.value + (profile.artistKey to profile) }
}

private object NoOverlays : SongMetadataDao {
    override fun observeAll() = flowOf(emptyList<SongMetadataEntity>())
    override fun observe(songId: Long): Flow<SongMetadataEntity?> = flowOf(null)
    override suspend fun get(songId: Long): SongMetadataEntity? = null
    override suspend fun upsert(overlay: SongMetadataEntity) {}
    override suspend fun delete(songId: Long) {}
    override suspend fun setLocked(songId: Long, lockedFields: String) {}
}

class SpotifyIntegrationTest {
    @get:Rule val tmp = TemporaryFolder()

    private val token = "accounts.spotify.com" to (200 to """{"access_token":"fake-token","expires_in":3600}""")
    private val spTracks = "api.spotify.com/v1/search?type=track" to (200 to resource("spotify_track_search.json"))
    private val spArtists = "api.spotify.com/v1/search?type=artist" to (200 to resource("spotify_artist_search.json"))
    private val mbAnswer = "musicbrainz.org" to (200 to resource("musicbrainz_recordings.json"))
    private val dzTracks = "api.deezer.com/search?" to (200 to resource("deezer_track_search.json"))
    private val dzAlbum = "api.deezer.com/album/" to (200 to """{"release_date":"2008-12-03"}""")
    private val creds = SpotifyCredentials("fake-client-id", "fake-client-secret")

    private fun search(connected: Boolean, vararg a: Pair<String, Pair<Int, String>>): Pair<MetadataSearchRepositoryImpl, FakeWeb> {
        val web = FakeWeb(a.toMap())
        val spotify = SpotifyClient(SpotifyAuth(web.http), web.http, FakeSpotifyCredentials(creds.takeIf { connected }))
        return MetadataSearchRepositoryImpl(MusicBrainzClient(web.http, { 0L }, {}), DeezerClient(web.http), CoverArtChecker(web.http), spotify, com.juandev.otobit.data.remote.ITunesClient(web.http)) to web
    }

    private fun spotifyHits(web: FakeWeb) = web.requests.count { it.url.host.endsWith("spotify.com") }

    @Test fun notConnectedMakesNoSpotifyRequestAndKeepsTheDeezerFallback() = runTest {
        val (repo, web) = search(false, token, spTracks, mbAnswer, dzTracks, dzAlbum)
        val found = repo.search("Yume Utsutsu", "Lamp", null, 315_000)
        assertEquals("deezer", found.first().source)
        assertEquals(0, spotifyHits(web))
    }

    @Test fun connectedAddsSpotifyCandidatesWhichBeatMusicBrainzAndSkipTheDeezerFallback() = runTest {
        val (repo, web) = search(true, token, spTracks, mbAnswer, dzTracks, dzAlbum)
        val found = repo.search("Yume Utsutsu", "Lamp", null, 315_000)
        val top = found.first()
        assertEquals("spotify", top.source)
        assertEquals("Lamp, Guest", top.artist)
        assertEquals(2008, top.year)
        assertEquals("https://i.scdn.co/image/ab67616d0000b273fake640", top.coverUrlLarge)
        assertTrue(top.score >= 70.0)
        assertEquals(found.sortedByDescending { it.score }, found)
        assertTrue(found.any { it.source == "spotify" && it.title.endsWith("(Cover)") })
        assertTrue(web.requests.none { it.url.host == "api.deezer.com" })
    }

    @Test fun anInteractive429MeansNoSpotifyResultsAndNoWait() = runTest {
        val (repo, web) = search(true, token, "api.spotify.com" to (429 to "{}"), mbAnswer, dzTracks, dzAlbum)
        val before = testScheduler.currentTime
        val found = repo.search("Yume Utsutsu", "Lamp", null, 315_000)
        assertEquals(0L, testScheduler.currentTime - before)
        assertEquals(1, web.requests.count { it.url.host == "api.spotify.com" })
        assertTrue(found.isNotEmpty())
        assertTrue(found.none { it.source == "spotify" })
    }

    @Test fun spotifyRunsWhileMusicBrainzIsStillAnsweringAndDecryptsOnce() = runTest {
        val spotifySeen = java.util.concurrent.CountDownLatch(1)
        var spotifyStartedDuringMb = false
        val http = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            val r = chain.request()
            val (code, body) = when {
                r.url.host == "accounts.spotify.com" -> 200 to """{"access_token":"fake-token","expires_in":3600}"""
                r.url.host == "api.spotify.com" -> { spotifySeen.countDown(); 200 to resource("spotify_track_search.json") }
                r.url.host == "musicbrainz.org" -> {
                    spotifyStartedDuringMb = spotifySeen.await(3, java.util.concurrent.TimeUnit.SECONDS)
                    200 to resource("musicbrainz_recordings.json")
                }
                r.url.host == "api.deezer.com" -> 200 to resource("deezer_track_search.json")
                else -> throw java.io.IOException("offline")
            }
            okhttp3.Response.Builder().request(r).protocol(okhttp3.Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val store = FakeSpotifyCredentials(creds)
        val repo = MetadataSearchRepositoryImpl(MusicBrainzClient(http, { 0L }, {}), DeezerClient(http), CoverArtChecker(http), SpotifyClient(SpotifyAuth(http), http, store), com.juandev.otobit.data.remote.ITunesClient(http))
        val found = repo.search("Yume Utsutsu", "Lamp", null, 315_000)
        assertTrue(spotifyStartedDuringMb)
        assertEquals("spotify", found.first().source)
        assertEquals(1, store.currentCalls)
    }

    @Test fun aFailingSpotifyKeepsTheOtherSourcesAndAllDownIsAnError() = runTest {
        val (repo, _) = search(true, token, "api.spotify.com" to (500 to "{}"), mbAnswer)
        val found = repo.search("Yume Utsutsu", "Arbol", null, 397_000)
        assertEquals("musicbrainz", found.first().source)
        val (down, _) = search(true)
        try { down.search("Yume Utsutsu", "Lamp", null, 315_000); org.junit.Assert.fail() } catch (e: java.io.IOException) { }
    }

    @Test fun tiesPutMusicBrainzAheadOfSpotifyAheadOfDeezer() {
        val mb = com.juandev.otobit.core.metadata.MetadataCandidate("a", "b", source = "musicbrainz", score = 80.0)
        val sp = mb.copy(source = "spotify")
        val dz = mb.copy(source = "deezer")
        assertEquals(listOf("musicbrainz", "spotify", "deezer"),
            com.juandev.otobit.core.metadata.mergeFallback(com.juandev.otobit.core.metadata.mergeFallback(listOf(mb), listOf(sp)), listOf(dz)).map { it.source })
    }

    @Test fun spotifyTrackConvertsToACandidate() {
        val t = SpTrack("id1", "Song", listOf("A", "B"), "Alb", "2019-05", 9, "ep", 3, 2, 123_000, "u300", "u640", "https://open.spotify.com/track/id1", "XX")
        val c = t.toCandidate()
        assertEquals("spotify", c.source)
        assertEquals("A, B", c.artist)
        assertEquals(2019, c.year)
        assertEquals("Ep", c.releaseType)
        assertEquals(9, c.totalTracks)
        assertEquals(3, c.trackNumber)
        assertEquals(2, c.discNumber)
        assertEquals("u640", c.coverUrlLarge)
        assertEquals("id1", c.ids.spotifyTrack)
        assertTrue(c.enriched)
        assertNull(SpTrack("i", "T", emptyList(), "", null, null, null, null, null, null, null, null, null, null).toCandidate().year)
    }

    // --- Artist profile --------------------------------------------------------------------------

    private val dzArtists = "api.deezer.com/search/artist" to (200 to resource("deezer_artist_search.json"))
    private val wikidata = listOf(
        "haswbstatement" to (200 to """{"query":{"search":[{"title":"Q24895391"}]}}"""),
        "wbgetentities" to (200 to resource("wikidata_entity_lamp.json")),
        "wikipedia.org/w/api.php" to (200 to resource("wikipedia_extract.json")),
    )

    private fun profiles(connected: Boolean, vararg a: Pair<String, Pair<Int, String>>): Triple<ArtistProfileRepositoryImpl, FakeWeb, SpDao> {
        val web = FakeWeb(a.toMap())
        val dao = SpDao()
        val spotify = SpotifyClient(SpotifyAuth(web.http), web.http, FakeSpotifyCredentials(creds.takeIf { connected }))
        val repo = ArtistProfileRepositoryImpl(
            dao, NoOverlays, DeezerClient(web.http), spotify, WikidataClient(web.http), WikipediaClient(web.http), web.http,
            tmp.root, { listOf("en") }, { 1_000L },
        )
        return Triple(repo, web, dao)
    }

    @Test fun connectedUsesTheSpotifyImageAndDirectArtistLink() = runTest {
        val (repo, web, _) = profiles(true, token, spArtists, dzArtists, "i.scdn.co" to (200 to "SPOTIFYJPEG"), "dzcdn.net" to (200 to "DEEZERJPEG"), *wikidata.toTypedArray())
        repo.refreshIfStale("Lamp")
        val p = repo.observe("lamp").first()!!
        assertEquals("https://open.spotify.com/artist/0FAKEARTISTID00000001", p.spotifyUrl)
        assertEquals("SPOTIFYJPEG", File(p.imagePath!!).readText())
        assertTrue(web.requests.any { it.url.host == "i.scdn.co" })
    }

    @Test fun connectedWithoutASpotifyImageKeepsTheDeezerImageRules() = runTest {
        val noImage = "api.spotify.com/v1/search?type=artist" to (200 to """{"artists":{"items":[{"id":"0F","name":"Lamp","images":[],"external_urls":{"spotify":"https://open.spotify.com/artist/0F"}}]}}""")
        val (repo, _, _) = profiles(true, token, noImage, dzArtists, "dzcdn.net" to (200 to "DEEZERJPEG"), *wikidata.toTypedArray())
        repo.refreshIfStale("Lamp")
        val p = repo.observe("lamp").first()!!
        assertEquals("https://open.spotify.com/artist/0F", p.spotifyUrl)
        assertEquals("DEEZERJPEG", File(p.imagePath!!).readText())
    }

    @Test fun theArtistWikidataNamesWinsOverANamesakeOnSpotify() = runTest {
        val namesake = "api.spotify.com/v1/search?type=artist" to (200 to """{"artists":{"items":[{"id":"0OTHER","name":"Lamp","images":[{"url":"https://i.scdn.co/other","width":640}],"external_urls":{"spotify":"https://open.spotify.com/artist/0OTHER"}}]}}""")
        val right = "api.spotify.com/v1/artists/" to (200 to """{"id":"0rFHElzeddB9ymDjgpBENX","name":"Lamp","images":[{"url":"https://i.scdn.co/right","width":640}],"external_urls":{"spotify":"https://open.spotify.com/artist/0rFHElzeddB9ymDjgpBENX"}}""")
        val (repo, _, dao) = profiles(true, token, namesake, right, dzArtists, "i.scdn.co/right" to (200 to "RIGHT"), "i.scdn.co/other" to (200 to "OTHER"), "dzcdn.net" to (200 to "DEEZERJPEG"), *wikidata.toTypedArray())
        dao.upsert(com.juandev.otobit.data.local.db.ArtistProfileEntity("lamp", null, null, null, "mb-lamp", null, -PROFILE_STALE))
        repo.refreshIfStale("Lamp")
        val p = repo.observe("lamp").first()!!
        assertEquals("https://open.spotify.com/artist/0rFHElzeddB9ymDjgpBENX", p.spotifyUrl)
        assertEquals("RIGHT", File(p.imagePath!!).readText())
    }

    @Test fun aSpotifyNamesakeIsKeptOnlyWhileNothingSaysOtherwise() = runTest {
        val namesake = "api.spotify.com/v1/search?type=artist" to (200 to """{"artists":{"items":[{"id":"0OTHER","name":"Lamp","images":[{"url":"https://i.scdn.co/other","width":640}],"external_urls":{"spotify":"https://open.spotify.com/artist/0OTHER"}}]}}""")
        val (repo, _, _) = profiles(true, token, namesake, dzArtists, "i.scdn.co" to (200 to "OTHER"), "wikidata.org" to (200 to """{"search":[],"query":{"search":[]}}"""))
        repo.refreshIfStale("Lamp")
        assertEquals("https://open.spotify.com/artist/0OTHER", repo.observe("lamp").first()!!.spotifyUrl)
    }

    private val PROFILE_STALE = com.juandev.otobit.domain.model.PROFILE_STALE_AFTER_MS * 2

    @Test fun notConnectedBehavesAsBeforeWithNoSpotifyRequest() = runTest {
        val (repo, web, _) = profiles(false, token, spArtists, dzArtists, "dzcdn.net" to (200 to "DEEZERJPEG"), *wikidata.toTypedArray())
        repo.refreshIfStale("Lamp")
        val p = repo.observe("lamp").first()!!
        assertEquals("https://open.spotify.com/artist/0rFHElzeddB9ymDjgpBENX", p.spotifyUrl) // Wikidata's, as in the existing test
        assertEquals("DEEZERJPEG", File(p.imagePath!!).readText())
        assertEquals(0, spotifyHits(web))
        assertFalse(web.requests.any { it.url.host == "i.scdn.co" })
    }
}
