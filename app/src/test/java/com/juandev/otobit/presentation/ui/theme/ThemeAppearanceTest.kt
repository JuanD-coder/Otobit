package com.juandev.otobit.presentation.ui.theme

import com.juandev.otobit.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeAppearanceTest {

    @Test
    fun resolveAppearance_followsSystemOnlyInSystemMode_andBlackIsDarkAmoled() {
        assertEquals(ThemeAppearance(dark = true, amoled = false), resolveAppearance(ThemeMode.SYSTEM, systemDark = true))
        assertEquals(ThemeAppearance(dark = false, amoled = false), resolveAppearance(ThemeMode.SYSTEM, systemDark = false))
        assertEquals(ThemeAppearance(dark = false, amoled = false), resolveAppearance(ThemeMode.LIGHT, systemDark = true))
        assertEquals(ThemeAppearance(dark = true, amoled = false), resolveAppearance(ThemeMode.DARK, systemDark = false))
        assertEquals(ThemeAppearance(dark = true, amoled = true), resolveAppearance(ThemeMode.BLACK, systemDark = false))
    }
}
