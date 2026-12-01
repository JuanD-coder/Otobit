package com.juandev.otobit.core.external

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicPlatformsTest {

    @Test
    fun appLinks_openTheSearchInsideEachApp() {
        assertEquals("spotify:search:Lamp%20Yume%20Utsutsu", appSearchUri(MusicPlatform.SPOTIFY, "Lamp Yume Utsutsu"))
        assertEquals("https://music.youtube.com/search?q=Lamp%20%E6%81%8B%E4%BA%BA", appSearchUri(MusicPlatform.YOUTUBE_MUSIC, "Lamp 恋人"))
    }

    @Test
    fun webFallbacks_searchTheSameQuery() {
        assertEquals("https://open.spotify.com/search/Lamp%20Yume", webSearchUri(MusicPlatform.SPOTIFY, " Lamp Yume "))
        assertEquals("https://music.youtube.com/search?q=Lamp%20Yume", webSearchUri(MusicPlatform.YOUTUBE_MUSIC, "Lamp Yume"))
    }
}
