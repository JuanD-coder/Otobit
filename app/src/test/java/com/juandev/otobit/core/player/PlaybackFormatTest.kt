package com.juandev.otobit.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackFormatTest {

    @Test
    fun progressPercent_isZeroWithoutDuration_andClampedToRange() {
        assertEquals(0f, progressPercent(5_000, 0), 0f)
        assertEquals(50f, progressPercent(30_000, 60_000), 0.001f)
        assertEquals(100f, progressPercent(90_000, 60_000), 0f)
        assertEquals(0f, progressPercent(-1, 60_000), 0f)
    }

    @Test
    fun positionForPercent_isInverseOfProgressPercent() {
        assertEquals(30_000L, positionForPercent(50f, 60_000))
        assertEquals(60_000L, positionForPercent(150f, 60_000))
        assertEquals(0L, positionForPercent(-10f, 60_000))
    }

    @Test
    fun formatDuration_usesMinutesSeconds_andHoursWhenNeeded() {
        assertEquals("00:00", formatDuration(-5))
        assertEquals("03:39", formatDuration(219_000))
        assertEquals("1:01:05", formatDuration(3_665_000))
    }

    @Test
    fun songCountLabel_isSingularOnlyForOne() {
        assertEquals("0 songs", songCountLabel(0))
        assertEquals("1 song", songCountLabel(1))
        assertEquals("2 songs", songCountLabel(2))
    }
}
