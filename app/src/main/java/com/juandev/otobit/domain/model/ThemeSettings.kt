package com.juandev.otobit.domain.model

enum class ThemeMode { SYSTEM, LIGHT, DARK, BLACK }

/** Where the color scheme comes from: the playing song's artwork, the wallpaper (Android 12+) or the app palette. */
enum class ColorSource { ARTWORK, WALLPAPER, APP }

enum class PlayerBackground { GRADIENT, BLUR, PLAIN }

data class ThemeSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorSource: ColorSource = ColorSource.ARTWORK,
    val playerBackground: PlayerBackground = PlayerBackground.BLUR,
    val colorStyle: ColorStyle = ColorStyle.FAITHFUL,
    val artistShape: ArtistShape = ArtistShape.CIRCLE,
)
