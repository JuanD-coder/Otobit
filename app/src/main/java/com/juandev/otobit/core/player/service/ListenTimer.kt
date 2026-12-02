package com.juandev.otobit.core.player.service

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.juandev.otobit.domain.repository.ListeningRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Adds up the time music really plays, song by song. Written at every pause and song change and every [FLUSH_MS] in
 * between, so a killed process loses little. Main-thread only, like the player.
 */
class ListenTimer(
    private val repository: ListeningRepository,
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
    private var songId: Long? = null
    private var since: Long? = null
    private var tick: Job? = null

    fun attach(player: Player) {
        this.player = player
        player.addListener(this)
        songId = player.currentMediaItem?.mediaId?.toLongOrNull()
        onIsPlayingChanged(player.isPlaying)
    }

    fun release() {
        flush()
        tick?.cancel()
        player?.removeListener(this)
        player = null
        since = null
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        flush()
        songId = mediaItem?.mediaId?.toLongOrNull()
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        flush()
        tick?.cancel()
        since = if (isPlaying) now() else null
        if (isPlaying) tick = timerScope.launch { while (true) { delay(FLUSH_MS); flush() } }
    }

    /** Hands over the time since the last call and keeps counting. */
    private fun flush() {
        val from = since ?: return
        val ms = now() - from
        since = now()
        val id = songId ?: return
        if (ms <= 0) return
        writeScope.launch {
            // A nice-to-have: a failed write must never stop playback.
            runCatching { repository.addListening(id, ms) }.onFailure { Log.w("ListenTimer", "Could not save listening time", it) }
        }
    }

    private companion object {
        const val FLUSH_MS = 30_000L
    }
}
