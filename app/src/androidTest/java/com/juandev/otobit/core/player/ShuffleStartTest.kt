package com.juandev.otobit.core.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.juandev.otobit.core.player.service.keepShuffleStartingAtCurrent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShuffleStartTest {

    private val items = (0 until 20).map {
        MediaItem.Builder().setMediaId("$it").setUri("content://test/$it").build()
    }

    @Test
    fun shuffledPlaylist_startsAtTheChosenSong_andReachesEverySong_forEveryStart() = onMain {
        val player = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()
        player.keepShuffleStartingAtCurrent()
        player.shuffleModeEnabled = true
        for (start in items.indices) {
            player.setMediaItems(items, start, 0L)
            assertEquals(start, player.currentMediaItemIndex)
            assertEquals("start=$start", items.size, songsReachable(player))
        }
        player.release()
    }

    @Test
    fun turningShuffleOnMidPlaylist_keepsEveryOtherSongAhead() = onMain {
        val player = ExoPlayer.Builder(ApplicationProvider.getApplicationContext()).build()
        player.keepShuffleStartingAtCurrent()
        player.setMediaItems(items, 7, 0L)

        player.shuffleModeEnabled = true

        assertEquals(items.size, songsReachable(player))
        player.release()
    }

    /** Counts songs from the current one to the end of the play order (repeat off), like playback would. */
    private fun songsReachable(player: ExoPlayer): Int {
        var visited = 1
        while (player.nextMediaItemIndex != C.INDEX_UNSET) {
            player.seekTo(player.nextMediaItemIndex, 0L)
            visited++
        }
        return visited
    }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
}
