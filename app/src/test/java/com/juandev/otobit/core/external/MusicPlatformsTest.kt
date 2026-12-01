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
    fun searchAttempts_tryTheAppSearchWithTheQueryFirst_thenTheAppLink_thenTheWeb() {
        assertEquals(
            listOf(
                SearchAttempt.AppSearch("com.google.android.apps.youtube.music", "Lamp Yume"),
                SearchAttempt.Link("https://music.youtube.com/search?q=Lamp%20Yume", "com.google.android.apps.youtube.music"),
                SearchAttempt.Web("https://music.youtube.com/search?q=Lamp%20Yume"),
            ),
            searchAttempts(MusicPlatform.YOUTUBE_MUSIC, " Lamp Yume "),
        )
        assertEquals(
            listOf(
                SearchAttempt.AppSearch("com.spotify.music", "Lamp Yume"),
                SearchAttempt.Link("spotify:search:Lamp%20Yume", null),
                SearchAttempt.Web("https://open.spotify.com/search/Lamp%20Yume"),
            ),
            searchAttempts(MusicPlatform.SPOTIFY, "Lamp Yume"),
        )
    }

    @Test
    fun webFallbacks_searchTheSameQuery() {
        assertEquals("https://open.spotify.com/search/Lamp%20Yume", webSearchUri(MusicPlatform.SPOTIFY, " Lamp Yume "))
        assertEquals("https://music.youtube.com/search?q=Lamp%20Yume", webSearchUri(MusicPlatform.YOUTUBE_MUSIC, "Lamp Yume"))
    }
}
