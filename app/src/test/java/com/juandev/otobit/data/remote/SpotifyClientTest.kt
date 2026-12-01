package com.juandev.otobit.data.remote

import com.juandev.otobit.domain.repository.SpotifyCredentials
import com.juandev.otobit.presentation.FakeSpotifyCredentials
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/** Scripted Spotify: [api] answers each API call in order (the last one repeats); every token request gets a new token. */
internal class SpotifyWeb(private vararg val api: Triple<Int, String, String?>, private val tokenCode: Int = 200) {
    val requests = mutableListOf<Request>()
    val tokenBodies = mutableListOf<String>()
    val bearers = mutableListOf<String>()
    private var apiCalls = 0
    val http = OkHttpClient.Builder().addInterceptor { chain ->
        val r = chain.request()
        requests += r
        val (code, body, retryAfter) = if (r.url.host == "accounts.spotify.com") {
            tokenBodies += Buffer().also { r.body!!.writeTo(it) }.readUtf8()
            Triple(tokenCode, """{"access_token":"fake-token-${tokenBodies.size}","token_type":"Bearer","expires_in":3600}""", null)
        } else {
            bearers += r.header("Authorization").orEmpty()
            api[minOf(apiCalls++, api.size - 1)]
        }
        Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("x").apply { retryAfter?.let { header("Retry-After", it) } }
            .body(body.toResponseBody("application/json".toMediaType())).build()
    }.build()
    val apiRequests get() = requests.filter { it.url.host == "api.spotify.com" }
    val tokenRequests get() = requests.filter { it.url.host == "accounts.spotify.com" }
}

private fun ok(body: String) = Triple(200, body, null as String?)

class SpotifyClientTest {
    private val creds = SpotifyCredentials("fake-client-id", "fake-client-secret")
    private fun client(web: SpotifyWeb, clock: () -> Long = { 0L }, store: FakeSpotifyCredentials = FakeSpotifyCredentials(creds)) =
        SpotifyClient(SpotifyAuth(web.http, clock), web.http, store, 0L)

    @Test fun trackSearchSendsTheDocumentedRequestAndParsesEveryField() = runTest {
        val web = SpotifyWeb(ok(resource("spotify_track_search.json")))
        val hits = client(web).searchTracks("Yume Utsutsu", "Lamp")
        val req = web.apiRequests.single()
        assertEquals("track", req.url.queryParameter("type"))
        assertEquals("10", req.url.queryParameter("limit"))
        assertEquals("track:\"Yume Utsutsu\" artist:\"Lamp\"", req.url.queryParameter("q"))
        assertEquals("Bearer fake-token-1", req.header("Authorization"))
        val t = hits.first()
        assertEquals("Yume Utsutsu", t.title)
        assertEquals(listOf("Lamp", "Guest"), t.artists)
        assertEquals("Lamp Genso", t.album)
        assertEquals("2008-12-03", t.releaseDate)
        assertEquals(11, t.totalTracks)
        assertEquals("album", t.albumType)
        assertEquals(7, t.trackNumber)
        assertEquals(1, t.discNumber)
        assertEquals(315_000L, t.durationMs)
        assertEquals("https://open.spotify.com/track/5FAKETRACKID000000001", t.url)
        assertEquals("JPFAKE0800001", t.isrc)
        assertEquals("https://i.scdn.co/image/ab67616d0000b273fake640", t.coverUrlLarge)
        assertEquals("https://i.scdn.co/image/ab67616d00001e02fake300", t.coverUrl)
        assertNull(hits[1].coverUrlLarge)
        assertNull(hits[1].isrc)
    }

    @Test fun tokenRequestIsClientCredentialsWithBasicAuth() = runTest {
        val web = SpotifyWeb(ok("""{"tracks":{"items":[]}}"""))
        client(web).searchTracks("x", null)
        val token = web.tokenRequests.single()
        assertEquals("POST", token.method)
        assertEquals("Basic " + java.util.Base64.getEncoder().encodeToString("fake-client-id:fake-client-secret".toByteArray()), token.header("Authorization"))
        assertEquals("grant_type=client_credentials", web.tokenBodies.single())
    }

    @Test fun theTokenIsReusedUntilItsExpiryMarginThenRefreshed() = runTest {
        var now = 0L
        val web = SpotifyWeb(ok("""{"tracks":{"items":[]}}"""))
        val c = client(web, { now })
        c.searchTracks("a", null)
        now = 3_569_000 // 31 s before expiry
        c.searchTracks("b", null)
        assertEquals(1, web.tokenRequests.size)
        now = 3_571_000 // 29 s before expiry
        c.searchTracks("c", null)
        assertEquals(2, web.tokenRequests.size)
        assertEquals(listOf("Bearer fake-token-1", "Bearer fake-token-1", "Bearer fake-token-2"), web.bearers)
    }

    @Test fun a401RefreshesTheTokenOnceAndRetries() = runTest {
        val web = SpotifyWeb(Triple(401, "{}", null), ok("""{"tracks":{"items":[]}}"""))
        assertTrue(client(web).searchTracks("a", null).isEmpty())
        assertEquals(2, web.tokenRequests.size)
        assertEquals(listOf("Bearer fake-token-1", "Bearer fake-token-2"), web.bearers)
    }

    @Test fun aSecond401IsAnIOException() = runTest {
        val web = SpotifyWeb(Triple(401, "{}", null))
        try { client(web).searchTracks("a", null); fail() } catch (e: IOException) { assertTrue(e.message!!.contains("401")) }
        assertEquals(2, web.apiRequests.size)
    }

