package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.trackLabels
import com.juandev.otobit.domain.model.albumOrder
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
    fun collageArtworks_takesTheFirstNineDistinctNonNull() {
        val uris = listOf(null, "a", "a", "b", null, "c", "b", "d", "e", "f", "g", "h", "i", "j")
        assertEquals(('a'..'i').map { it.toString() }, collageArtworks(uris))
    }

    @Test
    fun collageArtworks_keepsFewerWhenThereAreNotEnough() {
        assertEquals(listOf("a"), collageArtworks(listOf("a", "a", null)))
        assertEquals(emptyList<String>(), collageArtworks(emptyList()))
    }

    @Test
    fun albumOrder_followsTheTrackNumbers_andLeavesTheUnnumberedLastByTitle() {
        fun track(id: Long, n: Int?, title: String) = song(id).copy(title = title, trackNumber = n)
        val album = listOf(track(1, null, "b"), track(2, 2, "a"), track(3, 1, "z"), track(4, null, "A"))
        assertEquals(listOf(3L, 2L, 4L, 1L), albumOrder(album).map { it.id })
    }

    @Test
    fun trackLabels_areTheRealNumbers_unlessTheyAreMissingOrRepeated() {
        fun tracks(vararg n: Int?) = trackLabels(n.mapIndexed { i, t -> song(i + 1L).copy(trackNumber = t) })
        assertEquals(listOf(2, 5), tracks(2, 5))
        assertEquals(listOf(1, 2), tracks(2, null))
        assertEquals(listOf(1, 2), tracks(1, 1))
        assertEquals(listOf(1, 2), tracks(0, 3))
    }
}
