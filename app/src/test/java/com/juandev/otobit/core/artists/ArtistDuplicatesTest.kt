package com.juandev.otobit.core.artists

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistDuplicatesTest {
    private fun groups(vararg c: Pair<String, Int>) = findArtistDuplicates(mapOf(*c)).map { g -> g.variants.map { it.name }.toSet() }

    @Test fun case_accents_spaces_punctuation_the_and_ampersand_are_a_strong_match() {
        val names = listOf("Beyoncé", "BEYONCE", " beyonce ", "Beyon​cé", "Be yonce")
        val g = findArtistDuplicates(names.associateWith { 1 })
        assertEquals(1, g.size); assertEquals(5, g[0].variants.size); assertTrue(g[0].strong)
        assertEquals(listOf(setOf("The Beatles", "Beatles")), groups("The Beatles" to 1, "Beatles" to 1))
        assertEquals(listOf(setOf("Simon & Garfunkel", "Simon and Garfunkel", "simon  &  garfunkel")), groups("Simon & Garfunkel" to 1, "Simon and Garfunkel" to 1, "simon  &  garfunkel" to 1))
        assertEquals(listOf(setOf("AC/DC", "ACDC", "AC-DC")), groups("AC/DC" to 1, "ACDC" to 1, "AC-DC" to 1))
        assertEquals(listOf(setOf("ＡＢＣ Band", "ABC band")), groups("ＡＢＣ Band" to 1, "ABC band" to 1))
    }

    @Test fun one_extra_or_changed_letter_is_a_weak_suggestion() {
        val g = findArtistDuplicates(mapOf("Radiohead" to 5, "Radiohea" to 1, "Radioheed" to 1))
        assertEquals(1, g.size); assertEquals(3, g[0].variants.size)
        assertEquals("Radiohead", g[0].keep); assertTrue(!g[0].strong)
    }

    @Test fun things_that_must_not_merge() {
        assertEquals(emptyList<Set<String>>(), groups("Blink 182" to 1, "Blink 183" to 1))
        assertEquals(emptyList<Set<String>>(), groups("Maroon 5" to 1, "Maroon" to 1, "Maroon 6" to 1))
        assertEquals(emptyList<Set<String>>(), groups("Abba" to 1, "Abbe" to 1))            // too short
        assertEquals(emptyList<Set<String>>(), groups("Adele feat. Bob" to 1, "Adele" to 1))
        assertEquals(emptyList<Set<String>>(), groups("Artist feat. Bob" to 1, "Artist feat. Rob" to 1))
        assertEquals(emptyList<Set<String>>(), groups("Tom & Ann" to 1, "Tom & Dan" to 1))
        assertEquals(emptyList<Set<String>>(), groups("宇多田ヒカル" to 1, "宇多田ヒガル" to 1)) // CJK: no fuzzy match
        assertEquals(emptyList<Set<String>>(), groups("<unknown>" to 4, "Unknown" to 2, "" to 1, "  " to 1, "..." to 1))
    }

    @Test fun kana_with_a_dakuten_stays_distinct_from_its_plain_form() {
        assertEquals(emptyList<Set<String>>(), groups("かな" to 1, "がな" to 1))
        assertEquals(listOf(setOf("がな", "がな")), groups("がな" to 1, "がな" to 1))
    }

    @Test fun keep_is_the_most_songs_then_the_cleanest_spelling_deterministically() {
        assertEquals("Mr.Children", findArtistDuplicates(mapOf("Mr. Children" to 2, "Mr.Children" to 9))[0].keep)
        assertEquals("Queen", findArtistDuplicates(mapOf("QUEEN" to 3, "Queen" to 3, "queen " to 3))[0].keep)
        assertEquals("Queen", findArtistDuplicates(mapOf("queen " to 3, "Queen" to 3, "QUEEN" to 3))[0].keep)
    }

    @Test fun five_thousand_artists_are_fast() {
        val counts = (0 until 5000).associate { "Artist${it.toString(36)}name${(it * 7919).toString(36)}" to 1 }
        val t = System.nanoTime()
        findArtistDuplicates(counts)
        assertTrue("took ${(System.nanoTime() - t) / 1_000_000} ms", (System.nanoTime() - t) / 1_000_000 < 2_000)
    }

    @Test fun namesGluedTogetherAreOnlySuggested() {
        val glued = findArtistDuplicates(mapOf("Ann, Tom" to 2, "AnnTom" to 1)).single()
        assertFalse(glued.strong)
        assertEquals(listOf(true, false), glued.variants.map { glued.isSafe(it.name) })
        assertTrue(findArtistDuplicates(mapOf("Earth, Wind & Fire" to 2, "Earth Wind and Fire" to 1)).single().strong)
        assertTrue(findArtistDuplicates(mapOf("Yoru Shika" to 2, "Yorushika" to 1)).single().strong)
    }
}
