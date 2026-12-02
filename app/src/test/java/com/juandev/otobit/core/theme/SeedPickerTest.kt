package com.juandev.otobit.core.theme

import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeedPickerTest {
    private val yellow = 0xFFF2C500.toInt()
    private val red = 0xFFD32F2F.toInt()
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val grey = 0xFF808080.toInt()

    private fun image(vararg parts: Pair<Int, Int>) = parts.flatMap { (color, n) -> List(n) { color } }.toIntArray()
    private fun hue(argb: Int) = Hct.fromInt(argb).hue
    private fun chroma(argb: Int) = Hct.fromInt(argb).chroma

    @Test fun yellowCoverWithSmallBlackFigures_givesYellow() {
        val seed = pickSeed(image(yellow to 800, black to 120, white to 80))!!
        assertEquals(hue(yellow), hue(seed), 8.0)
        assertTrue(chroma(seed) > 40)
    }

    @Test fun tinySaturatedSpot_losesAgainstTheLargeColoredArea() {
        val seed = pickSeed(image(yellow to 700, red to 30, black to 270))!!
        assertEquals(hue(yellow), hue(seed), 8.0)
    }

    @Test fun whiteCoverWithOneRealColor_isNotWhite() {
        val seed = pickSeed(image(white to 900, red to 100))!!
        assertEquals(hue(red), hue(seed), 8.0)
    }

    @Test fun blackAndWhiteCover_givesNeutralGrey() {
        val seed = pickSeed(image(black to 500, white to 500))!!
        assertTrue(chroma(seed) < 3.0)
    }

    @Test fun greyCover_keepsItsTone() {
        val seed = pickSeed(image(grey to 1000))!!
        assertTrue(chroma(seed) < 3.0)
        assertEquals(Hct.fromInt(grey).tone, Hct.fromInt(seed).tone, 3.0)
    }

    @Test fun emptyImage_hasNoSeed() {
        assertNull(pickSeed(IntArray(0)))
        assertNotNull(pickSeed(image(red to 1)))
    }
}
