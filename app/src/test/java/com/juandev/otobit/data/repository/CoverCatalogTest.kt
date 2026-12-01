package com.juandev.otobit.data.repository

import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.MetadataIds
import com.juandev.otobit.data.remote.CoverArtChecker
import com.juandev.otobit.data.remote.DeezerClient
import com.juandev.otobit.data.remote.FakeWeb
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class CoverCatalogTest {
    private val albums = """{"data":[
        {"title":"Real","artist":{"name":"Lamp"},"cover_big":"https://cdn-images.dzcdn.net/images/cover/aa/500x500-000000-80-0-0.jpg","cover_xl":"https://cdn-images.dzcdn.net/images/cover/aa/1000x1000-000000-80-0-0.jpg"},
        {"title":"Blank","artist":{"name":"Lamp"},"cover_big":"https://cdn-images.dzcdn.net/images/cover//500x500.jpg","cover_xl":"https://cdn-images.dzcdn.net/images/cover//1000x1000.jpg"}]}"""

    private val candidate = MetadataCandidate(
        title = "t", artist = "Lamp", album = "Alb", coverUrl = "https://coverartarchive.org/release/r/front-500",
        coverUrlLarge = "https://coverartarchive.org/release/r/front-1200", ids = MetadataIds(release = "r", releaseGroup = "g"),
    )

    private fun catalog(vararg a: Pair<String, Pair<Int, String>>): Pair<CoverCatalogImpl, FakeWeb> {
        val web = FakeWeb(a.toMap())
        return CoverCatalogImpl(CoverArtChecker(web.http), DeezerClient(web.http)) to web
    }

    @Test fun deezerAlbumCoversAreAddedAfterTheArchiveOnes_withoutBlankPlaceholders_andQueriedAsArtistAlbum() = runTest {
        val (c, web) = catalog("release-group/g/" to (200 to ""), "search/album" to (200 to albums))
        val out = c.options(listOf(candidate), "Song", "Lamp", "Alb")

        // The release has its own front, so the group front (usually the same picture) is not offered again.
        assertEquals(listOf("caa", "deezer"), out.map { it.source })
        assertEquals(listOf(1200, 1000), out.map { it.sizePx })
        assertTrue(out.last().fullUrl.contains("1000x1000"))
        assertEquals("Lamp Alb", web.requests.first { it.url.encodedPath.endsWith("search/album") }.url.queryParameter("q"))
    }

    @Test fun oneArchiveTilePerReleaseGroup_theGroupFrontOnlyWhenNoReleaseHasOne() = runTest {
        val reissue = candidate.copy(coverUrl = "https://coverartarchive.org/release/r2/front-500",
            coverUrlLarge = "https://coverartarchive.org/release/r2/front-1200", ids = MetadataIds(release = "r2", releaseGroup = "g"))
        val bare = candidate.copy(coverUrl = null, coverUrlLarge = null, ids = MetadataIds(release = "r3", releaseGroup = "g3"))
        val (c, _) = catalog("release-group/g/" to (200 to ""), "release-group/g3/" to (200 to ""), "search/album" to (200 to "{\"data\":[]}"))

        val out = c.options(listOf(candidate, reissue, bare), "Song", "Lamp", "Alb")

        assertEquals(
            listOf("https://coverartarchive.org/release/r/front-1200", "https://coverartarchive.org/release-group/g3/front-1200"),
            out.map { it.fullUrl },
        )
    }

    @Test fun anUnknownAlbumQueriesArtistAndTitle() = runTest {
        val (c, web) = catalog("search/album" to (200 to albums))
        c.options(emptyList(), "Song", "Lamp", null)
        assertEquals("Lamp Song", web.requests.single().url.queryParameter("q"))
    }

    @Test fun aDeezerOutageKeepsTheArchiveTiles_butWithNothingElseItIsAnError() = runTest {
        val (c, _) = catalog("release-group/g/" to (404 to ""))
        assertEquals(listOf("caa"), c.options(listOf(candidate), "Song", "Lamp", "Alb").map { it.source })
        try {
            c.options(emptyList(), "Song", "Lamp", "Alb")
            fail("expected IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.isNotEmpty())
        }
    }
}
