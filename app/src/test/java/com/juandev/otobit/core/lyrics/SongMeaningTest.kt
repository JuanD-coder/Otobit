package com.juandev.otobit.core.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

class SongMeaningTest {

    @Test
    fun letrasSearchUrl_encodesArtistAndTitle() {
        assertEquals("https://www.letras.com/?q=Lamp+Yume+Utsutsu", letrasSearchUrl("Lamp", "Yume Utsutsu"))
        assertEquals("https://www.letras.com/?q=Lamp+%E6%81%8B%E4%BA%BA%E3%81%A8%E9%9B%A8%E9%9B%B2", letrasSearchUrl("Lamp", "恋人と雨雲"))
    }

    @Test
    fun letrasAttempts_pinTheSearchToTheBrowserSoTheLetrasAppCannotSwallowIt() {
        val url = letrasSearchUrl("Lamp", "Yume Utsutsu")
        assertEquals(
            listOf(LetrasAttempt.BrowserTab(url, "com.android.chrome"), LetrasAttempt.AnyTab(url)),
            letrasAttempts("com.android.chrome", "Lamp", "Yume Utsutsu"),
        )
    }

    @Test
    fun letrasAttempts_withoutACustomTabsBrowserOnlyTheUnpinnedTabIsLeft() {
        val url = letrasSearchUrl("Lamp", "Yume Utsutsu")
        assertEquals(listOf(LetrasAttempt.AnyTab(url)), letrasAttempts(null, "Lamp", "Yume Utsutsu"))
    }
}
