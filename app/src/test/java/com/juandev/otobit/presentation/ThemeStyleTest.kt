package com.juandev.otobit.presentation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.juandev.otobit.presentation.ui.theme.vividSeed
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeStyleTest {
    private val grey = Color(0xFFB0BEC5)
    private val red = Color(0xFFE53935)
    private val pureGrey = Color(0xFF808080)

    private fun primaryChroma(seed: Color) = Hct.fromInt(
        dynamicColorScheme(seed, isDark = true, style = PaletteStyle.Vibrant, specVersion = ColorSpec.SpecVersion.SPEC_2025).primary.toArgb(),
    ).chroma

    @Test
    fun lowChromaSeed_getsMuchMoreColorInTheScheme() {
        val vivid = primaryChroma(vividSeed(grey))
        val plain = primaryChroma(grey)
        assertTrue("vivid=$vivid plain=$plain", vivid > plain + 15)
    }

    @Test
    fun hueIsKept_saturatedAndNeutralSeedsAreUntouched() {
        assertEquals(Hct.fromInt(grey.toArgb()).hue, Hct.fromInt(vividSeed(grey).toArgb()).hue, 6.0)
        assertEquals(red, vividSeed(red))
        assertEquals(pureGrey, vividSeed(pureGrey))
    }
}
