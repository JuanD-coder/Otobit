package com.juandev.otobit.data.repository

import com.juandev.otobit.data.local.db.ArtistProfileDao
import com.juandev.otobit.data.local.db.ArtistProfileEntity
import com.juandev.otobit.data.local.db.SongEntity
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.FakeWeb
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.data.remote.WikidataClient
import com.juandev.otobit.data.remote.WikipediaClient
import com.juandev.otobit.domain.model.PROFILE_STALE_AFTER_MS
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.fakeSpotifyClient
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

/** Several artists share the name "aiko": the songs the user has, and their language, tell which one it is. */
class RightArtistTest {
    @get:Rule val tmp = TemporaryFolder()

    private class Profiles : ArtistProfileDao {
        val rows = MutableStateFlow<Map<String, ArtistProfileEntity>>(emptyMap())
        override fun observeAll(): Flow<List<ArtistProfileEntity>> = rows.map { it.values.toList() }
        override fun observe(artistKey: String) = rows.map { it[artistKey] }
        override suspend fun upsert(profile: ArtistProfileEntity) { rows.value += profile.artistKey to profile }
    }

    private class Overlays(var all: List<SongMetadataEntity>) : SongMetadataDao {
        override fun observeAll() = flowOf(all)
        override fun observe(songId: Long): Flow<SongMetadataEntity?> = flowOf(null)
        override suspend fun get(songId: Long): SongMetadataEntity? = null
        override suspend fun upsert(overlay: SongMetadataEntity) {}
        override suspend fun delete(songId: Long) {}
        override suspend fun setLocked(songId: Long, lockedFields: String) {}
    }

    private val profiles = Profiles()
    private val overlays = Overlays(emptyList())
    private var songs = listOf(song(1, "koi wo shita no wa"))
    private var now = 1_000L
    private fun song(id: Long, title: String) = SongEntity(id, title, "aiko", "", "", 1, "", null)
    private fun overlay(language: String?, updatedAt: Long = 0, mb: String? = null) =
        SongMetadataEntity(1, null, null, null, null, null, null, null, null, null, null, null, mb, "manual", "", updatedAt, language)

    private fun artist(id: Long, name: String, fans: Int) = """{"id":$id,"name":"$name","nb_fan":$fans,"picture_xl":"https://cdn-images.dzcdn.net/$id.jpg"}"""
    private val namesakes = "search/artist" to (200 to """{"data":[${artist(241, "Aiko", 60)},${artist(38, "Akon", 999)},${artist(264, "aiko", 50)}]}""")
    private fun tracks(vararg t: String) = "api.deezer.com/search?" to (200 to """{"data":[${t.joinToString(",")}]}""")
    private val hers = """{"id":1,"title":"Koi wo Shita nowa","duration":362,"artist":{"id":264,"name":"aiko"}}"""
    private val noTracks = "api.deezer.com/search?" to (200 to """{"data":[]}""")
    private val images = arrayOf("dzcdn.net/241" to (200 to "WRONG"), "dzcdn.net/264" to (200 to "AIKO"))
    private val noWiki = "wikidata.org" to (200 to """{"query":{"search":[]},"search":[]}""")

    private fun repo(vararg a: Pair<String, Pair<Int, String>>): Pair<ArtistProfileRepositoryImpl, FakeWeb> {
        val web = FakeWeb(a.toMap())
        return ArtistProfileRepositoryImpl(
            profiles, overlays, DeezerClient(web.http), fakeSpotifyClient(web.http), WikidataClient(web.http), WikipediaClient(web.http), web.http,
            tmp.root, { listOf("en") }, { now }, MusicBrainzClient(web.http, { 0L }, {}), { songs },
        ) to web
    }
    private suspend fun ArtistProfileRepositoryImpl.image() = observe("aiko").first()!!.imagePath?.let { File(it).readText() }

