package com.juandev.otobit.core.lyrics

import com.juandev.otobit.domain.model.ReadingMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JapaneseReadingsTest {

    private val readings = JapaneseReadings()

    @Test
    fun readsTheMetrolistReferenceLine_inEveryMode() {
        val line = "水色のカーテンの向こうの"
        assertEquals("mizuiro no kaaten no mukou no", readings.reading(line, ReadingMode.ROMAJI))
        assertEquals("みずいろ の かーてん の むこう の", readings.reading(line, ReadingMode.HIRAGANA))
        assertEquals("ミズイロ ノ カーテン ノ ムコウ ノ", readings.reading(line, ReadingMode.KATAKANA))
    }

    @Test
    fun particlesAreRomanizedBySound_andPunctuationIsKept() {
        assertEquals("kimi wa doko e", readings.reading("君はどこへ", ReadingMode.ROMAJI))
        assertEquals("kimi no sugata、 boku o", readings.reading("君の姿、僕を", ReadingMode.ROMAJI))
    }

    @Test
    fun nothingToAdd_forLatinLinesOffModeOrTextAlreadyInTheTargetScript() {
        assertNull(readings.reading("I love you", ReadingMode.ROMAJI))
        assertNull(readings.reading("水色", ReadingMode.OFF))
        assertNull(readings.reading("カーテン", ReadingMode.KATAKANA))
    }

    @Test
    fun japaneseIsDetectedByKana_notByKanjiAlone() {
        assertTrue(readings.isJapanese(listOf("I love you", "君の姿")))
        assertFalse(readings.isJapanese(listOf("我爱你", "hello")))
    }
}
