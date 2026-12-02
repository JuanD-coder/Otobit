package com.juandev.otobit.presentation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.juandev.otobit.presentation.ui.theme.artworkScheme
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

class ArtworkSchemeTest {
    private val seed = Color(0xFF2E7D32) // a mid green
    private fun hct(c: Color) = Hct.fromInt(c.toArgb())
    private fun hueGap(a: Double, b: Double) = kotlin.math.abs(a - b).let { minOf(it, 360 - it) }

    @Test
    fun everyStyleBuildsADifferentScheme() {
        val schemes = com.juandev.otobit.domain.model.ColorStyle.entries.associateWith {
            artworkScheme(seed, it, dark = false, amoled = false)
        }
        val seen = mutableSetOf<List<Int>>()
        schemes.forEach { (style, s) ->
            val key = listOf(s.primary, s.primaryContainer, s.secondary, s.tertiary, s.surface).map { it.toArgb() }
            assertTrue("$style gives the same scheme as another style", seen.add(key))
        }
    }

    @Test
    fun faithfulKeepsTheCoverHue_inLightAndDark() {
        for (dark in listOf(false, true)) {
            val s = artworkScheme(seed, com.juandev.otobit.domain.model.ColorStyle.FAITHFUL, dark, amoled = false)
            val want = hct(seed).hue
            assertTrue("primary dark=$dark", hueGap(hct(s.primary).hue, want) < 6)
            assertTrue("container dark=$dark", hueGap(hct(s.primaryContainer).hue, want) < 6)
        }
    }

    @Test
    fun faithfulAndContentDoNotLiftALowChromaSeed() {
        val muted = Color(0xFF7A8A7C)
        val s = artworkScheme(muted, com.juandev.otobit.domain.model.ColorStyle.FAITHFUL, dark = false, amoled = false)
        assertTrue(hct(s.primaryContainer).chroma < 30)
    }

    @Test
    fun greySeedGivesAGreyScheme() {
        val s = artworkScheme(Color(0xFF808080), com.juandev.otobit.domain.model.ColorStyle.FAITHFUL, dark = true, amoled = false)
        assertTrue(hct(s.primary).chroma < 8)
        assertTrue(hct(s.surface).chroma < 8)
    }
}
