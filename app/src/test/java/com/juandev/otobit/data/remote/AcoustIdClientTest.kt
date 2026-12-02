package com.juandev.otobit.data.remote

import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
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

class AcoustIdClientTest {
    private class Fake(val answers: MutableList<Pair<Int, String>>) {
        var now = 0L
        val requests = mutableListOf<Request>()
        val pauses = mutableListOf<Long>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            requests += chain.request()
            val (code, body) = answers.removeAt(0)
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val client = AcoustIdClient(http, { now }, { pauses += it; now += it }, AcoustIdClient.URL)
    }

    private val ok = """
        {"status":"ok","results":[
          {"id":"low","score":0.4,"recordings":[
            {"id":"r2","title":"Song B","artists":[{"id":"a","name":"Artist"}],"releasegroups":[{"id":"g","title":"B Single","type":"Single"}]}]},
          {"id":"top","score":0.97,"recordings":[
            {"id":"r1","title":"Song A","artists":[{"id":"a","name":"Artist"},{"id":"b","name":"Guest"}],
             "releasegroups":[{"id":"g1","title":"A Single","type":"Single"},{"id":"g2","title":"The Album","type":"Album"}]},
            {"id":"r2","title":"Song B","artists":[],"releasegroups":[]}]}]}
    """.trimIndent()

    @Test fun postsTheFormWithAUserAgent() = runTest {
        val f = Fake(mutableListOf(200 to ok))
        f.client.lookup("fake-key", "AQAA-fp", 215)
        val r = f.requests.single()
        val form = r.body as FormBody
        assertEquals("https://api.acoustid.org/v2/lookup", r.url.toString())
        assertTrue(r.header("User-Agent")!!.startsWith("Otobit/"))
        assertEquals(
            mapOf(
                "client" to "fake-key", "duration" to "215", "fingerprint" to "AQAA-fp",
                "meta" to "recordings releasegroups compress", "format" to "json",
            ),
            (0 until form.size).associate { form.name(it) to form.value(it) },
        )
    }

    @Test fun bestScoreFirstDedupedByRecordingWithTheAlbumGroup() = runTest {
        val m = Fake(mutableListOf(200 to ok)).client.lookup("k", "fp", 10)
        assertEquals(listOf("r1", "r2"), m.map { it.recordingId })
        assertEquals(listOf(0.97, 0.97), m.map { it.score })
        assertEquals("Song A", m[0].title)
        assertEquals("Artist, Guest", m[0].artist)
        assertEquals("The Album", m[0].album)
        assertNull(m[1].artist)
        assertNull(m[1].album)
    }

    @Test fun keepsAtMostTen() = runTest {
        val recs = (1..15).joinToString(",") { """{"id":"r$it"}""" }
        val m = Fake(mutableListOf(200 to """{"status":"ok","results":[{"score":0.5,"recordings":[$recs]}]}""")).client.lookup("k", "fp", 1)
        assertEquals(10, m.size)
    }

    @Test fun noResultsIsAnEmptyList() = runTest {
        assertTrue(Fake(mutableListOf(200 to """{"status":"ok","results":[]}""")).client.lookup("k", "fp", 1).isEmpty())
    }

    @Test fun errorCode4IsAnInvalidKeyEvenOnHttp400() = runTest {
        val f = Fake(mutableListOf(400 to """{"status":"error","error":{"code":4,"message":"invalid API key"}}"""))
        try { f.client.lookup("bad", "fp", 1); error("no exception") } catch (e: InvalidAcoustIdKeyException) { /* expected */ }
    }

    @Test fun otherErrorsAreAcoustIdExceptionsWithoutSecrets() = runTest {
        for (answer in listOf(500 to "<html>oops</html>", 400 to """{"status":"error","error":{"code":3,"message":"bad fp"}}""")) {
            try {
                Fake(mutableListOf(answer)).client.lookup("secret-key", "secret-fp", 1); error("no exception")
            } catch (e: AcoustIdException) {
                assertTrue(!e.message!!.contains("secret"))
            }
        }
    }

    @Test(expected = IOException::class)
    fun transportFailureIsAnIOException() = runTest {
        val http = OkHttpClient.Builder().addInterceptor { throw IOException("down") }.build()
        AcoustIdClient(http, { 0L }, { }, AcoustIdClient.URL).lookup("k", "fp", 1)
    }

    @Test fun allowsAtMostThreeRequestsPerSecond() = runTest {
        val f = Fake(mutableListOf(200 to ok, 200 to ok))
        f.client.lookup("k", "fp", 1)
        f.now += 100
        f.client.lookup("k", "fp", 1)
        assertEquals(listOf(234L), f.pauses)
    }
}
