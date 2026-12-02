package com.juandev.otobit.data.repository

import com.juandev.otobit.core.lyrics.JapaneseReadings
import com.juandev.otobit.data.local.db.LyricsDao
import com.juandev.otobit.data.local.db.LyricsEntity
import com.juandev.otobit.data.remote.LrclibClient
import com.juandev.otobit.domain.model.LyricLine
import com.juandev.otobit.domain.model.SongData
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class LyricsRepositoryImplTest {

    private val song = SongData(7, "恋人と雨雲", "Lamp", "f.mp3", "/m/f.mp3", 408_300, "content://x/7", null, album = "東京ユウトピア通信")

    /** Answers LRCLIB paths from [routes] (path -> code to body) and records every requested URL. */
    private class FakeLrclib(private val routes: Map<String, Pair<Int, String>>) {
        val requests = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val url = chain.request().url
            requests += url.toString()
            val (code, body) = routes[url.encodedPath] ?: (404 to """{"statusCode":404}""")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
    }

    private class FakeDao : LyricsDao {
        val rows = mutableMapOf<Long, LyricsEntity>()
        override suspend fun get(songId: Long) = rows[songId]
        override suspend fun upsert(lyrics: LyricsEntity) { rows[lyrics.songId] = lyrics }
        override suspend fun setOffset(songId: Long, offsetMs: Long) { rows[songId] = rows.getValue(songId).copy(offsetMs = offsetMs) }
    }

    @Test
    fun exactMatch_isParsedCachedAndServedFromCacheNextTime() = runTest {
        val lrclib = FakeLrclib(mapOf("/api/get" to (200 to track(1, 408.0, "[00:01.97] 憂鬱な都市に一人"))))
        val dao = FakeDao()
        val repo = LyricsRepositoryImpl(dao, LrclibClient(lrclib.client), JapaneseReadings())

        val first = repo.lyricsFor(song)
        val second = repo.lyricsFor(song)

        assertEquals(listOf(LyricLine(1_970, "憂鬱な都市に一人")), first?.synced)
        assertEquals(first, second)
        assertEquals(1, lrclib.requests.size)
        assertTrue(lrclib.requests.single().contains("duration=408"))
    }

    @Test
    fun romanizedSearchResult_isPickedByDuration() = runTest {
        val results = "[${track(2, 290.0, "[00:01.00] wrong")},${track(3, 409.0, "[00:02.00] 憂鬱")}]"
        val lrclib = FakeLrclib(mapOf("/api/search" to (200 to results)))
        val repo = LyricsRepositoryImpl(FakeDao(), LrclibClient(lrclib.client), JapaneseReadings())

        assertEquals(listOf(LyricLine(2_000, "憂鬱")), repo.lyricsFor(song)?.synced)
    }

    @Test
    fun miss_isRemembered_soTheProviderIsNotAskedAgainRightAway() = runTest {
        val lrclib = FakeLrclib(mapOf("/api/search" to (200 to "[]")))
        val dao = FakeDao()
        val repo = LyricsRepositoryImpl(dao, LrclibClient(lrclib.client), JapaneseReadings())

        assertNull(repo.lyricsFor(song))
        val requestsAfterFirst = lrclib.requests.size
        assertNull(repo.lyricsFor(song))

        assertEquals(5, requestsAfterFirst) // get, fields, free text, title alone, romaji
        assertEquals(requestsAfterFirst, lrclib.requests.size)
        assertTrue(dao.rows.getValue(7).notFound)
    }

    @Test
    fun unknownArtist_skipsTheExactLookup_andSearchesByTitleOnly() = runTest {
        val lrclib = FakeLrclib(mapOf("/api/search" to (200 to "[]")))
        val untagged = song.copy(artist = "<unknown>")

        LyricsRepositoryImpl(FakeDao(), LrclibClient(lrclib.client), JapaneseReadings()).lyricsFor(untagged)

        assertTrue(lrclib.requests.none { it.contains("/api/get") || it.contains("unknown") })
        assertEquals(3, lrclib.requests.size) // fields, free text, romaji
    }

    @Test(expected = IOException::class)
    fun serverError_throws_andCachesNothing() = runTest {
        val dao = FakeDao()
        val repo = LyricsRepositoryImpl(dao, LrclibClient(FakeLrclib(mapOf("/api/get" to (500 to "oops"))).client), JapaneseReadings())
        try {
            repo.lyricsFor(song)
        } finally {
            assertTrue(dao.rows.isEmpty())
        }
    }

    @Test
    fun choose_replacesLyrics_andOffsetIsStored() = runTest {
        val dao = FakeDao()
        val repo = LyricsRepositoryImpl(dao, LrclibClient(FakeLrclib(emptyMap()).client), JapaneseReadings())
        val picked = com.juandev.otobit.domain.model.LyricsCandidate(9, "t", "a", "al", 408.0, "[00:03.00] 手動", null, false)

        repo.choose(7, picked)
        repo.setOffset(7, 500)

        val lyrics = repo.lyricsFor(song)
        assertEquals(listOf(LyricLine(3_000, "手動")), lyrics?.synced)
        assertEquals(500L, lyrics?.offsetMs)
    }

    @Test
    fun decoratedTitleAndSeveralArtists_areSearchedByTheirPlainNames() = runTest {
        val lrclib = FakeLrclib(mapOf("/api/search" to (200 to "[${track(3, 409.0, "[00:02.00] la")}]")))
        val messy = song.copy(title = "Koibito to Amagumo (Official Video) [HD]", artist = "Lamp feat. Someone")

        assertEquals(listOf(LyricLine(2_000, "la")), LyricsRepositoryImpl(FakeDao(), LrclibClient(lrclib.client), JapaneseReadings()).lyricsFor(messy)?.synced)
        val fields = lrclib.requests.first { it.contains("track_name") && it.contains("api/search") }
        assertTrue(fields, fields.contains("track_name=Koibito%20to%20Amagumo&artist_name=Lamp"))
    }

    @Test
    fun anotherSongOfTheSameLength_isNotTaken() = runTest {
        val other = track(3, 408.0, "[00:02.00] no").replace("Koibito to Amagumo", "Completely Different Thing")
        val lrclib = FakeLrclib(mapOf("/api/search" to (200 to "[$other]")))
        assertNull(LyricsRepositoryImpl(FakeDao(), LrclibClient(lrclib.client), JapaneseReadings()).lyricsFor(song.copy(title = "Yume Utsutsu")))
    }

    @Test
    fun manualSearch_asksInSeveralWays_mergesAndPutsTheBestFirst() = runTest {
        val far = track(2, 290.0, "[00:01.00] far").replace("Koibito to Amagumo", "Koibito")
        val results = "[$far,${track(3, 409.0, "[00:02.00] near")},${track(3, 409.0, "[00:02.00] near")}]"
        val lrclib = FakeLrclib(mapOf("/api/search" to (200 to results)))
        val found = LyricsRepositoryImpl(FakeDao(), LrclibClient(lrclib.client), JapaneseReadings()).search("Koibito to Amagumo", "Lamp", 408_300)

        assertEquals(listOf(3L, 2L), found.map { it.id })
        assertTrue(found[0].score > found[1].score)
        assertEquals(3, lrclib.requests.size) // fields, free text, title alone
        assertTrue(lrclib.requests.any { it.contains("q=Lamp%20Koibito%20to%20Amagumo") })
    }

    @Test
    fun manualSearch_survivesOneFailedWay_andFailsWhenAllDo() = runTest {
        var calls = 0
        val flaky = OkHttpClient.Builder().addInterceptor { chain ->
            calls++
            if (chain.request().url.queryParameter("q") != null) throw IOException("offline")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("x")
                .body("[${track(3, 409.0, "[00:02.00] near")}]".toResponseBody("application/json".toMediaType())).build()
        }.build()
        assertEquals(1, LyricsRepositoryImpl(FakeDao(), LrclibClient(flaky), JapaneseReadings()).search("Koibito to Amagumo", "Lamp", 408_300).size)
        val dead = OkHttpClient.Builder().addInterceptor { throw IOException("offline") }.build()
        try {
            LyricsRepositoryImpl(FakeDao(), LrclibClient(dead), JapaneseReadings()).search("a", "", null)
            org.junit.Assert.fail()
        } catch (e: IOException) { }
    }

    private fun track(id: Long, duration: Double, lrc: String) =
        """{"id":$id,"trackName":"Koibito to Amagumo","artistName":"Lamp","albumName":"x","duration":$duration,"instrumental":false,"plainLyrics":"p","syncedLyrics":"${lrc.replace("\"", "\\\"")}"}"""
}
