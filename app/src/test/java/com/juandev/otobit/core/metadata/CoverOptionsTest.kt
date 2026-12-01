package com.juandev.otobit.core.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoverOptionsTest {
    private fun c(title: String, score: Double, cover: Boolean = true) = MetadataCandidate(
        title = title, artist = "a", score = score,
        coverUrl = "https://c/$title".takeIf { cover }, coverUnavailable = !cover,
    )

    @Test fun bestMatchPrefersACoverAmongScoresWithinTwoPoints() {
        val ranked = listOf(c("first", 95.0, cover = false), c("second", 93.5), c("third", 90.0))
        assertEquals(listOf("second", "first", "third"), preferAvailableCovers(ranked).map { it.title })
    }

    @Test fun aCoverMoreThanTwoPointsBehindDoesNotJumpTheQueue() {
        val ranked = listOf(c("first", 95.0, cover = false), c("second", 92.9))
        assertEquals(listOf("first", "second"), preferAvailableCovers(ranked).map { it.title })
    }

    @Test fun orderIsKeptWhenTheTopAlreadyHasACover_andForEmptyLists() {
        val ranked = listOf(c("a", 90.0), c("b", 91.0, cover = false))
        assertEquals(listOf("a", "b"), preferAvailableCovers(ranked).map { it.title })
        assertEquals(emptyList<MetadataCandidate>(), preferAvailableCovers(emptyList()))
    }

    @Test fun coverOptionOfACandidate_usesTheLargeUrl_andNoneWithoutACover() {
        val mb = c("x", 1.0).copy(
            coverUrl = "https://coverartarchive.org/release/r/front-500", coverUrlLarge = "https://coverartarchive.org/release/r/front-1200", album = "Alb",
        ).coverOption()!!
        assertEquals("caa", mb.source); assertEquals(1200, mb.sizePx); assertEquals("Alb", mb.title)
        assertEquals("https://coverartarchive.org/release/r/front-1200", mb.fullUrl)
        assertNull(c("y", 1.0, cover = false).coverOption())
        val dz = c("z", 1.0).copy(source = "deezer", coverUrl = "https://d/250x250-0.jpg", coverUrlLarge = "https://d/1000x1000-0.jpg").coverOption()!!
        assertEquals("deezer", dz.source); assertEquals(1000, dz.sizePx)
    }

    @Test fun optionsAreDistinctByUrl_largestFirst_keepingSourceOrder() {
        val small = CoverOption("https://a/s", "https://a/s", "caa", 500, "s")
        val bigCaa = CoverOption("https://a/b5", "https://a/b", "caa", 1200, "b")
        val dupe = CoverOption("https://other/thumb", "https://a/b", "deezer", 1200, "dupe")
        val dz = CoverOption("https://d/t", "https://d/x", "deezer", 1000, "d")
        val unknown = CoverOption("https://u", "https://u", "deezer", null, "u")
        val out = assembleCoverOptions(listOf(small, unknown, bigCaa, dupe, dz))
        assertEquals(listOf("b", "d", "s", "u"), out.map { it.title })
    }

    @Test fun pixelsAreReadFromTheUrl() {
        assertEquals(1200, pixelsOf("https://coverartarchive.org/release/r/front-1200"))
        assertEquals(1000, pixelsOf("https://cdn-images.dzcdn.net/images/cover/h/1000x1000-000000-80-0-0.jpg"))
        assertNull(pixelsOf("https://example.com/cover.jpg"))
    }
}