    @Test fun theNamesakeWhoSingsTheUsersSongsIsTheOne() = runTest {
        val (repo, web) = repo(namesakes, tracks(hers, """{"id":2,"title":"Koi wo Shita nowa","artist":{"id":155,"name":"Piano Echoes"}}"""), *images, noWiki)
        repo.refreshIfStale("aiko")
        assertEquals("AIKO", repo.image())
        assertEquals("aiko koi wo shita no wa", web.requests.first { it.url.encodedPath == "/search" }.url.queryParameter("q"))
    }

    @Test fun anotherSongOfANamesakeIsNoProof_theOneWithMoreFansIsTaken() = runTest {
        val (repo, _) = repo(namesakes, tracks("""{"id":2,"title":"Something Else","artist":{"id":264,"name":"aiko"}}"""), *images, noWiki)
        repo.refreshIfStale("aiko")
        assertEquals("WRONG", repo.image())
    }

    private val mbArtist = "musicbrainz.org/ws/2/artist" to (200 to """{"artists":[{"id":"oi","name":"AIKO OI"},{"id":"mb-aiko","name":"aiko"}]}""")
    private fun entity(deezer: String) = "wbgetentities" to (200 to """{"entities":{"Q284066":{"id":"Q284066","claims":{
        "P2722":[{"mainsnak":{"datavalue":{"value":"$deezer"}},"rank":"normal"}],"P1902":[{"mainsnak":{"datavalue":{"value":"sp264"}},"rank":"normal"}]},"sitelinks":{}}}}""")
    private val byMbId = "P434%3Dmb-aiko" to (200 to """{"query":{"search":[{"title":"Q284066"}]}}""")
    private val deezerArtist = "api.deezer.com/artist/264" to (200 to artist(264, "aiko", 50))

    @Test fun theLanguageFindsTheArtistOfThatCountry() = runTest {
        songs = listOf(song(1, "恋をしたのは")) // Deezer has no Japanese titles: no track speaks for anyone
        val (repo, web) = repo(namesakes, noTracks, mbArtist, byMbId, entity("264"), deezerArtist, *images)
        repo.refreshIfStale("aiko")
        assertEquals("AIKO", repo.image())
        assertEquals("""artist:"aiko" AND country:JP""", web.requests.first { it.url.host == "musicbrainz.org" }.url.queryParameter("query"))
        assertEquals("https://open.spotify.com/artist/sp264", repo.observe("aiko").first()!!.spotifyUrl)
        assertEquals("mb-aiko", profiles.rows.value.getValue("aiko").mbArtistId)
    }

    @Test fun aLanguageChosenByHandCountsToo_andWithoutOneMusicBrainzIsNotAsked() = runTest {
        overlays.all = listOf(overlay("ja"))
        val (repo, _) = repo(namesakes, noTracks, mbArtist, byMbId, entity("264"), deezerArtist, *images)
        repo.refreshIfStale("aiko")
        assertEquals("AIKO", repo.image())
        overlays.all = emptyList(); profiles.rows.value = emptyMap()
        val (plain, web) = repo(namesakes, noTracks, noWiki, *images)
        plain.refreshIfStale("aiko")
        assertTrue(web.requests.none { it.url.host == "musicbrainz.org" })
    }

    @Test fun choosingALanguageLooksTheArtistUpAgain_once() = runTest {
        val (repo, web) = repo(namesakes, noTracks, mbArtist, byMbId, entity("264"), deezerArtist, *images, noWiki)
        repo.refreshIfStale("aiko")
        val before = web.requests.size
        overlays.all = listOf(overlay("ja", updatedAt = 1_500)); now = 2_000
        repo.refreshIfStale("aiko")
        assertTrue(web.requests.size > before)
        val after = web.requests.size
        repo.refreshIfStale("aiko")
        assertEquals(after, web.requests.size)
    }

    @Test fun anEditDoesNotSkipTheDayBetweenRetries() = runTest {
        now = PROFILE_STALE_AFTER_MS * 2
        overlays.all = listOf(overlay("ja", updatedAt = now - 5))
        val (repo, web) = repo()
        repo.refreshIfStale("aiko")
        val calls = web.requests.size
        repo.refreshIfStale("aiko")
        assertEquals(calls, web.requests.size)
    }

