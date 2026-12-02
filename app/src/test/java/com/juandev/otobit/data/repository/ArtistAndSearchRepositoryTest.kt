package com.juandev.otobit.data.repository

import com.juandev.otobit.data.local.db.ArtistProfileDao
import com.juandev.otobit.data.local.db.ArtistProfileEntity
import com.juandev.otobit.data.local.db.SongMetadataDao
import com.juandev.otobit.data.local.db.SongMetadataEntity
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.FakeWeb
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.data.remote.WikidataClient
import com.juandev.otobit.data.remote.WikipediaClient
import com.juandev.otobit.data.remote.resource
import com.juandev.otobit.domain.model.PROFILE_STALE_AFTER_MS
import com.juandev.otobit.domain.model.profileNeedsRefresh
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

private class FakeProfileDao : ArtistProfileDao {
    val rows = MutableStateFlow<Map<String, ArtistProfileEntity>>(emptyMap())
    override fun observeAll(): Flow<List<ArtistProfileEntity>> = rows.map { it.values.toList() }
    override fun observe(artistKey: String): Flow<ArtistProfileEntity?> = rows.map { it[artistKey] }
    override suspend fun upsert(profile: ArtistProfileEntity) { rows.value = rows.value + (profile.artistKey to profile) }
}

private class FakeOverlayDao(private val all: List<SongMetadataEntity> = emptyList()) : SongMetadataDao {
    override fun observeAll() = flowOf(all)
    override fun observe(songId: Long): Flow<SongMetadataEntity?> = flowOf(null)
    override suspend fun get(songId: Long): SongMetadataEntity? = null
    override suspend fun upsert(overlay: SongMetadataEntity) {}
    override suspend fun delete(songId: Long) {}
    override suspend fun setLocked(songId: Long, lockedFields: String) {}
}

class ArtistAndSearchRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun profileNeedsRefreshWhenMissingOrOlderThan30Days() {
        val now = 100L * 24 * 60 * 60 * 1000
        assertTrue(profileNeedsRefresh(null, now))
        assertFalse(profileNeedsRefresh(now - PROFILE_STALE_AFTER_MS, now))
        assertTrue(profileNeedsRefresh(now - PROFILE_STALE_AFTER_MS - 1, now))
        assertFalse(profileNeedsRefresh(now, now))
    }

    private val answers = mapOf(
        "api.deezer.com/search/artist" to (200 to resource("deezer_artist_search.json")),
        "haswbstatement" to (200 to """{"query":{"search":[{"title":"Q24895391"}]}}"""),
        "wbgetentities" to (200 to resource("wikidata_entity_lamp.json")),
        "wikipedia.org/w/api.php" to (200 to resource("wikipedia_extract.json")),
        "dzcdn.net" to (200 to "JPEGBYTES"),
    )

    private fun repo(web: FakeWeb, dao: FakeProfileDao, now: () -> Long = { 1_000L }, overlays: SongMetadataDao = FakeOverlayDao()) =
        ArtistProfileRepositoryImpl(
            dao, overlays, DeezerClient(web.http), com.juandev.otobit.presentation.fakeSpotifyClient(web.http), WikidataClient(web.http), WikipediaClient(web.http), web.http,
            tmp.root, { listOf("es", "en") }, now,
        )

    @Test fun refreshStoresDeezerImageWikidataLinksAndTheEnglishIntroWhenThereIsNoSpanishOne() = runTest {
        val dao = FakeProfileDao()
        val web = FakeWeb(answers)
        val repo = repo(web, dao)
        repo.refreshIfStale("Lamp")
        val p = repo.observe("lamp").first()!!
        assertTrue(File(p.imagePath!!).readText() == "JPEGBYTES")
        assertTrue(File(p.imagePath!!).name.endsWith("-1000.jpg"))
        assertEquals("https://open.spotify.com/artist/0rFHElzeddB9ymDjgpBENX", p.spotifyUrl)
        assertEquals("en", p.about!!.language)
        assertTrue(p.about!!.url.startsWith("https://en.wikipedia.org/wiki/Lamp"))
        assertEquals(1_000L, p.updatedAt)
    }

    @Test fun aFreshProfileIsNotFetchedAgainButAStaleOneIsAndTheOldImageIsDeleted() = runTest {
        val dao = FakeProfileDao()
        var now = 1_000L
        val web = FakeWeb(answers)
        val repo = repo(web, dao, { now })
        repo.refreshIfStale("Lamp")
        val firstImage = repo.observe("Lamp").first()!!.imagePath!!
        val calls = web.requests.size
        now += PROFILE_STALE_AFTER_MS
        repo.refreshIfStale("Lamp")
        assertEquals(calls, web.requests.size)
        now += 1
        repo.refreshIfStale("Lamp")
        assertTrue(web.requests.size > calls)
        val second = repo.observe("Lamp").first()!!.imagePath!!
        assertFalse(firstImage == second)
        assertFalse(File(firstImage).exists())
        assertTrue(File(second).exists())
    }

    @Test fun offlineKeepsEarlierDataRetriesInADayAndNeverThrows() = runTest {
        val dao = FakeProfileDao()
        dao.upsert(ArtistProfileEntity("lamp", "/old.jpg", "https://open.spotify.com/artist/x", null, null, null, 0L))
        var now = PROFILE_STALE_AFTER_MS + 5
        val repo = repo(FakeWeb(emptyMap()), dao, { now })
        repo.refreshIfStale("Lamp")
        val p = dao.observe("lamp").first()!!
        assertEquals("/old.jpg", p.imagePath)
        assertEquals("https://open.spotify.com/artist/x", p.spotifyUrl)
        // Stamped so that it is stale again after one day, not after thirty.
        assertFalse(profileNeedsRefresh(p.updatedAt, now + ArtistProfileRepositoryImpl.RETRY_AFTER_MS))
        assertTrue(profileNeedsRefresh(p.updatedAt, now + ArtistProfileRepositoryImpl.RETRY_AFTER_MS + 1))
    }

    @Test fun theMusicBrainzArtistIdOfASongOverlayIsUsedForWikidata() = runTest {
        val overlay = SongMetadataEntity(1, null, "Lamp", null, null, null, null, null, null, null, null, null, "mb-artist", "mb", "", 0)
        val web = FakeWeb(answers)
        repo(web, FakeProfileDao(), overlays = FakeOverlayDao(listOf(overlay))).refreshIfStale("Lamp")
        assertTrue(web.requests.any { it.url.queryParameter("srsearch") == "haswbstatement:P434=mb-artist" })
    }

    @Test fun fileNamesAreSafeForAnyScript() {
        val name = ArtistProfileRepositoryImpl.fileName("ランプ")
        assertTrue(name.matches(Regex("[a-z0-9]*-[0-9a-f]+")))
        assertFalse(name == ArtistProfileRepositoryImpl.fileName("ランぷ"))
    }

    // --- Deezer fallback in the metadata search -------------------------------------------------

    private fun search(vararg a: Pair<String, Pair<Int, String>>): Pair<MetadataSearchRepositoryImpl, FakeWeb> {
        val web = FakeWeb(a.toMap())
        val mb = MusicBrainzClient(web.http, { 0L }, {})
        return MetadataSearchRepositoryImpl(mb, DeezerClient(web.http), com.juandev.otobit.data.remote.CoverArtChecker(web.http), com.juandev.otobit.presentation.fakeSpotifyClient(web.http), com.juandev.otobit.data.remote.ITunesClient(web.http)) to web
    }

    private val mbAnswer = "musicbrainz.org" to (200 to resource("musicbrainz_recordings.json"))
    private val dzTracks = "api.deezer.com/search?" to (200 to resource("deezer_track_search.json"))
    private val dzAlbum = "api.deezer.com/album/" to (200 to """{"release_date":"2008-12-03"}""")

    @Test fun yumeUtsutsuByLampComesFromDeezerWhenMusicBrainzOnlyHasAnotherArtist() = runTest {
        val (repo, web) = search(mbAnswer, dzTracks, dzAlbum)
        val found = repo.search("Yume Utsutsu", "Lamp", null, 315_000)
        val top = found.first()
        assertEquals("deezer", top.source)
        assertEquals("Lamp", top.artist)
        assertEquals(2008, top.year)
        assertTrue(top.coverUrlLarge!!.contains("1000x1000"))
        assertTrue(top.score >= 70.0)
        assertTrue(web.requests.count { it.url.host == "api.deezer.com" && it.url.encodedPath.startsWith("/album/") } <= 2)
    }

    @Test fun deezerIsNotAskedWhenMusicBrainzHasAGoodMatch() = runTest {
        val (repo, web) = search(mbAnswer)
        val found = repo.search("Yume Utsutsu", "Arbol", null, 397_000)
        assertEquals("musicbrainz", found.first().source)
        assertTrue(web.requests.none { it.url.host == "api.deezer.com" })
    }

    @Test fun deezerCoversAMusicBrainzOutage_butBothDownIsAnError() = runTest {
        val (repo, _) = search(dzTracks, dzAlbum)
        assertEquals("deezer", repo.search("Yume Utsutsu", "Lamp", null, 315_000).first().source)
        val (down, _) = search()
        try {
            down.search("Yume Utsutsu", "Lamp", null, 315_000)
            org.junit.Assert.fail("expected IOException")
        } catch (e: IOException) {
            assertNotNull(e.message)
        }
    }

    @Test fun aFailingDeezerBehindWorkingMusicBrainzKeepsTheMusicBrainzList() = runTest {
        val (repo, _) = search(mbAnswer)
        val found = repo.search("Yume Utsutsu", "Lamp", null, 315_000)
        assertTrue(found.isNotEmpty() && found.all { it.source == "musicbrainz" })
        assertNull(found.firstOrNull { it.source == "deezer" })
    }
}
