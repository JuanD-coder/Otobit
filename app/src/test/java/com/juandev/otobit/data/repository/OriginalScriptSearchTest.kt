package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.core.metadata.languageFromIso3
import com.juandev.otobit.core.metadata.languageName
import com.juandev.otobit.core.metadata.languageOf
import com.juandev.otobit.data.remote.CoverArtChecker
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.FakeWeb
import com.juandev.otobit.data.remote.ITunesClient
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.presentation.fakeSpotifyClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** A song tagged in romaji is found, and its Japanese title with it. */
class OriginalScriptSearchTest {
    private fun track(id: Long, title: String, artist: String, album: String, ms: Long, genre: String) =
        """{"trackId":$id,"trackName":"$title","artistName":"$artist","collectionName":"$album","releaseDate":"2016-09-21T12:00:00Z",
        "trackNumber":1,"discNumber":1,"trackCount":4,"trackTimeMillis":$ms,"primaryGenreName":"$genre","artworkUrl100":"https://is1-ssl.mzstatic.com/a/100x100bb.jpg"}"""
    private fun page(vararg t: String) = 200 to """{"results":[${t.joinToString(",")}]}"""
    private val us = page(track(1, "Koi wo Shita nowa", "aiko", "Koi wo Shita nowa - EP", 362_067, "J-Pop"), track(2, "Binetsu", "aiko", "Koi wo Shita nowa - EP", 362_500, "J-Pop"))
    private val jp = page(track(1, "恋をしたのは", "aiko", "恋をしたのは - EP", 362_067, "J-Pop"), track(2, "微熱", "aiko", "恋をしたのは - EP", 362_500, "J-Pop"))
    private val store = arrayOf("itunes.apple.com/search?media=music&entity=song&limit=10&country=US" to us, "itunes.apple.com/lookup?id=1%2C2&country=JP" to jp)
    private val noDeezer = "api.deezer.com" to (200 to """{"data":[]}""")
    private val emptyMb = 200 to """{"recordings":[]}"""

    private fun search(vararg a: Pair<String, Pair<Int, String>>): Pair<MetadataSearchRepositoryImpl, FakeWeb> {
        val web = FakeWeb(a.toMap() + ("coverartarchive" to (404 to "")))
        return MetadataSearchRepositoryImpl(
            MusicBrainzClient(web.http, { 0L }, {}), DeezerClient(web.http), CoverArtChecker(web.http), fakeSpotifyClient(web.http), ITunesClient(web.http),
        ) to web
    }

    @Test fun aRomajiTitleFindsTheJapaneseOne_andMusicBrainzIsAskedWithIt() = runTest {
        val native = "%22%E6%81%8B" // recording:"恋…
        val mb = 200 to """{"recordings":[{"id":"r1","title":"恋をしたのは","length":362000,"artist-credit":[{"name":"aiko","artist":{"id":"mb-aiko"}}],"releases":[]}]}"""
        val (repo, _) = search(*store, noDeezer, native to mb, "musicbrainz.org" to emptyMb)
        val found = repo.search("koi wo shita no wa", "aiko", null, 362_000)
        val apple = found.first { it.source == "itunes" }
        assertEquals("恋をしたのは", apple.title)
        assertEquals("恋をしたのは", apple.album)
        assertEquals("ja", apple.language)
        assertEquals(2016, apple.year)
        assertEquals("https://is1-ssl.mzstatic.com/a/1200x1200bb.jpg", apple.coverUrlLarge)
        assertTrue(apple.score >= MatchScorer.DEFAULT_THRESHOLD)
        val mbHit = found.first { it.source == "musicbrainz" }
        assertEquals("mb-aiko", mbHit.ids.artist)
        assertTrue(mbHit.score >= MatchScorer.DEFAULT_THRESHOLD)
        // Same artist and length, but its romaji says it is another song.
        assertTrue(found.first { it.title == "微熱" }.score < MatchScorer.DEFAULT_THRESHOLD)
    }

    @Test fun anotherSongOfTheArtistWithTheSameLengthDoesNotStopTheSearch() = runTest {
        // The artist-only stage, reached when the stores don't help, brings a kanji title of the same length: a guess, not an answer.
        val guess = 200 to """{"recordings":[{"id":"r2","title":"微熱","length":362000,"artist-credit":[{"name":"aiko"}],"releases":[]}]}"""
        val (repo, web) = search(*store, noDeezer, "query=artist" to guess, "musicbrainz.org" to emptyMb)
        val found = repo.search("koi wo shita nowa", "aiko", null, 362_000)
        assertEquals("恋をしたのは", found.first().title)
        assertTrue(found.none { it.ids.recording == "r2" && it.score >= MatchScorer.DEFAULT_THRESHOLD })
        assertTrue(web.requests.any { it.url.host == "itunes.apple.com" })
        val (alone, _) = search(noDeezer, "query=artist" to guess, "musicbrainz.org" to emptyMb)
        assertTrue(alone.search("koi wo shita nowa", "aiko", null, 362_000).first { it.ids.recording == "r2" }.score < MatchScorer.DEFAULT_THRESHOLD)
    }

    @Test fun oneFailingSourceDoesNotStopTheOther() = runTest {
        val (onlyStore, _) = search(*store)
        assertEquals("恋をしたのは", onlyStore.search("koi wo shita nowa", "aiko", null, 362_000).first().title)
        val (halfStore, _) = search(store[0], noDeezer, "musicbrainz.org" to emptyMb) // the Japanese lookup fails
        val plain = halfStore.search("koi wo shita nowa", "aiko", null, 362_000).first()
        assertEquals("Koi wo Shita nowa", plain.title)
        assertNull(plain.altTitle)
        assertEquals("ja", plain.language) // its genre is J-Pop
    }

    @Test fun theUsersSpellingOfTheArtistStays() = runTest {
        val a = page(track(1, "Koi", "Gen Hoshino", "Koi", 250_000, "J-Pop")); val b = page(track(1, "恋", "星野源", "恋", 250_000, "J-Pop"))
        val (repo, _) = search("country=US" to a, "lookup?id=1&country=JP" to b, noDeezer, "musicbrainz.org" to emptyMb)
        val top = repo.search("Koi", "gen hoshino", null, 250_000).first()
        assertEquals("恋", top.title)
        assertEquals("Gen Hoshino", top.artist)
    }

    @Test fun aWesternTrackKeepsItsTitle_andJapaneseTextAsksTheJapaneseStoreFirst() = runTest {
        val west = page(track(1, "Creep", "Radiohead", "Pablo Honey", 238_000, "Alternative"))
        val web = FakeWeb(mapOf("itunes.apple.com" to west))
        val c = ITunesClient(web.http).searchTracks("Creep", "Radiohead").single()
        assertEquals("Creep", c.title); assertNull(c.altTitle); assertNull(c.language)
        ITunesClient(web.http).searchTracks("恋をしたのは", "aiko")
        assertEquals("JP", web.requests[2].url.queryParameter("country"))
        try { ITunesClient(FakeWeb(mapOf("itunes" to (200 to "<html>"))).http).searchTracks("x", null); org.junit.Assert.fail() } catch (e: IOException) { }
    }

    @Test fun languagesComeFromTheScriptOrTheirCodes() {
        assertEquals("ja", languageOf("恋をしたのは", "aiko")); assertEquals("ko", languageOf(null, "밤편지"))
        assertNull(languageOf("恋", "Creep"))
        assertEquals("ja", languageFromIso3("jpn")); assertNull(languageFromIso3("mul")); assertNull(languageFromIso3(null))
        assertEquals("Japanese", languageName("ja"))
    }
}
