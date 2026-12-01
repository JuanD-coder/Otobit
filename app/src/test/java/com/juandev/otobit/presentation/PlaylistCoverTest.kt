package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.collageArtworks
import com.juandev.otobit.presentation.ui.components.PatternShape
import com.juandev.otobit.presentation.ui.components.patternSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistCoverTest {

    @Test
    fun patternSpec_isDeterministic_andStaysInRange() {
        for (seed in -50..200) {
            val spec = patternSpec(seed)
            assertEquals(spec, patternSpec(seed))
            assertTrue(spec.palette in 0 until 4)
            assertTrue(spec.count in 3..7)
            assertTrue(spec.angle in 0f..360f)
        }
    }

    @Test
    fun patternSpec_variesAcrossSeeds() {
        val specs = (0..400).map(::patternSpec)
        assertEquals(PatternShape.entries.toSet(), specs.map { it.shape }.toSet())
        assertTrue(specs.map { it.palette }.toSet().size > 1)
        assertTrue(specs.toSet().size > 20)
    }

    @Test
    fun japanesePatterns_areSelectable() {
        val shapes = (0..400).map { patternSpec(it).shape }.toSet()
        assertTrue(shapes.containsAll(listOf(PatternShape.SEIGAIHA, PatternShape.ASANOHA, PatternShape.KIKKO, PatternShape.SHIPPO, PatternShape.UROKO)))
    }

    @Test
    fun collageArtworks_takesTheFirstFourDistinctNonNull() {
        val uris = listOf(null, "a", "a", "b", null, "c", "b", "d", "e")
        assertEquals(listOf("a", "b", "c", "d"), collageArtworks(uris))
    }

    @Test
    fun collageArtworks_keepsFewerWhenThereAreNotEnough() {
        assertEquals(listOf("a"), collageArtworks(listOf("a", "a", null)))
        assertEquals(emptyList<String>(), collageArtworks(emptyList()))
    }
}
