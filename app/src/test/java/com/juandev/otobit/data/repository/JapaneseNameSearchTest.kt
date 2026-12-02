package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.data.remote.CoverArtChecker
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.FakeWeb
import com.juandev.otobit.data.remote.ITunesClient
import com.juandev.otobit.data.remote.MusicBrainzClient
import com.juandev.otobit.presentation.fakeSpotifyClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/** A song tagged with its English name is found by its Japanese one; and songs of more than one artist. */
class JapaneseNameSearchTest {
    private fun track(id: Long, title: String, artist: String, ms: Long) =
        """{"trackId":$id,"trackName":"$title","artistName":"$artist","collectionName":"Album","trackTimeMillis":$ms,"primaryGenreName":"J-Pop"}"""
    private fun page(vararg t: String) = 200 to """{"results":[${t.joinToString(",")}]}"""
    private fun deezer(vararg t: Triple<String, String, Int>) = "api.deezer.com" to (200 to
        """{"data":[${t.mapIndexed { i, (title, artist, s) -> """{"id":${i + 1},"title":"$title","duration":$s,"artist":{"id":9,"name":"$artist"}}""" }.joinToString(",")}]}""")
    private val us = "search?media=music&entity=song&limit=10&country=US"
    private val jp = "search?media=music&entity=song&limit=10&country=JP"
    private val noDeezer = deezer()
    private val noMb = "musicbrainz.org" to (200 to """{"recordings":[]}""")

    private fun search(vararg a: Pair<String, Pair<Int, String>>): Pair<MetadataSearchRepositoryImpl, FakeWeb> {
        val web = FakeWeb(a.toMap() + ("coverartarchive" to (404 to "")))
        return MetadataSearchRepositoryImpl(
            MusicBrainzClient(web.http, { 0L }, {}), DeezerClient(web.http), CoverArtChecker(web.http), fakeSpotifyClient(web.http), ITunesClient(web.http),
        ) to web
    }

    /** The US store only has somebody else's cover; the Japanese one has the song, under its English name in the US. */
    private val telephone = arrayOf(
        us to page(track(1, "Telephone Number [Cover]", "Annie K.", 190_000)),
        jp to page(track(2, "テレフォン・ナンバー", "大橋純子", 238_000)),
        "lookup?id=2&country=US" to page(track(2, "Telephone Number", "Junko Ohashi", 238_000)),
        "lookup?id=1&country=JP" to page(),
    )

    @Test fun anEnglishTitleIsFoundInTheJapaneseStore() = runTest {
        val (repo, _) = search(*telephone, noDeezer, noMb)
        val top = repo.search("Telephone Number", "Junko Ohashi", null, 238_000).first()
        assertEquals("テレフォン・ナンバー", top.title)
        assertEquals("Junko Ohashi", top.artist) // the user's spelling
        assertTrue(top.score >= MatchScorer.DEFAULT_THRESHOLD)
    }

    private val night = arrayOf(us to page(track(5, "夜に駆ける", "YOASOBI", 261_000)), jp to page(), "lookup?id=5&country=JP" to page(track(5, "夜に駆ける", "YOASOBI", 261_000)))

    @Test fun aNameTwoServicesAgreeOnIsAnAnswer_andMusicBrainzIsAskedWithIt() = runTest {
        val mb = 200 to """{"recordings":[{"id":"r1","title":"夜に駆ける","length":261000,"artist-credit":[{"name":"YOASOBI","artist":{"id":"mb-y"}}],"releases":[]}]}"""
        val (repo, _) = search(*night, deezer(Triple("夜に駆ける", "YOASOBI", 261)), "%22%E5%A4%9C" to mb, noMb)
        val found = repo.search("Racing into the Night", "YOASOBI", null, 261_000)
        assertTrue(found.first { it.source == "itunes" }.score >= MatchScorer.DEFAULT_THRESHOLD)
        assertEquals("mb-y", found.first { it.source == "musicbrainz" }.ids.artist)
        assertTrue(found.first { it.source == "musicbrainz" }.score >= MatchScorer.DEFAULT_THRESHOLD)
    }

