package com.juandev.otobit.presentation.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.juandev.otobit.domain.model.ColorSource
import com.juandev.otobit.domain.model.ThemeMode
import com.juandev.otobit.domain.model.ThemeSettings
import com.materialkolor.rememberDynamicColorScheme

private val DarkColorScheme = darkColorScheme(
    primary = BlueNeon,
    secondary = PinkFlare,
    tertiary = CyanElectric,
    background = BackgroundDark,
    surface = SurfaceDark,
    onPrimary = BackgroundDark,
    onSecondary = BackgroundDark,
    onBackground = TextPrimary,
    onSurface = TextSecondary
)

private val LightColorScheme = lightColorScheme(
    primary = BlueNeon,
    secondary = PinkFlare,
    tertiary = CyanElectric,
    background = BackgroundLight,
    surface = SurfaceLight,
    onPrimary = BackgroundLight,
    onSecondary = BackgroundLight,
    onBackground = TextPrimaryLight,
    onSurface = TextSecondaryLight

    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
    */
)

data class ThemeAppearance(val dark: Boolean, val amoled: Boolean)

fun resolveAppearance(mode: ThemeMode, systemDark: Boolean) = ThemeAppearance(
    dark = when (mode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK, ThemeMode.BLACK -> true
    },
    amoled = mode == ThemeMode.BLACK,
)

/**
 * The app palette (Tokyo Night) stays the identity of the app: it is used for [ColorSource.APP],
 * and for [ColorSource.ARTWORK] while nothing with artwork is playing.
 */
@Composable
fun OtobitTheme(
    settings: ThemeSettings = ThemeSettings(),
    seedColor: Color? = null,
    content: @Composable () -> Unit
) {
    val appearance = resolveAppearance(settings.themeMode, isSystemInDarkTheme())
    val context = LocalContext.current
    // ponytail: no color animation between songs; add animateColorAsState per role if the jump bothers.
    val colorScheme = when {
        settings.colorSource == ColorSource.ARTWORK && seedColor != null ->
            rememberDynamicColorScheme(seedColor = seedColor, isDark = appearance.dark, isAmoled = appearance.amoled)

        settings.colorSource == ColorSource.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            (if (appearance.dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).amoled(appearance.amoled)

        appearance.dark -> DarkColorScheme.amoled(appearance.amoled)
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

private fun ColorScheme.amoled(enabled: Boolean) =
    if (enabled) copy(background = Color.Black, surface = Color.Black) else this
