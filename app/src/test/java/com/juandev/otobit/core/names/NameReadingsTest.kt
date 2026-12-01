package com.juandev.otobit.core.names

import com.juandev.otobit.core.lyrics.JapaneseReadings
import com.juandev.otobit.domain.model.ReadingMode
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NameReadingsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val kuromoji = JapaneseReadings()
    private fun readings(file: File = File(tmp.root, "romaji_cache.json"), calls: MutableList<String>? = null) =
        NameReadings(file) { name -> calls?.add(name); kuromoji.reading(name, ReadingMode.ROMAJI) }

    @Test fun kanaOnly_usesKanaRules() {
        val calls = mutableListOf<String>()
        assertEquals("Ranpu", readings(calls = calls).romajiFor("ランプ"))
        assertTrue("kana-only must not load Kuromoji", calls.isEmpty())
    }

    @Test fun kanji_goesThroughKuromoji_andIsTitleCased() {
        assertEquals("Koibito to Amagumo", readings().romajiFor("恋人と雨雲"))
    }

    @Test fun mixed_kanaAndKanji() {
        assertEquals("Toukyou Yuutopia Tsuushin", readings().romajiFor("東京ユウトピア通信"))
    }

    @Test fun latinNames_haveNoRomaji() {
        assertNull(readings().romajiFor("Lamp"))
        assertNull(readings().romajiFor("Canción de Cuna"))
        assertNull(readings().romajiFor(""))
    }

    @Test fun particlesStayLowercase_exceptFirst() {
        assertEquals("Kimi no Na wa", formatRomaji("kimi no na wa"))
        assertEquals("No Way", formatRomaji("no way"))
    }

    @Test fun cache_roundTrips_andSkipsKnownNames() = runTest {
        val file = File(tmp.root, "romaji_cache.json")
        val first = readings(file)
        first.ensure(listOf("恋人と雨雲", "Lamp", "ランプ"))
        assertEquals(mapOf("恋人と雨雲" to "Koibito to Amagumo", "ランプ" to "Ranpu"), first.romaji.value)
        assertTrue(file.exists())

        val calls = mutableListOf<String>()
        val second = readings(file, calls)
        second.load()
        second.ensure(listOf("恋人と雨雲", "ランプ"))
        assertEquals(first.romaji.value, second.romaji.value)
        assertTrue("cached names are not recomputed", calls.isEmpty())
    }

    @Test fun cache_withOtherVersion_isDiscarded() = runTest {
        val file = File(tmp.root, "romaji_cache.json")
        file.writeText("""{"version":-1,"entries":{"恋人と雨雲":"stale"}}""")
        val r = readings(file)
        r.load()
        assertTrue(r.romaji.value.isEmpty())
        r.ensure(listOf("恋人と雨雲"))
        assertEquals("Koibito to Amagumo", r.romaji.value["恋人と雨雲"])
    }

    @Test fun cache_corruptFile_isIgnored() = runTest {
        val file = File(tmp.root, "romaji_cache.json").apply { writeText("{not json") }
        val r = readings(file)
        r.load()
        assertTrue(r.romaji.value.isEmpty())
    }
}