    @Test fun aNameOnlyOneServiceGivesIsJustASuggestion() = runTest {
        val (repo, _) = search(*night, noDeezer, noMb)
        val top = repo.search("Racing into the Night", "YOASOBI", null, 261_000).first()
        assertEquals("夜に駆ける", top.title)
        assertTrue(top.score < MatchScorer.DEFAULT_THRESHOLD)
    }

    @Test fun theJapaneseNamesOfASong_theOneMostServicesGiveFirst() = runTest {
        val (repo, web) = search(
            us to page(track(5, "群青", "YOASOBI", 261_500), track(6, "夜に駆ける", "YOASOBI", 261_000), track(7, "怪物", "YOASOBI", 206_000), track(8, "夜", "Someone Else", 261_000),
                track(9, "夜に駆ける（カラオケ）[Originally Performed By YOASOBI]", "YOASOBI", 261_000)),
            jp to page(), "lookup" to page(), deezer(Triple("夜に駆ける", "YOASOBI", 261)),
        )
        assertEquals(listOf("夜に駆ける", "群青"), repo.japaneseTitles("Racing into the Night", "YOASOBI", 261_000))
        assertTrue(web.requests.any { it.url.host == "api.deezer.com" && it.header("Accept-Language") == "ja" })
    }

    @Test fun aJapaneseNameComesWithoutItsVersion_andAnEnglishOneWithAJapaneseGuestIsNotOne() = runTest {
        val (repo, _) = search(
            us to page(track(1, "ハイブリッド レインボウ (30th version)", "the pillows", 240_000), track(2, "ハイブリッド レインボウ", "the pillows", 240_000), track(3, "Rainbow (feat. ひかり)", "the pillows", 240_000)),
            jp to page(), "lookup" to page(), noDeezer,
        )
        assertEquals(listOf("ハイブリッド レインボウ"), repo.japaneseTitles("Hybrid Rainbow", "the pillows", 240_000))
    }

    @Test fun aJapaneseTitleHasNothingToLookUp_andNoConnectionIsTold() = runTest {
        val (repo, web) = search()
        assertEquals(emptyList<String>(), repo.japaneseTitles("夜に駆ける", "YOASOBI", 261_000))
        assertTrue(web.requests.isEmpty())
        try { repo.japaneseTitles("Monster", "YOASOBI", null); fail() } catch (e: IOException) { }
        val (half, _) = search(*night) // Deezer is down
        assertEquals(listOf("夜に駆ける"), half.japaneseTitles("Racing into the Night", "YOASOBI", 261_000))
    }

    @Test fun aGoodAnswerFromTheStoresSavesTheSlowMusicBrainzStages() = runTest {
        val (repo, web) = search(*telephone, noDeezer, noMb)
        repo.search("Telephone Number", "Junko Ohashi", null, 238_000)
        val asked = web.requests.filter { it.url.host == "musicbrainz.org" }.map { it.url.queryParameter("query").orEmpty() }
        assertFalse(asked.toString(), asked.any { it.startsWith("recording:(") || it.startsWith("artist:") })
    }

    @Test fun withSeveralArtistsTheStoresAreAskedForTheFirst() = runTest {
        val (repo, web) = search(us to page(track(1, "Song", "Night Tempo", 200_000)), jp to page(), "lookup" to page(), deezer(), noMb)
        val top = repo.search("Song", "Night Tempo, Anri", null, 200_000).first()
        assertEquals("Night Tempo", top.artist)
        assertTrue(top.score >= MatchScorer.DEFAULT_THRESHOLD)
        assertTrue(web.requests.filter { it.url.host == "itunes.apple.com" && it.url.queryParameter("term") != null }.all { it.url.queryParameter("term") == "Night Tempo Song" })
        assertTrue(web.requests.any { it.url.host == "api.deezer.com" && it.url.queryParameter("q") == "Night Tempo Song" })
    }
}
