package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.data.remote.CoverArtChecker
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.data.remote.resource
import com.juandev.otobit.presentation.fakeSpotifyClient
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Search that finds the closest results instead of nothing: staged MusicBrainz queries, weak results kept. */
class FuzzySearchTest {
    private val empty = """{"count":0,"recordings":[]}"""

    private class Web(private val mb: (String) -> String?, private val deezer: (() -> String)? = null) {
        val mbQueries = mutableListOf<String>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val r: Request = chain.request()
            val body = when (r.url.host) {
                "musicbrainz.org" -> { mbQueries += r.url.queryParameter("query").orEmpty(); mb(mbQueries.last()) ?: throw IOException("mb down") }
                "api.deezer.com" -> deezer?.invoke() ?: throw IOException("deezer down")
                else -> "" // cover art: no art
            }
            val code = if (r.url.host == "coverartarchive.org") 404 else 200
            Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        fun repo() = MetadataSearchRepositoryImpl(MusicBrainzClient(http, { 0L }, {}), DeezerClient(http), CoverArtChecker(http), fakeSpotifyClient(http), com.juandev.otobit.data.remote.ITunesClient(http))
    }

    @Test fun anExactMissFallsBackToTheLooseTitleStageAndStopsWhenGoodResultsExist() = runTest {
        val web = Web({ q -> if (q.startsWith("recording:\"")) empty else resource("musicbrainz_recordings.json") })
        val found = web.repo().search("Yume Utsutsu", "Arbol", null, 100_000) // wrong length: the duration filter used to kill it
        assertTrue(found.isNotEmpty())
        assertEquals("Yume Utsutsu", found.first().title)
        assertTrue(found.first().score >= MatchScorer.DEFAULT_THRESHOLD)
        assertEquals(3, web.mbQueries.size) // exact + exact without artist + loose; no further stage once good
        assertTrue(web.mbQueries.last().startsWith("recording:(yume OR utsutsu) AND artist:"))
    }

    @Test fun aMessyFileNameIsSplitIntoArtistAndTitle() = runTest {
        val web = Web({ q -> if (q.startsWith("recording:\"")) empty else resource("musicbrainz_recordings.json") })
        val found = web.repo().search("03 - Arbol - Yume Utsutsu (320kbps)_[Official Video].mp3", "<unknown>", null, null)
        assertEquals("Arbol", found.first().artist)
        assertTrue(found.first().score >= MatchScorer.DEFAULT_THRESHOLD)
        assertEquals("""recording:(yume OR utsutsu) AND artist:(arbol~1)""", web.mbQueries.last())
    }

    @Test fun whenTheTitleFindsNothingTheArtistsRecordingsComeBackWeakAndSortedWithinTheBound() = runTest {
        val web = Web({ q -> if (q.startsWith("artist:")) resource("musicbrainz_recordings.json") else empty }, deezer = { """{"data":[]}""" })
        val found = web.repo().search("Totally Wrong Title", "Arbol", null, null)
        assertTrue(found.isNotEmpty())
        assertTrue(found.all { MatchScorer.isWeak(it) }) // kept and labelled, not dropped
        assertEquals(found.sortedByDescending { it.score }, found)
        assertEquals("""artist:(arbol~1)""", web.mbQueries.last())
        assertTrue("requests per search are bounded", web.mbQueries.size <= 5)
    }

    @Test fun oneStageFailingKeepsWhatWasFound() = runTest {
        var n = 0
        val web = Web({ if (++n == 1) empty else null }, deezer = { resource("deezer_track_search.json") })
        // MusicBrainz answers the exact stage with nothing, then goes down; Deezer still delivers.
        val found = web.repo().search("Yume Utsutsu", null, null, null)
        assertTrue(found.isNotEmpty())
        assertEquals("deezer", found.first().source)
    }

    @Test fun aRecognizedRecordingIsLookedUpByIdIntoCandidates() = runTest {
        val body = """{"id":"r1","title":"T","length":200000,"artist-credit":[{"name":"A","artist":{"id":"a1"}}],"releases":[{"id":"rel","title":"Alb"}]}"""
        val web = Web({ body })
        val found = web.repo().recordingCandidates("r1")
        assertEquals("r1", found.single().ids.recording)
        assertEquals("Alb", found.single().album)
        try { Web({ null }).repo().recordingCandidates("r1"); org.junit.Assert.fail() } catch (e: IOException) { }
    }
}
