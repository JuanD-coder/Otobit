package com.juandev.otobit.presentation.ui.theme

import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import android.app.Activity
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.juandev.otobit.domain.model.ColorSource
import com.juandev.otobit.domain.model.ColorStyle
import com.juandev.otobit.domain.model.ThemeMode
import com.juandev.otobit.domain.model.ThemeSettings
import com.juandev.otobit.presentation.ui.components.rememberReducedMotion
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import androidx.compose.ui.graphics.toArgb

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

private const val MIN_CHROMA = 40.0
private const val NEUTRAL_CHROMA = 4.0

/**
 * MaterialKolor's primary follows the seed's own chroma (measured: every PaletteStyle gives chroma 11 for #B0BEC5),
 * so grey or washed-out artwork would give a dull scheme. Raise such seeds to [MIN_CHROMA], keeping hue and tone.
 * A truly neutral seed (no hue to speak of) stays neutral instead of turning an arbitrary red.
 */
fun vividSeed(seed: Color): Color {
    val hct = Hct.fromInt(seed.toArgb())
    return if (hct.chroma in NEUTRAL_CHROMA..MIN_CHROMA) Color(hct.withChroma(MIN_CHROMA).toInt()) else seed
}

/** The palette style of [this] and the Material spec it exists in (2025 only defines the first four; the rest are 2021). */
internal fun ColorStyle.palette(): Pair<PaletteStyle, ColorSpec.SpecVersion> = when (this) {
    ColorStyle.TONAL -> PaletteStyle.TonalSpot to ColorSpec.SpecVersion.SPEC_2025
    ColorStyle.VIBRANT -> PaletteStyle.Vibrant to ColorSpec.SpecVersion.SPEC_2025
    ColorStyle.EXPRESSIVE -> PaletteStyle.Expressive to ColorSpec.SpecVersion.SPEC_2025
    ColorStyle.NEUTRAL -> PaletteStyle.Neutral to ColorSpec.SpecVersion.SPEC_2025
    ColorStyle.FAITHFUL -> PaletteStyle.Fidelity to ColorSpec.SpecVersion.SPEC_2021
    ColorStyle.CONTENT -> PaletteStyle.Content to ColorSpec.SpecVersion.SPEC_2021
    ColorStyle.RAINBOW -> PaletteStyle.Rainbow to ColorSpec.SpecVersion.SPEC_2021
    ColorStyle.FRUIT_SALAD -> PaletteStyle.FruitSalad to ColorSpec.SpecVersion.SPEC_2021
    ColorStyle.MONOCHROME -> PaletteStyle.Monochrome to ColorSpec.SpecVersion.SPEC_2021
}

/** The scheme [style] builds from the cover's [seed]. Only the vivid styles lift a washed-out seed; the others keep it as it is. */
fun artworkScheme(seed: Color, style: ColorStyle, dark: Boolean, amoled: Boolean): ColorScheme {
    val (palette, spec) = style.palette()
    val vivid = style == ColorStyle.VIBRANT || style == ColorStyle.EXPRESSIVE
    return dynamicColorScheme(
        if (vivid) vividSeed(seed) else seed, isDark = dark, isAmoled = amoled, style = palette, specVersion = spec,
    )
}

/**
 * The app palette (Tokyo Night) stays the identity of the app: it is used for [ColorSource.APP],
 * and for [ColorSource.ARTWORK] until a seed exists (the last one is remembered across launches).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OtobitTheme(
    settings: ThemeSettings = ThemeSettings(),
    seedColor: Color? = null,
    content: @Composable () -> Unit
) {
    val appearance = resolveAppearance(settings.themeMode, isSystemInDarkTheme())
    val context = LocalContext.current
    val target = when {
        settings.colorSource == ColorSource.ARTWORK && seedColor != null ->
            remember(seedColor, appearance, settings.colorStyle) {
                artworkScheme(seedColor, settings.colorStyle, appearance.dark, appearance.amoled)
            }

        settings.colorSource == ColorSource.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            (if (appearance.dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)).amoled(appearance.amoled)

        appearance.dark -> DarkColorScheme.amoled(appearance.amoled)
        else -> LightColorScheme
    }

    SystemBarIcons(light = appearance.dark)
    MaterialExpressiveTheme(
        colorScheme = animateColorScheme(target, animate = !rememberReducedMotion()),
        motionScheme = MotionScheme.expressive(),
        typography = Typography,
        content = content
    )
}

/** [light] icons in the system bars while this is shown: they follow the app's theme, which may not be the phone's. */
@Composable
fun SystemBarIcons(light: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, light) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val before = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = !light
        bars?.isAppearanceLightNavigationBars = !light
        onDispose { if (before != null) { bars.isAppearanceLightStatusBars = before; bars.isAppearanceLightNavigationBars = before } }
    }
}

/** How long the colors of one cover take to become those of the next, here and in the player backdrop. */
const val COLOR_CHANGE_MS = 1_000

/** Every color role glides to [target]; with [animate] false (reduced motion) it snaps. */
@Composable
private fun animateColorScheme(target: ColorScheme, animate: Boolean): ColorScheme {
    // Slow in, slow out: the colors drift from one cover to the next instead of switching.
    val spec = if (animate) tween<Color>(COLOR_CHANGE_MS, easing = FastOutSlowInEasing) else snap()
    @Composable fun Color.a() = animateColorAsState(this, spec, label = "scheme").value
    return target.copy(
        primary = target.primary.a(), onPrimary = target.onPrimary.a(),
        primaryContainer = target.primaryContainer.a(), onPrimaryContainer = target.onPrimaryContainer.a(),
        inversePrimary = target.inversePrimary.a(),
        secondary = target.secondary.a(), onSecondary = target.onSecondary.a(),
        secondaryContainer = target.secondaryContainer.a(), onSecondaryContainer = target.onSecondaryContainer.a(),
        tertiary = target.tertiary.a(), onTertiary = target.onTertiary.a(),
        tertiaryContainer = target.tertiaryContainer.a(), onTertiaryContainer = target.onTertiaryContainer.a(),
        background = target.background.a(), onBackground = target.onBackground.a(),
        surface = target.surface.a(), onSurface = target.onSurface.a(),
        surfaceVariant = target.surfaceVariant.a(), onSurfaceVariant = target.onSurfaceVariant.a(),
        surfaceTint = target.surfaceTint.a(),
        inverseSurface = target.inverseSurface.a(), inverseOnSurface = target.inverseOnSurface.a(),
        error = target.error.a(), onError = target.onError.a(),
        errorContainer = target.errorContainer.a(), onErrorContainer = target.onErrorContainer.a(),
        outline = target.outline.a(), outlineVariant = target.outlineVariant.a(),
        surfaceBright = target.surfaceBright.a(), surfaceDim = target.surfaceDim.a(),
        surfaceContainer = target.surfaceContainer.a(), surfaceContainerHigh = target.surfaceContainerHigh.a(),
        surfaceContainerHighest = target.surfaceContainerHighest.a(),
        surfaceContainerLow = target.surfaceContainerLow.a(), surfaceContainerLowest = target.surfaceContainerLowest.a(),
    )
}

private fun ColorScheme.amoled(enabled: Boolean) =
    if (enabled) copy(background = Color.Black, surface = Color.Black) else this
