package com.juandev.otobit.core.lyrics

import com.juandev.otobit.domain.model.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesTimesWithCentisecondsAndMilliseconds_sortsAndSkipsMetadata() {
        val lrc = """
            [ar:Lamp]
            [ti:部屋の窓辺]
            [00:45.50] 水色のカーテンの向こうの
            [00:01.97] 憂鬱な都市に一人
            [01:02.123]君の姿
            not a lyric line
        """.trimIndent()

        assertEquals(
            listOf(
                LyricLine(1_970, "憂鬱な都市に一人"),
                LyricLine(45_500, "水色のカーテンの向こうの"),
                LyricLine(62_123, "君の姿"),
            ),
            parseLrc(lrc),
        )
    }

    @Test
    fun repeatsLinesWithSeveralTags_keepsEmptyGaps_andAppliesOffset() {
        val lrc = """
            [offset:+500]
            [00:10.00][00:30.00] サビ
            [00:20.00]
        """.trimIndent()

        assertEquals(
            listOf(LyricLine(9_500, "サビ"), LyricLine(19_500, ""), LyricLine(29_500, "サビ")),
            parseLrc(lrc),
        )
    }

    @Test
    fun bomIsIgnored_offsetAppliesWhereverItSits_andAbsurdOffsetsAreSkipped() {
        assertEquals(listOf(LyricLine(500, "a"), LyricLine(1_500, "b")), parseLrc("\uFEFF[00:01.00] a\n[00:02.00] b\n[offset:500]"))
        assertEquals(listOf(LyricLine(1_000, "a")), parseLrc("[offset:99999999999999999999999]\n[00:01.00] a"))
    }

    @Test
    fun activeLineIndex_findsTheLastLineStartedAtThePosition() {
        val lines = listOf(LyricLine(1_000, "a"), LyricLine(5_000, "b"), LyricLine(9_000, "c"))

        assertEquals(-1, activeLineIndex(lines, 999))
        assertEquals(0, activeLineIndex(lines, 1_000))
        assertEquals(1, activeLineIndex(lines, 8_999))
        assertEquals(2, activeLineIndex(lines, 60_000))
        assertEquals(-1, activeLineIndex(emptyList(), 5_000))
    }
}