    @Test fun anotherLanguageLetsGoOfTheArtistFoundWithTheFirst() = runTest {
        songs = listOf(song(1, "恋をしたのは"))
        repo(namesakes, noTracks, mbArtist, byMbId, entity("264"), deezerArtist, *images, noWiki).first.refreshIfStale("aiko")
        overlays.all = listOf(overlay("ko", updatedAt = 1_500)); now = 2_000
        val none = "musicbrainz.org/ws/2/artist" to (200 to """{"artists":[]}""")
        val (repo, web) = repo(namesakes, noTracks, none, byMbId, entity("264"), deezerArtist, *images, noWiki)
        repo.refreshIfStale("aiko")
        assertTrue(web.requests.any { it.url.queryParameter("query").orEmpty().endsWith("country:KR") })
        assertTrue(web.requests.none { it.url.queryParameter("srsearch").orEmpty().contains("mb-aiko") })
    }

    @Test fun thePictureStaysUntilTheNewOneIsHere_andIsTriedAgainTheNextDay() = runTest {
        songs = listOf(song(1, "恋をしたのは"))
        val old = File(tmp.root, "old.jpg").apply { writeText("OLD") }
        profiles.upsert(ArtistProfileEntity("aiko", old.path, "https://wrong", null, null, "Q1", 0))
        now = PROFILE_STALE_AFTER_MS * 2
        val (down, _) = repo(namesakes, noTracks, mbArtist, byMbId, entity("264"), deezerArtist, "dzcdn.net" to (500 to ""), noWiki)
        down.refreshIfStale("aiko")
        assertEquals("OLD", down.image())
        now += ArtistProfileRepositoryImpl.RETRY_AFTER_MS + 1
        val (up, _) = repo(namesakes, noTracks, mbArtist, byMbId, entity("264"), deezerArtist, *images, noWiki)
        up.refreshIfStale("aiko")
        assertEquals("AIKO", up.image())
        assertFalse(old.exists())
    }

    @Test fun aGuessByNameTakesNothingAway() = runTest {
        val old = File(tmp.root, "old.jpg").apply { writeText("OLD") }
        profiles.upsert(ArtistProfileEntity("aiko", old.path, "https://mine", null, null, "Q1", 0))
        now = PROFILE_STALE_AFTER_MS * 2
        val (repo, _) = repo(
            "search/artist" to (200 to """{"data":[]}"""), "haswbstatement" to (200 to """{"query":{"search":[]}}"""),
            "wbsearchentities" to (200 to """{"search":[{"id":"Q284066"}]}"""), entity("0"),
        )
        repo.refreshIfStale("aiko")
        assertEquals("OLD", repo.image())
    }

    @Test fun anotherPersonsPictureAndLinksDoNotStay() = runTest {
        songs = listOf(song(1, "恋をしたのは"))
        val old = File(tmp.root, "old.jpg").apply { writeText("WRONG") }
        profiles.upsert(ArtistProfileEntity("aiko", old.path, "https://wrong", "https://wrong", null, "Q123775383", 0))
        File(tmp.root, ArtistProfileRepositoryImpl.fileName("aiko") + ".about.json").writeText("""{"text":"Czech singer","url":"u","language":"en"}""")
        now = PROFILE_STALE_AFTER_MS * 2
        val noPicture = "search/artist" to (200 to """{"data":[]}""")
        val (repo, _) = repo(noPicture, noTracks, mbArtist, byMbId, entity("0"))
        repo.refreshIfStale("aiko")
        val p = repo.observe("aiko").first()!!
        assertNull(p.imagePath); assertNull(p.about); assertNull(p.youtubeMusicUrl)
        assertEquals("https://open.spotify.com/artist/sp264", p.spotifyUrl)
        assertFalse(old.exists())
    }
}
