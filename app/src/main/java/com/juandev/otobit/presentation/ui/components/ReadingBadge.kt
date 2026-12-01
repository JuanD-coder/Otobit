package com.juandev.otobit.presentation.ui.components

import com.juandev.otobit.domain.model.ReadingMode

/** Short label drawn on the reading-mode icon; null when readings are off. */
fun readingBadge(mode: ReadingMode): String? = when (mode) {
    ReadingMode.ROMAJI -> "Ro"
    ReadingMode.HIRAGANA -> "あ"
    ReadingMode.KATAKANA -> "ア"
    ReadingMode.OFF -> null
}

fun readingDescription(mode: ReadingMode): String = "Reading: " + when (mode) {
    ReadingMode.ROMAJI -> "romaji"
    ReadingMode.HIRAGANA -> "hiragana"
    ReadingMode.KATAKANA -> "katakana"
    ReadingMode.OFF -> "off"
}
