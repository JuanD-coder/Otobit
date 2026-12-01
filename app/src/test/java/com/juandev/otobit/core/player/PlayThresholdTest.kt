package com.juandev.otobit.core.player.service

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayThresholdTest {

    @Test
    fun longSong_countsAfterThirtySeconds() = assertEquals(30_000L, playThresholdMs(240_000))

    @Test
    fun shortSong_countsAfterHalfItsDuration() = assertEquals(10_000L, playThresholdMs(20_000))

    @Test
    fun exactlyAtTheBoundary_isThirtySeconds() = assertEquals(30_000L, playThresholdMs(60_000))

    @Test
    fun unknownDuration_fallsBackToThirtySeconds() {
        assertEquals(30_000L, playThresholdMs(-9_223_372_036_854_775_807L)) // C.TIME_UNSET
        assertEquals(30_000L, playThresholdMs(0))
    }
}