    @Test fun a429WaitsForRetryAfterOnceAndRetries() = runTest {
        val web = SpotifyWeb(Triple(429, "{}", "2"), ok("""{"tracks":{"items":[]}}"""))
        val c = SpotifyClient(SpotifyAuth(web.http, { 0L }), web.http, FakeSpotifyCredentials(creds), 5_000L)
        val before = testScheduler.currentTime
        assertTrue(c.searchTracks("a", null).isEmpty())
        assertEquals(2_000L, testScheduler.currentTime - before)
        assertEquals(2, web.apiRequests.size)
    }

    @Test fun aSecond429IsAnIOException() = runTest {
        val web = SpotifyWeb(Triple(429, "{}", "0"))
        try { client(web).searchTracks("a", null); fail() } catch (e: IOException) { assertTrue(e.message!!.contains("429")) }
        assertEquals(2, web.apiRequests.size)
    }

    @Test fun otherErrorsAndBadBodiesAreIOExceptions() = runTest {
        for (api in listOf(Triple(500, "{}", null as String?), ok("not json"))) {
            try { client(SpotifyWeb(api)).searchTracks("a", null); fail() } catch (e: IOException) { assertNotNull(e.message) }
        }
    }

    @Test fun notConnectedMakesNoRequestAtAll() = runTest {
        val web = SpotifyWeb(ok("{}"))
        val c = client(web, store = FakeSpotifyCredentials(null))
        assertFalse(c.isConnected())
        try { c.searchTracks("a", null); fail() } catch (e: IOException) { assertNotNull(e.message) }
        assertTrue(web.requests.isEmpty())
    }

    @Test fun artistSearchNeedsAnExactNameAndPicksTheLargestHttpsImage() = runTest {
        val web = SpotifyWeb(ok(resource("spotify_artist_search.json")))
        val c = client(web)
        val lamp = c.findArtist(" LAMP ")!!
        assertEquals("0FAKEARTISTID00000001", lamp.id)
        assertEquals("https://i.scdn.co/image/fakelamp640", lamp.imageUrl)
        assertEquals("https://open.spotify.com/artist/0FAKEARTISTID00000001", lamp.url)
        assertEquals("artist", web.apiRequests.first().url.queryParameter("type"))
        assertNull(c.findArtist("Lam"))
    }

    @Test fun artistByIdHitsTheDocumentedPath() = runTest {
        val web = SpotifyWeb(ok("""{"id":"0FAKE","name":"Lamp","images":[],"external_urls":{"spotify":"https://open.spotify.com/artist/0FAKE"}}"""))
        val a = client(web).artist("0FAKE")
        assertEquals("/v1/artists/0FAKE", web.apiRequests.single().url.encodedPath)
        assertNull(a.imageUrl)
        assertEquals("https://open.spotify.com/artist/0FAKE", a.url)
    }

    @Test fun tokenEndpoint400Or401IsInvalidCredentials() = runTest {
        for (code in listOf(400, 401)) {
            val auth = SpotifyAuth(SpotifyWeb(ok("{}"), tokenCode = code).http, { 0L })
            try { auth.verify(creds); fail() } catch (e: InvalidSpotifyCredentialsException) { assertFalse(e.message!!.contains("fake-client")) }
        }
    }

    @Test fun credentialsNeverPrintTheirValues() {
        assertFalse(creds.toString().contains("fake-client"))
    }

    @Test fun anInteractiveSearchNeverSleepsOnA429() = runTest {
        val web = SpotifyWeb(Triple(429, "{}", "5"), ok("""{"tracks":{"items":[]}}"""))
        val c = SpotifyClient(SpotifyAuth(web.http, { 0L }), web.http, FakeSpotifyCredentials(creds), 5_000L)
        val before = testScheduler.currentTime
        try { c.searchTracks("a", null, interactive = true); fail() } catch (e: IOException) { assertTrue(e.message!!.contains("429")) }
        assertEquals(0L, testScheduler.currentTime - before)
        assertEquals(1, web.apiRequests.size)
    }

    @Test fun givenCredentialsAreNotDecryptedAgain() = runTest {
        val store = FakeSpotifyCredentials(creds)
        val web = SpotifyWeb(ok("""{"tracks":{"items":[]}}"""))
        val c = client(web, store = store)
        c.searchTracks("a", null, creds)
        assertEquals(0, store.currentCalls)
    }

    @Test fun credentialsSpotifyRejectsMarkTheLinkInvalid() = runTest {
        val store = FakeSpotifyCredentials(creds)
        val web = SpotifyWeb(ok("{}"), tokenCode = 401)
        try { client(web, store = store).searchTracks("a", null); fail() } catch (e: InvalidSpotifyCredentialsException) { }
        assertTrue(store.invalid.value)
    }

    @Test fun onlySpotifyImageHostsAreAccepted() {
        fun pick(vararg urls: String) = SpotifyClient.pickImage(urls.mapIndexed { i, u -> SpotifyClient.ImageDto(u, 100 + i) })
        assertEquals("https://i.scdn.co/a", pick("https://i.scdn.co/a"))
        assertEquals("https://mosaic.scdn.co/a", pick("https://mosaic.scdn.co/a"))
        assertNull(pick("https://evil.example/i.scdn.co/a", "https://i.scdn.co.evil.example/a", "https://evilscdn.co/a", "http://i.scdn.co/a", "https://user@evil.example#.scdn.co/a"))
    }
}
