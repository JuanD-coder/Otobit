package com.juandev.otobit.core.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class BottomChromeTest {
    private val inset = 24.dp

    @Test
    fun nothingVisibleOnlyKeepsSystemInset() {
        assertEquals(inset, bottomChromePadding(barVisible = false, miniVisible = false, systemInset = inset))
    }

    @Test
    fun barAddsMarginHeightAndBreathingRoom() {
        val expected = inset + BottomBarMargin + BottomBarHeight + ChromeContentGap
        assertEquals(expected, bottomChromePadding(barVisible = true, miniVisible = false, systemInset = inset))
    }

    @Test
    fun miniPlayerStacksAboveBarWithGap() {
        val expected = inset + BottomBarMargin + BottomBarHeight + MiniPlayerGap + MiniPlayerHeight + ChromeContentGap
        assertEquals(expected, bottomChromePadding(barVisible = true, miniVisible = true, systemInset = inset))
    }

    @Test
    fun miniPlayerAloneSitsAboveSystemBarWithItsOwnMargin() {
        val expected = inset + BottomBarMargin + MiniPlayerHeight + ChromeContentGap
        assertEquals(expected, bottomChromePadding(barVisible = false, miniVisible = true, systemInset = inset))
    }

    @Test
    fun indicatorSlidesBySlotWidth() {
        assertEquals(0.dp, indicatorOffset(0, 5, 300.dp))
        assertEquals(60.dp, indicatorOffset(1, 5, 300.dp))
        assertEquals(240.dp, indicatorOffset(4, 5, 300.dp))
        assertEquals(60.dp, indicatorSlotWidth(5, 300.dp))
    }
}
