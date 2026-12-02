package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.screens.home.MIX_SIZE
import com.juandev.otobit.presentation.screens.home.suggestMix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeMixTest {
    private fun s(id: Long, art: String? = "art$id"): SongData = song(id).copy(artworkImgUri = art)
    private val library = (1L..60L).map { s(it) }

    @Test fun theSameSeedGivesTheSameMix_alsoAfterAPlayReordersThePools() {
        val most = library.take(10)
        assertEquals(suggestMix(listOf(most, library), 7), suggestMix(listOf(most.reversed(), library.reversed()), 7))
        assertNotEquals(suggestMix(listOf(most, library), 7), suggestMix(listOf(most, library), 8))
    }

    @Test fun everyPoolTakesPart_withoutRepeats_andItIsBounded() {
        val mix = suggestMix(listOf(library.take(10), library.subList(10, 20), library), 1)
        assertEquals(MIX_SIZE, mix.size)
        assertEquals(mix.size, mix.distinctBy { it.id }.size)
        assertTrue(mix.take(8).any { it.id <= 10 })
        assertTrue(mix.take(8).any { it.id in 11..20 })
    }

    @Test fun differentCoversComeFirst_soTheMosaicDoesNotRepeatThem() {
        val sameAlbum = (1L..10L).map { s(it, "same") }
        val mix = suggestMix(listOf(sameAlbum + listOf(s(11), s(12), s(13, null))), 3)
        assertEquals(setOf("same", "art11", "art12"), mix.take(3).map { it.artworkImgUri }.toSet())
        assertEquals(13, mix.size)
    }

    @Test fun anEmptyLibraryHasNoMix() = assertEquals(emptyList<SongData>(), suggestMix(listOf(emptyList(), emptyList()), 1))
}
