package com.juandev.otobit.presentation.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimatedIconsTest {
    @Test
    fun motionIsReducedOnlyWhenAnimatorScaleIsZero() {
        assertTrue(isMotionReduced(0f))
        assertFalse(isMotionReduced(1f))
        assertFalse(isMotionReduced(0.5f))
    }

    @Test
    fun morphEndpointsAndMidpoint() {
        val play = MorphPoint(7f, 5f)
        val pause = MorphPoint(6.5f, 19f)
        assertEquals(play, morph(play, pause, 0f))
        assertEquals(pause, morph(play, pause, 1f))
        assertEquals(MorphPoint(6.75f, 12f), morph(play, pause, 0.5f))
    }
}
