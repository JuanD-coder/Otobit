package com.juandev.otobit.core.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.juandev.otobit.core.player.service.JetAudioService
import com.juandev.otobit.domain.model.SongData
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class PlaybackState(
    val currentSongId: Long? = null,
    val isPlaying: Boolean = false,
    val durationMs: Long = 0L,
)

/**
 * UI-side entry point to playback. Talks to [JetAudioService] through a [MediaController],
 * as recommended by the Media3 docs. [connect]/[disconnect] follow the activity's onStart/onStop.
 */
@Singleton
class PlayerConnection @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller = CompletableDeferred<MediaController>()
    private var connected: MediaController? = null
    private var lastPositionMs = 0L
    private var started = false
    private var failedAttempts = 0

    private val _state = MutableStateFlow(PlaybackState())
    val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Current position, polled only while collected. */
    val positionMs: Flow<Long> = flow {
        while (true) {
            connected?.let { lastPositionMs = it.currentPosition }
            emit(lastPositionMs)
            delay(POSITION_POLL_MS)
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    fun connect() {
        started = true
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, JetAudioService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                // The session went away (e.g. the service was killed): drop it and reconnect.
                override fun onDisconnected(controller: MediaController) {
                    if (controller === connected) {
                        releaseController()
                        if (started) connect()
                    }
                }
            })
            .buildAsync()
        controllerFuture = future
        future.addListener({
            // A disconnect() may have released this future already (even after it completed):
            // never install a stale controller.
            if (future !== controllerFuture) return@addListener
            val ready = runCatching { future.get() }.getOrElse {
                controllerFuture = null
                if (started && ++failedAttempts <= MAX_CONNECT_RETRIES) {
                    scope.launch { delay(RETRY_DELAY_MS); if (started) connect() }
                }
                return@addListener
            }
            failedAttempts = 0
            ready.addListener(listener)
            publish(ready)
            connected = ready
            controller.complete(ready)
        }, ContextCompat.getMainExecutor(context))
    }

    fun disconnect() {
        started = false
        failedAttempts = 0
        releaseController()
    }

    /** Releases the controller and drops commands still waiting for it, so they never run late. */
    private fun releaseController() {
        // Clear first: releasing triggers onDisconnected, which must not see this as session loss.
        val future = controllerFuture
        controllerFuture = null
        connected = null
        future?.let(MediaController::releaseFuture)
        if (!controller.isCompleted) controller.cancel()
        controller = CompletableDeferred()
    }

    fun playSongs(songs: List<SongData>, startSongId: Long) = withController {
        val startIndex = songs.indexOfFirst { song -> song.id == startSongId }.coerceAtLeast(0)
        it.setMediaItems(songs.map(SongData::toMediaItem), startIndex, 0L)
        it.prepare()
        it.play()
    }

    fun playPause() = withController {
        when {
            it.isPlaying -> it.pause()
            it.playbackState == Player.STATE_ENDED -> { it.seekToDefaultPosition(); it.play() }
            else -> it.play()
        }
    }

    fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }
    fun next() = withController { it.seekToNext() }
    fun previous() = withController { it.seekToPrevious() }
    fun seekBack() = withController { it.seekBack() }
    fun seekForward() = withController { it.seekForward() }

    private fun withController(block: (MediaController) -> Unit) {
        scope.launch { block(controller.await()) }
    }

    private fun publish(player: Player) {
        _state.value = PlaybackState(
            currentSongId = player.currentMediaItem?.mediaId?.toLongOrNull(),
            isPlaying = player.isPlaying,
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
        )
    }

    private companion object {
        const val POSITION_POLL_MS = 500L
        const val MAX_CONNECT_RETRIES = 3
        const val RETRY_DELAY_MS = 1_000L
    }
}

/** The URI also travels in requestMetadata: the session rebuilds items from it (see JetAudioService). */
fun SongData.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri).build())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setArtworkUri(artworkImgUri)
            .build()
    )
    .build()
