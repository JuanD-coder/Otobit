package com.juandev.otobit.domain.player

import com.juandev.otobit.domain.model.SongData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class RepeatMode { OFF, ALL, ONE }

/** One entry of the play queue; [index] is its position in the player's playlist. */
data class QueueItem(
    val index: Int,
    val songId: Long,
    val title: String,
    val artist: String,
    val artworkUri: String?,
    val durationMs: Long = 0L,
)

data class PlaybackState(
    val currentSongId: Long? = null,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    /** In play order (shuffled order when shuffle is on). */
    val queue: List<QueueItem> = emptyList(),
    val currentIndex: Int = -1,
    /** Wall-clock time the sleep timer pauses playback, or null when no timer is set. */
    val sleepTimerEndsAtMs: Long? = null,
)

/** Playback port used by the presentation layer. */
interface MusicPlayer {
    val state: StateFlow<PlaybackState>

    /** Current position, polled while collected. */
    val positionMs: Flow<Long>

    /** [shuffle] null keeps the current shuffle mode. */
    fun playSongs(songs: List<SongData>, startSongId: Long, shuffle: Boolean? = null)
    fun playPause()
    fun seekTo(positionMs: Long)
    fun next()
    fun previous()
    fun toggleShuffle()
    fun cycleRepeatMode()
    fun playQueueItem(index: Int)
    fun removeQueueItem(index: Int)

    /** Pauses playback after [minutes]; null cancels the timer. */
    fun setSleepTimer(minutes: Int?)
}

fun RepeatMode.next(): RepeatMode = when (this) {
    RepeatMode.OFF -> RepeatMode.ALL
    RepeatMode.ALL -> RepeatMode.ONE
    RepeatMode.ONE -> RepeatMode.OFF
}
