package com.juandev.otobit.presentation.screens.player

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueSheetTest {
    @Test
    fun totalDurationLabelUsesMinutesThenHours() {
        assertEquals("0 min", queueDurationLabel(0L))
        assertEquals("3 min", queueDurationLabel(3 * 60_000L + 59_000L))
        assertEquals("1 hr 5 min", queueDurationLabel(65 * 60_000L))
        assertEquals("2 hr", queueDurationLabel(120 * 60_000L))
    }
}
