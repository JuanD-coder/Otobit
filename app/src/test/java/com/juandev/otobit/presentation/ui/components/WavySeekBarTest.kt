package com.juandev.otobit.presentation.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class WavySeekBarTest {
    @Test fun middleOfTheBarIsHalf() = assertEquals(0.5f, seekFraction(100f, 200f), 0.0001f)

    @Test fun clampsBeforeStartAndPastEnd() {
        assertEquals(0f, seekFraction(-30f, 200f), 0f)
        assertEquals(1f, seekFraction(260f, 200f), 0f)
    }

    @Test fun zeroWidthDoesNotDivideByZero() = assertEquals(0f, seekFraction(10f, 0f), 0f)
}
