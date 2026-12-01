package com.juandev.otobit.presentation.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeSkipTest {
    @Test fun dragLeftPastThresholdSkipsNext() = assertEquals(SwipeSkip.Next, swipeSkip(-120f, 100f))

    @Test fun dragRightPastThresholdSkipsPrevious() = assertEquals(SwipeSkip.Previous, swipeSkip(120f, 100f))

    @Test fun shortDragDoesNothing() {
        assertEquals(SwipeSkip.None, swipeSkip(-99f, 100f))
        assertEquals(SwipeSkip.None, swipeSkip(99f, 100f))
        assertEquals(SwipeSkip.None, swipeSkip(0f, 100f))
    }
}
