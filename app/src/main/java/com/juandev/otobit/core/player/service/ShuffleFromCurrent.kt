package com.juandev.otobit.core.player.service

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import kotlin.random.Random

/**
 * Keeps the playing song first in the shuffle order, with the rest shuffled after it.
 * ExoPlayer's default order puts the start song anywhere, so with repeat off every song
 * placed before it was skipped.
 */
@OptIn(UnstableApi::class)
fun ExoPlayer.keepShuffleStartingAtCurrent() {
    addListener(object : Player.Listener {
        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (shuffleModeEnabled) shuffleFromCurrent()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // A new playlist was set (or the playing song was removed): re-anchor the order.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && shuffleModeEnabled) shuffleFromCurrent()
        }
    })
}

@OptIn(UnstableApi::class)
fun ExoPlayer.shuffleFromCurrent(random: Random = Random.Default) {
    val count = mediaItemCount
    if (count == 0) return
    val current = currentMediaItemIndex.coerceIn(0, count - 1)
    val order = intArrayOf(current) + (0 until count).filter { it != current }.shuffled(random).toIntArray()
    setShuffleOrder(DefaultShuffleOrder(order, random.nextLong()))
}
