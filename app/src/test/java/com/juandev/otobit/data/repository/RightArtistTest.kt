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

    @Test fun anOutageDoesNotSwapTheRightArtistForAGuess() = runTest {
        songs = listOf(song(1, "恋をしたのは"))
        repo(namesakes, noTracks, mbArtist, byMbId, entity("264"), deezerArtist, *images, noWiki).first.refreshIfStale("aiko")
        now += PROFILE_STALE_AFTER_MS * 2
        val (down, _) = repo(namesakes, noTracks, "musicbrainz.org" to (503 to ""), *images, noWiki)
        down.refreshIfStale("aiko")
        assertEquals("AIKO", down.image())
        assertEquals("mb-aiko", profiles.rows.value.getValue("aiko").mbArtistId)
    }

    @Test fun aWikidataHitThroughAGuessedDeezerArtistTakesNothingAway() = runTest {
        songs = listOf(song(1, "Creep"))
        val old = File(tmp.root, "old.jpg").apply { writeText("OLD") }
        profiles.upsert(ArtistProfileEntity("aiko", old.path, "https://mine", null, null, "Q1", 0))
        val about = File(tmp.root, ArtistProfileRepositoryImpl.fileName("aiko") + ".about.json").apply { writeText("""{"text":"Mine","url":"u","language":"en"}""") }
        now = PROFILE_STALE_AFTER_MS * 2
        val (repo, _) = repo(namesakes, noTracks, "P2722%3D241" to (200 to """{"query":{"search":[{"title":"Q284066"}]}}"""), entity("241"), *images, noWiki)
        repo.refreshIfStale("aiko")
        assertTrue(about.exists())
    }

    @Test fun oneFailedTitleSearchKeepsTheOthers() = runTest {
        songs = listOf(song(1, "broken"), song(2, "koi wo shita no wa"))
        val (repo, _) = repo(namesakes, "broken" to (500 to ""), tracks(hers), *images, noWiki)
        repo.refreshIfStale("aiko")
        assertEquals("AIKO", repo.image())
    }

    /** Her picture is stored and proven; a month later Deezer answers [later]: hers stays, and it is asked again in a day. */
    private suspend fun keepsHers(vararg later: Pair<String, Pair<Int, String>>) {
        repo(namesakes, tracks(hers), *images, noWiki).first.refreshIfStale("aiko")
        now += PROFILE_STALE_AFTER_MS * 2
        val (down, _) = repo(*later, *images, noWiki)
        down.refreshIfStale("aiko")
        assertEquals("AIKO", down.image())
        now += PROFILE_STALE_AFTER_MS / 10
        val (back, web) = repo(namesakes, tracks(hers), *images, noWiki)
        back.refreshIfStale("aiko")
        assertTrue(web.requests.isNotEmpty())
        assertEquals("AIKO", back.image())
    }

    @Test fun failedTitleSearchesDoNotSwapTheRightArtistForTheMostPopular() = runTest {
        keepsHers(namesakes, "api.deezer.com/search?" to (500 to ""))
    }

    @Test fun aFailedLookupOfTheProvenSingerDoesNotSwapHerForTheMostPopular() = runTest {
        val others = "search/artist" to (200 to """{"data":[${artist(241, "Aiko", 60)},${artist(242, "AIKO", 40)}]}""")
        keepsHers(others, tracks(hers), "api.deezer.com/artist/264" to (500 to ""))
    }

    private fun named(q: String, name: String, deezer: String) = "wbgetentities" to (200 to """{"entities":{"$q":{"id":"$q","labels":{"en":{"value":"$name"}},"claims":{
        "P434":[{"mainsnak":{"datavalue":{"value":"mb-aiko"}},"rank":"normal"}],
        "P2722":[{"mainsnak":{"datavalue":{"value":"$deezer"}},"rank":"normal"}]},"sitelinks":{}}}}""")

    @Test fun theManualSearchCountsTheVotesOfEveryService() = runTest {
        songs = listOf(song(1, "koi wo shita no wa"), song(2, "恋をしたのは"), song(3, "カブトムシ"))
        val (repo, _) = repo(namesakes, tracks(hers), mbArtist, "wbsearchentities" to (200 to """{"search":[{"id":"Q284066"}]}"""), named("Q284066", "aiko", "264"))
        val result = repo.search("aiko", "aiko")
        assertEquals(listOf("https://cdn-images.dzcdn.net/264.jpg", "https://cdn-images.dzcdn.net/241.jpg", "https://cdn-images.dzcdn.net/38.jpg"), result.candidates.map { it.imageUrl })
        assertEquals(listOf("Your songs", "Deezer", "Wikidata", "MusicBrainz"), result.candidates.first().voters)
        assertEquals(listOf("Deezer"), result.candidates.last().voters)
        assertTrue(result.failed.isEmpty()); assertFalse(result.offline)
    }

    @Test fun oneServiceDownStillAnswers_allDownIsOffline() = runTest {
        val (some, _) = repo(namesakes, noTracks, "wikidata.org" to (500 to ""))
        val result = some.search("aiko", "aiko")
        assertEquals(listOf("Wikidata"), result.failed)
        assertEquals(3, result.candidates.size); assertFalse(result.offline)
        val (none, _) = repo("api.deezer.com" to (500 to ""), "wikidata.org" to (500 to ""), "musicbrainz.org" to (500 to ""))
        songs = listOf(song(1, "恋をしたのは"))
        assertTrue(none.search("aiko", "aiko").offline)
    }

    @Test fun allDownIsOffline_alsoWithoutALanguage() = runTest {
        val (none, _) = repo("api.deezer.com" to (500 to ""), "wikidata.org" to (500 to ""), "musicbrainz.org" to (500 to ""))
        assertTrue(none.search("aiko", "aiko").offline)
    }

    @Test fun theChosenArtistsLinksStayToo() = runTest {
        songs = listOf(song(1, "恋をしたのは"))
        val (repo, _) = repo(namesakes, noTracks, mbArtist, byMbId, entity("264"), deezerArtist, *images, noWiki)
        val choice = com.juandev.otobit.domain.model.ArtistCandidate("aiko", "https://cdn-images.dzcdn.net/241.jpg", listOf("Deezer"), spotifyUrl = "https://hers", wikidataId = "Q1")
        assertTrue(repo.usePicture("aiko", choice))
        now += PROFILE_STALE_AFTER_MS * 2
        repo.refreshIfStale("aiko")
        val row = profiles.rows.value.getValue("aiko")
        assertEquals("https://hers", row.spotifyUrl)
        assertEquals("Q1", row.wikidataId)
        assertFalse(File(tmp.root, ArtistProfileRepositoryImpl.fileName("aiko") + ".about.json").exists())
    }

    private val wrongLinks = ArtistProfileEntity("aiko", null, "https://wrong", "https://wrong", "mb-wrong", "Q999", 0)
    private val deezerOnly = com.juandev.otobit.domain.model.ArtistCandidate("aiko", "https://cdn-images.dzcdn.net/264.jpg", listOf("Deezer"))

    @Test fun aChoiceThatNobodyTiesToTheOldArtist_takesTheirLinksAndIntroAway() = runTest {
        profiles.upsert(wrongLinks)
        val about = File(tmp.root, ArtistProfileRepositoryImpl.fileName("aiko") + ".about.json").apply { writeText("""{"text":"Wrong","url":"u","language":"en"}""") }
        val (repo, _) = repo(namesakes, noTracks, *images, noWiki)
        assertTrue(repo.usePicture("aiko", deezerOnly))
        val row = profiles.rows.value.getValue("aiko")
        assertNull(row.spotifyUrl); assertNull(row.youtubeMusicUrl); assertNull(row.mbArtistId); assertNull(row.wikidataId)
        assertFalse(about.exists())
        assertEquals("AIKO", repo.image())
    }

    @Test fun theSameSpotifyArtistKeepsTheLinks() = runTest {
        profiles.upsert(wrongLinks)
        val (repo, _) = repo(namesakes, noTracks, *images, noWiki)
        repo.usePicture("aiko", deezerOnly.copy(spotifyUrl = "https://wrong"))
        assertEquals("Q999", profiles.rows.value.getValue("aiko").wikidataId)
    }

    @Test fun afterAChoiceWithoutWikidata_aGuessByNameAddsNothing_butTheUsersSongsDo() = runTest {
        songs = listOf(song(1, "恋をしたのは"))
        val (repo, _) = repo(namesakes, noTracks, mbArtist, byMbId, entity("264"), deezerArtist, *images, noWiki)
        repo.usePicture("aiko", deezerOnly)
        now += PROFILE_STALE_AFTER_MS * 2
        repo.refreshIfStale("aiko")
        val row = profiles.rows.value.getValue("aiko")
        assertNull(row.wikidataId); assertNull(row.mbArtistId); assertNull(row.spotifyUrl)
        now += PROFILE_STALE_AFTER_MS * 2
        overlays.all = listOf(overlay("ja", mb = "mb-aiko"))
        repo.refreshIfStale("aiko")
        assertEquals("Q284066", profiles.rows.value.getValue("aiko").wikidataId)
        assertEquals("AIKO", repo.image())
    }

    @Test fun duringAnOutageAnotherArtistsPictureDoesNotComeIn() = runTest {
        val old = File(tmp.root, "old.jpg").apply { writeText("OLD") }
        profiles.upsert(ArtistProfileEntity("aiko", old.path, null, null, null, "Q1", 0))
        songs = listOf(song(1, "恋をしたのは"))
        now = PROFILE_STALE_AFTER_MS * 2
        val (repo, _) = repo("search/artist" to (503 to ""), "api.deezer.com/search" to (503 to ""), mbArtist, byMbId, entity("264"), deezerArtist, *images, noWiki)
        repo.refreshIfStale("aiko")
        assertEquals("OLD", repo.image())
    }

    @Test fun theChosenPictureIsNeverReplaced() = runTest {
        repo(namesakes, noTracks, *images, noWiki).first.refreshIfStale("aiko")
        val (repo, _) = repo(namesakes, tracks(hers), *images, noWiki)
        assertEquals("WRONG", repo.image())
        val choice = com.juandev.otobit.domain.model.ArtistCandidate("aiko", "https://cdn-images.dzcdn.net/264.jpg", listOf("Deezer"))
        now += 10
        assertTrue(repo.usePicture("aiko", choice))
        assertEquals("AIKO", repo.image())
        now += PROFILE_STALE_AFTER_MS * 2
        repo(namesakes, tracks(hers.replace("264", "241")), *images, noWiki).first.refreshIfStale("aiko")
        assertEquals("AIKO", repo.image())
        assertEquals(1, tmp.root.listFiles { f -> f.name.endsWith(".jpg") }!!.size)
    }

    @Test fun aPictureThatCanNotBeDownloadedChangesNothing() = runTest {
        val (repo, _) = repo(namesakes, tracks(hers), *images, noWiki)
        repo.refreshIfStale("aiko")
        val choice = com.juandev.otobit.domain.model.ArtistCandidate("aiko", "https://cdn-images.dzcdn.net/999.jpg", listOf("Deezer"))
        assertFalse(repo.usePicture("aiko", choice))
        assertEquals("AIKO", repo.image())
    }

    @Test fun onlyStaleOrEditedArtistsAreLookedUp() = runTest {
        now = PROFILE_STALE_AFTER_MS * 3
        profiles.upsert(ArtistProfileEntity("fresh", null, null, null, null, null, now))
        profiles.upsert(ArtistProfileEntity("old", null, null, null, null, null, 0))
        val (repo, _) = repo()
        assertEquals(listOf("New", "Old"), repo.stale(listOf("Fresh", "New", "Old", "<unknown>", " ")))
        overlays.all = listOf(overlay("ja", updatedAt = now + 1))
        assertEquals(listOf("Fresh", "New", "Old"), repo.stale(listOf("Fresh", "New", "Old")))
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
