package com.juandev.otobit.data.remote

import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Interceptor that answers by URL substring; records the requests. */
internal class FakeWeb(private val answers: Map<String, Pair<Int, String>>) {
    val requests: MutableList<Request> = java.util.Collections.synchronizedList(mutableListOf<Request>())
    val http = OkHttpClient.Builder().addInterceptor { chain ->
        requests += chain.request()
        val url = chain.request().url.toString()
        val hit = answers.entries.firstOrNull { url.contains(it.key) }
        if (hit == null) throw IOException("offline: $url")
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(hit.value.first).message("x")
            .body(hit.value.second.toResponseBody("application/json".toMediaType())).build()
    }.build()
}

internal fun resource(name: String) = FakeWeb::class.java.getResource("/$name")!!.readText()

class DeezerClientTest {
    private fun client(vararg a: Pair<String, String>) = FakeWeb(a.associate { it.first to (200 to it.second) })

    @Test fun artistImageIsPictureXlOnDzcdnForAnExactNormalizedName() = runTest {
        val web = client("search/artist" to resource("deezer_artist_search.json"))
        val artist = DeezerClient(web.http).findArtist(" LAMP ")!!
        assertEquals(81875L, artist.id)
        assertTrue(artist.imageUrl!!.endsWith("1000x1000-000000-80-0-0.jpg"))
        assertEquals(DeezerClient.BASE + "search/artist", web.requests.single().url.toString().substringBefore('?'))
        assertEquals("Otobit/1.0 ( https://github.com/JuanD-coder )", web.requests.single().header("User-Agent"))
    }

    @Test fun aPartialNameIsNotAMatch() = runTest {
        val web = client("search/artist" to resource("deezer_artist_search.json"))
        assertNull(DeezerClient(web.http).findArtist("Lam"))
        assertNull(DeezerClient(web.http).findArtist("Lamp Blank Extra"))
    }

    @Test fun theBlankPlaceholderAndForeignHostsAreRejectedButTheIdIsKept() = runTest {
        val blank = """{"data":[{"id":7,"name":"X","picture_big":"https://cdn-images.dzcdn.net/images/artist//500x500.jpg","picture_xl":"https://cdn-images.dzcdn.net/images/artist//1000x1000.jpg"}]}"""
        assertNull(DeezerClient(client("search/artist" to blank).http).findArtist("X")!!.imageUrl)
        assertEquals(7L, DeezerClient(client("search/artist" to blank).http).findArtist("X")!!.id)
        assertNull(DeezerClient.usableImage("https://evil.example/dzcdn.net/a.jpg", "http://cdn-images.dzcdn.net/a.jpg", "https://notdzcdn.net/a.jpg"))
        assertEquals("https://cdn-images.dzcdn.net/b.jpg", DeezerClient.usableImage(null, "https://cdn-images.dzcdn.net/b.jpg"))
    }

    @Test fun fallsBackToPictureBigWhenXlIsMissing() = runTest {
        val body = """{"data":[{"id":7,"name":"X","picture_big":"https://cdn-images.dzcdn.net/b.jpg"}]}"""
        assertEquals("https://cdn-images.dzcdn.net/b.jpg", DeezerClient(client("search/artist" to body).http).findArtist("X")!!.imageUrl)
    }

    @Test fun searchesTracksWithPlainWords_becauseTheFiltersFindNothing() = runTest {
        val web = client("/search?" to resource("deezer_track_search.json"))
        val tracks = DeezerClient(web.http).searchTracks("Yume Utsutsu", "Lamp")
        val q = web.requests.single().url.queryParameter("q")
        assertEquals("Lamp Yume Utsutsu", q)
        assertEquals("Yume Utsutsu", tracks.first().title)
        assertEquals("Lamp", tracks.first().artist)
        assertEquals(315L, tracks.first().durationSec)
        assertEquals(63464932L, tracks.first().albumId)
        assertTrue(tracks.first().coverXl!!.contains("1000x1000"))
    }

    @Test fun releaseYearComesFromTheAlbumDate() = runTest {
        val web = client("/album/63464932" to """{"id":63464932,"release_date":"2008-12-03"}""")
        assertEquals(2008, DeezerClient(web.http).releaseYear(63464932))
    }

    @Test(expected = IOException::class) fun aMalformedAnswerIsAnIOException() = runTest {
        DeezerClient(client("search/artist" to "<html>").http).findArtist("X")
    }

    @Test(expected = IOException::class) fun anHttpErrorIsAnIOException() = runTest {
        DeezerClient(FakeWeb(mapOf("search/artist" to (500 to "boom"))).http).findArtist("X")
    }

    @Test fun aTitleSearchThatFailsOnceIsTriedAgain() = runTest {
        var calls = 0
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            if (++calls == 1) throw IOException("hiccup")
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("x")
                .body("""{"data":[{"id":1,"title":"Song","artist":{"id":7,"name":"Lamp"}}]}""".toResponseBody("application/json".toMediaType())).build()
        }.build()
        assertEquals(7L, DeezerClient(http).singerOf("Lamp", listOf("Song")))
    }
}
