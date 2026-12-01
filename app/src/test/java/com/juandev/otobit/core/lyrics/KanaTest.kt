package com.juandev.otobit.core.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KanaTest {

    @Test
    fun convertsBetweenKatakanaAndHiragana_keepingOtherCharacters() {
        assertEquals("かーてん 水色", katakanaToHiragana("カーテン 水色"))
        assertEquals("ミズイロ ノ", hiraganaToKatakana("みずいろ の"))
    }

    @Test
    fun romaji_followsHepburnWithRepeatedLongVowels() {
        assertEquals("mizuiro", kanaToRomaji("ミズイロ"))
        assertEquals("kaaten", kanaToRomaji("カーテン"))
        assertEquals("mukou", kanaToRomaji("ムコウ"))
        assertEquals("shiruetto", kanaToRomaji("シルエット"))
        assertEquals("kyou", kanaToRomaji("きょう"))
        assertEquals("matcha", kanaToRomaji("まっちゃ"))
        assertEquals("fan", kanaToRomaji("ファン"))
        assertEquals("tsuzuku", kanaToRomaji("つづく"))
    }

    @Test
    fun detectsKana() {
        assertTrue(containsKana("君の姿"))
        assertFalse(containsKana("我爱你"))
        assertFalse(containsKana("hello"))
    }
}
