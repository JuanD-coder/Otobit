package com.juandev.otobit.core.player.service

import android.os.Handler
import android.os.Looper
import android.util.Log
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.juandev.otobit.domain.repository.ListeningRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Playing time after which a song of [durationMs] counts as played: 30 s, or half of a shorter song. */
fun playThresholdMs(durationMs: Long): Long =
    if (durationMs > 0) minOf(PLAY_THRESHOLD_MS, durationMs / 2) else PLAY_THRESHOLD_MS

private const val PLAY_THRESHOLD_MS = 30_000L
private const val TAG = "PlayRecorder"

/**
 * Records a play once per playback of a media item, after it has actually been playing for
 * [playThresholdMs]. Lives in the service so background plays count. Main-thread only, like the player.
 * Seeking back or repeating the same item keeps accumulating; a new item (or a repeat of the
 * current one) starts again from zero.
 */
class PlayRecorder @Inject constructor(
    private val repository: ListeningRepository,
) : Player.Listener {

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var player: Player? = null
    private var playedMs = 0L
    private var resumedAt = 0L
    private var recorded = false

    private val tick = Runnable { checkThreshold() }

    fun attach(player: Player) {
        this.player = player
        player.addListener(this)
        startItem()
        if (player.isPlaying) markPlaying()
    }

    fun release() {
        handler.removeCallbacks(tick)
        player?.removeListener(this)
        player = null
        // The scope is not cancelled: a play that already crossed the threshold still gets written.
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        startItem()
        if (player?.isPlaying == true) markPlaying()
    }

    /** The duration is often unknown until READY: re-plan so short songs reach their real threshold. */
    override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY && resumedAt != 0L && !recorded) schedule()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying) markPlaying() else pauseAccumulating()
    }

    private fun startItem() {
        handler.removeCallbacks(tick)
        playedMs = 0L
        resumedAt = 0L
        recorded = false
    }

    private fun markPlaying() {
        if (recorded) return
        resumedAt = SystemClock.elapsedRealtime()
        schedule()
    }

    private fun pauseAccumulating() {
        handler.removeCallbacks(tick)
        if (resumedAt != 0L) playedMs += SystemClock.elapsedRealtime() - resumedAt
        resumedAt = 0L
    }

    private fun schedule() {
        val duration = player?.duration ?: C.TIME_UNSET
        val remaining = playThresholdMs(duration) - playedMs - (SystemClock.elapsedRealtime() - resumedAt)
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, maxOf(remaining, 0L))
    }

    private fun checkThreshold() {
        val current = player ?: return
        val songId = current.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val total = playedMs + (SystemClock.elapsedRealtime() - resumedAt)
        // Duration may have become known after scheduling; wait again if the threshold moved.
        if (total < playThresholdMs(current.duration)) return schedule()
        recorded = true
        scope.launch {
            // History is a nice-to-have: a failed write (full disk, locked database) must never stop playback.
            runCatching { repository.recordPlay(songId) }
                .onFailure { Log.w(TAG, "Could not record play of $songId", it) }
        }
    }
}
