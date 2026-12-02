package com.juandev.otobit.core.player.service

import android.util.Log
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.juandev.otobit.domain.repository.ListeningRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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
class PlayRecorder(
    private val repository: ListeningRepository,
    /** Where the threshold timer runs: the player's thread. */
    private val timerScope: CoroutineScope,
    private val writeScope: CoroutineScope,
    private val now: () -> Long,
) : Player.Listener {

    @Inject
    constructor(repository: ListeningRepository) : this(
        repository,
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
        SystemClock::elapsedRealtime,
    )

    private var player: Player? = null
    private var playedMs = 0L
    private var resumedAt = 0L
    private var recorded = false

    private var tick: Job? = null

    fun attach(player: Player) {
        this.player = player
        player.addListener(this)
        startItem()
        if (player.isPlaying) markPlaying()
    }

    fun release() {
        tick?.cancel()
        player?.removeListener(this)
        player = null
        // The write scope is not cancelled: a play that already crossed the threshold still gets written.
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
        tick?.cancel()
        playedMs = 0L
        resumedAt = 0L
        recorded = false
    }

    private fun markPlaying() {
        if (recorded) return
        resumedAt = now()
        schedule()
    }

    private fun pauseAccumulating() {
        tick?.cancel()
        if (resumedAt != 0L) playedMs += now() - resumedAt
        resumedAt = 0L
    }

    private fun schedule() {
        val duration = player?.duration ?: C.TIME_UNSET
        val remaining = playThresholdMs(duration) - playedMs - (now() - resumedAt)
        tick?.cancel()
        tick = timerScope.launch {
            delay(remaining)
            checkThreshold()
        }
    }

    private fun checkThreshold() {
        val current = player ?: return
        val songId = current.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val total = playedMs + (now() - resumedAt)
        // Duration may have become known after scheduling; wait again if the threshold moved.
        if (total < playThresholdMs(current.duration)) return schedule()
        recorded = true
        writeScope.launch {
            // History is a nice-to-have: a failed write (full disk, locked database) must never stop playback.
            runCatching { repository.recordPlay(songId) }
                .onFailure { Log.w(TAG, "Could not record play of $songId", it) }
        }
    }
}
