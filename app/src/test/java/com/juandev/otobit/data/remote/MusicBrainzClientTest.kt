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

class MusicBrainzClientTest {

    private class Fake(val answers: MutableList<Pair<Int, String>>) {
        var now = 0L
        val requests = mutableListOf<Request>()
        val times = mutableListOf<Long>()
        val pauses = mutableListOf<Long>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request(); times += now
            val (code, body) = answers.removeAt(0)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val client = MusicBrainzClient(http, { now }, { pauses += it; now += it })
    }

    private val empty = """{"count":0,"recordings":[]}"""
    private fun fixture() = javaClass.getResource("/musicbrainz_recordings.json")!!.readText()

    @Test
    fun escapesQuotesAndBackslashesInsidePhrases() {
        assertEquals("""recording:"Say \"hi\" \\ bye" AND artist:"AC/DC"""", MusicBrainzClient.buildQuery("""Say "hi" \ bye""", "AC/DC", null))
    }

    @Test
    fun addsDurationWindowOnlyWhenKnown() {
        assertEquals("""recording:"T" AND artist:"A" AND dur:[295000 TO 305000]""", MusicBrainzClient.buildQuery("T", "A", 300_000))
        assertEquals("""recording:"T"""", MusicBrainzClient.buildQuery("T", null, null))
        assertEquals("""recording:"T" AND dur:[0 TO 5100]""", MusicBrainzClient.buildQuery("T", null, 100))
    }

    @Test
    fun sendsUserAgentJsonAndLimit() = runTest {
        val f = Fake(mutableListOf(200 to fixture()))
        f.client.searchRecordings("Yume Utsutsu", "Arbol", 397_000)
        val url = f.requests.single().url
        assertEquals("Otobit/1.0 ( https://github.com/JuanD-coder )", f.requests.single().header("User-Agent"))
        assertEquals("musicbrainz.org", url.host)
        assertEquals("/ws/2/recording", url.encodedPath)
        assertEquals("json", url.queryParameter("fmt"))
        assertEquals("10", url.queryParameter("limit"))
        assertEquals("""recording:"Yume Utsutsu" AND artist:"Arbol" AND dur:[392000 TO 402000]""", url.queryParameter("query"))
    }

    @Test
    fun parsesRecordingFromRealResponse() = runTest {
        val r = Fake(mutableListOf(200 to fixture())).client.searchRecordings("Yume Utsutsu").first()
        assertEquals("ab6d5296-4fad-4308-8f0f-6bbacb5d6bef", r.id)
        assertEquals("Yume Utsutsu", r.title)
        assertEquals(397_000L, r.lengthMs)
        assertEquals("Arbol", r.artist)
        assertEquals("66188f23-a995-43ec-82f8-27610e6bfce9", r.artistId)
        assertEquals("2007-11-19", r.firstReleaseDate)
        val rel = r.releases.single()
        assertEquals("a7f1552d-f6ee-4a5c-852c-fe9ef21a5238", rel.id)
        assertEquals("You Travelled My Heart Inside Out", rel.title)
        assertEquals("ES", rel.country)
        assertEquals(10, rel.trackCount)
        assertEquals(6, rel.trackNumber)
        assertEquals(1, rel.discNumber)
        assertEquals("39537fe8-db17-3f8d-86c0-e0e0e5218b35", rel.releaseGroupId)
        assertEquals("Album", rel.primaryType)
    }

    @Test
    fun parsesJoinedCreditsTagsAndIsrcs() = runTest {
        val body = """{"recordings":[{"id":"r","title":"T","artist-credit":[{"name":"A","joinphrase":" feat. ","artist":{"id":"a1"}},{"name":"B","artist":{"id":"a2"}}],
            "isrcs":["JPAB1234567"],"tags":[{"count":1,"name":"pop"},{"count":5,"name":"city pop"},{"count":3,"name":"jazz"}]}]}"""
        val r = Fake(mutableListOf(200 to body)).client.searchRecordings("T").single()
        assertEquals("A feat. B", r.artist)
        assertEquals("a1", r.artistId)
        assertEquals(listOf("JPAB1234567"), r.isrcs)
        assertEquals(listOf("city pop", "jazz", "pop"), r.tags)
    }

    @Test
    fun emptyFirstPassRetriesWithoutArtistClause() = runTest {
        val f = Fake(mutableListOf(200 to empty, 200 to fixture()))
        val found = f.client.searchRecordings("Yume Utsutsu", "Nobody", 397_000)
        assertEquals(2, f.requests.size)
        assertEquals("""recording:"Yume Utsutsu" AND dur:[392000 TO 402000]""", f.requests[1].url.queryParameter("query"))
        assertTrue(found.isNotEmpty())
    }

    @Test
    fun noSecondPassWithoutArtistAndNeverMoreThanTwo() = runTest {
        val a = Fake(mutableListOf(200 to empty))
        assertTrue(a.client.searchRecordings("T").isEmpty())
        assertEquals(1, a.requests.size)
        val b = Fake(mutableListOf(200 to empty, 200 to empty))
        assertTrue(b.client.searchRecordings("T", "A").isEmpty())
        assertEquals(2, b.requests.size)
    }

    @Test
    fun spacesRequestsAtLeastOneSecondApart() = runTest {
        val f = Fake(mutableListOf(200 to empty, 200 to empty))
        f.client.searchRecordings("T", "A")
        assertEquals(1, f.pauses.size)
        assertTrue(f.times[1] - f.times[0] >= 1000)
    }

    @Test
    fun retriesOnceAfter503() = runTest {
        val f = Fake(mutableListOf(503 to """{"error":"busy"}""", 200 to fixture()))
        assertTrue(f.client.searchRecordings("Yume Utsutsu").isNotEmpty())
        assertEquals(2, f.requests.size)
        assertTrue(f.times[1] - f.times[0] >= 1500)
    }

    @Test
    fun secondConsecutive503SurfacesAsIOException() = runTest {
        val f = Fake(mutableListOf(503 to "busy", 503 to "busy"))
        val failure = runCatching { f.client.searchRecordings("T") }.exceptionOrNull()
        assertTrue(failure is IOException)
        assertEquals(2, f.requests.size)
    }

    @Test(expected = IOException::class)
    fun otherHttpErrorsAreIOException() = runTest {
        Fake(mutableListOf(500 to "x")).client.searchRecordings("T")
    }

    @Test(expected = IOException::class)
    fun malformedBodyIsIOException() = runTest {
        Fake(mutableListOf(200 to "<html>captive portal</html>")).client.searchRecordings("T")
    }

    @Test
    fun looseQueryIsAnyTitleWordAndEveryArtistWord() {
        assertEquals("""recording:(yume OR utsutsu) AND artist:(arbol~1)""", MusicBrainzClient.buildLooseQuery("Yume, Utsutsu!", "Arbol"))
        assertEquals("""recording:(yume OR utsutsu)""", MusicBrainzClient.buildLooseQuery("Yume Utsutsu", null))
        assertEquals("""artist:(arbol~1)""", MusicBrainzClient.buildLooseQuery(null, "Arbol"))
        // Short words and other scripts are exact (one letter would change them); AND/OR/NOT in a name are plain words.
        assertEquals("""recording:(live OR and OR die) AND artist:(the AND pillow~1)""", MusicBrainzClient.buildLooseQuery("Live AND Die", "the pillow"))
        assertEquals("""artist:(宇多田ヒカル)""", MusicBrainzClient.buildLooseQuery(null, "宇多田ヒカル"))
        assertNull(MusicBrainzClient.buildLooseQuery("!!!", " "))
    }

    @Test
    fun looseSearchIsOneRequestWithoutDurationAndHonoursTheLimit() = runTest {
        val f = Fake(mutableListOf(200 to fixture()))
        assertTrue(f.client.searchLoose(null, "Arbol", limit = 25).isNotEmpty())
        val url = f.requests.single().url
        assertEquals("""artist:(arbol~1)""", url.queryParameter("query"))
        assertEquals("25", url.queryParameter("limit"))
        assertTrue(Fake(mutableListOf()).also { it.client.searchLoose("!!!", null) }.requests.isEmpty())
    }

    @Test
    fun recordingLookupByIdParsesTheRecording() = runTest {
        val body = """{"id":"r1","title":"T","length":200000,"artist-credit":[{"name":"A","artist":{"id":"a1"}}],
            "releases":[{"id":"rel","title":"Alb","release-group":{"id":"rg","primary-type":"Album"}}],"isrcs":["X1"],"tags":[{"name":"pop","count":2}]}"""
        val f = Fake(mutableListOf(200 to body))
        val r = f.client.recording("r1")
        val url = f.requests.single().url
        assertEquals("/ws/2/recording/r1", url.encodedPath)
        assertEquals("artists+releases+release-groups+isrcs+tags", url.encodedQuery!!.substringAfter("inc=").substringBefore("&"))
        assertEquals("A", r.artist)
        assertEquals("Alb", r.releases.single().title)
        assertEquals(listOf("pop"), r.tags)
    }
}
