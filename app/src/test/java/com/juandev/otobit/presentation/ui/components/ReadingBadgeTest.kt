package com.juandev.otobit.presentation.ui.components

import com.juandev.otobit.domain.model.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingBadgeTest {
    @Test fun badgeLabels() {
        assertEquals("Ro", readingBadge(ReadingMode.ROMAJI))
        assertEquals("あ", readingBadge(ReadingMode.HIRAGANA))
        assertEquals("ア", readingBadge(ReadingMode.KATAKANA))
        assertNull(readingBadge(ReadingMode.OFF))
    }

    @Test fun descriptionsNameTheMode() {
        assertEquals("Reading: romaji", readingDescription(ReadingMode.ROMAJI))
        assertEquals("Reading: hiragana", readingDescription(ReadingMode.HIRAGANA))
        assertEquals("Reading: katakana", readingDescription(ReadingMode.KATAKANA))
        assertEquals("Reading: off", readingDescription(ReadingMode.OFF))
    }
}
