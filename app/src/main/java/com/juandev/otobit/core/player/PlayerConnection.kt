package com.juandev.otobit.core.player

import kotlinx.coroutines.withContext
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.juandev.otobit.core.player.service.JetAudioService
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.player.PlaybackState
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.domain.player.RepeatMode
import com.juandev.otobit.domain.player.next
import com.juandev.otobit.domain.repository.SongRepository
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * UI-side entry point to playback. Talks to [JetAudioService] through a [MediaController],
 * as recommended by the Media3 docs. [connect]/[disconnect] follow the activity's onStart/onStop.
 */
@Singleton
class PlayerConnection @Inject constructor(
    @ApplicationContext private val context: Context,
    songRepository: SongRepository,
) : MusicPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller = CompletableDeferred<MediaController>()
    private var connected: MediaController? = null
    private var lastPositionMs = 0L
    private var started = false
    private var failedAttempts = 0

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    /** Current position, polled only while collected. */
    override val positionMs: Flow<Long> = flow {
        while (true) {
            connected?.let { lastPositionMs = it.currentPosition }
            emit(lastPositionMs)
            delay(POSITION_POLL_MS)
        }
    }

    init {
        // An edited cover must reach the running queue (player, theme seed, notification) without restarting playback.
        scope.launch {
            songRepository.observeSongs().collect { songs ->
                val queue = _state.value.queue
                val updates = if (queue.isEmpty()) emptyList() else withContext(Dispatchers.Default) { queue.artworkUpdates(songs) }
                if (updates.isNotEmpty()) withController { applyArtwork(it, updates) }
            }
        }
    }

    private val listener = object : Player.Listener {
        // The queue may have thousands of songs: it is only read again when it changed.
        override fun onEvents(player: Player, events: Player.Events) =
            publish(player, events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED))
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
            publish(ready, queueChanged = true)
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

    override fun playSongs(songs: List<SongData>, startSongId: Long, shuffle: Boolean?) = withController {
        val startIndex = songs.indexOfFirst { song -> song.id == startSongId }.coerceAtLeast(0)
        shuffle?.let { enabled -> it.shuffleModeEnabled = enabled }
        it.setMediaItems(songs.map(SongData::toMediaItem), startIndex, 0L)
        it.prepare()
        it.play()
    }

    override fun playPause() = withController {
        when {
            it.isPlaying -> it.pause()
            it.playbackState == Player.STATE_ENDED -> { it.seekToDefaultPosition(); it.play() }
            else -> it.play()
        }
    }

    override fun seekTo(positionMs: Long) = withController { it.seekTo(positionMs) }
    override fun next() = withController { it.seekToNext() }
    override fun previous() = withController { it.seekToPrevious() }
    override fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    override fun cycleRepeatMode() = withController { it.repeatMode = it.repeatMode.toRepeatMode().next().toMedia3() }
    override fun playQueueItem(index: Int) = withController { it.seekToDefaultPosition(index); it.play() }
    override fun removeQueueItem(index: Int) = withController { it.removeMediaItem(index) }

    override fun setSleepTimer(minutes: Int?) {
        val delayMs = (minutes ?: 0) * 60_000L
        // The timer runs in the service: the controller is released while the app is in background.
        // State is only updated once the session accepted the command, so a dropped command shows no timer.
        withController {
            val result = it.sendCustomCommand(
                SessionCommand(SleepTimer.ACTION, Bundle.EMPTY),
                Bundle().apply { putLong(SleepTimer.KEY_DELAY_MS, delayMs) }
            )
            result.addListener({
                val accepted = runCatching { result.get().resultCode == SessionResult.RESULT_SUCCESS }.getOrDefault(false)
                if (accepted) {
                    _state.update { state ->
                        state.copy(sleepTimerEndsAtMs = if (delayMs > 0) System.currentTimeMillis() + delayMs else null)
                    }
                }
            }, ContextCompat.getMainExecutor(context))
        }
    }

    /** Replaces only the metadata of the items: same URI, so ExoPlayer updates them in place and playback goes on. */
    private fun applyArtwork(controller: MediaController, updates: List<QueueArtworkUpdate>) {
        for (update in updates) {
            if (update.index >= controller.mediaItemCount) continue
            val item = controller.getMediaItemAt(update.index)
            if (item.mediaId != update.songId.toString()) continue
            val metadata = item.mediaMetadata.buildUpon().setArtworkUri(update.artworkUri.toUri()).build()
            controller.replaceMediaItem(update.index, item.buildUpon().setMediaMetadata(metadata).build())
        }
    }

    private fun withController(block: (MediaController) -> Unit) {
        scope.launch { block(controller.await()) }
    }

    private fun publish(player: Player, queueChanged: Boolean) {
        _state.update {
            it.copy(
                currentSongId = player.currentMediaItem?.mediaId?.toLongOrNull(),
                isPlaying = player.isPlaying,
                durationMs = player.duration.takeIf { d -> d != C.TIME_UNSET } ?: 0L,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode.toRepeatMode(),
                queue = if (queueChanged) player.playOrder().map { index -> player.getMediaItemAt(index).toQueueItem(index) } else it.queue,
                currentIndex = player.currentMediaItemIndex,
            )
        }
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
    .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(uri.toUri()).build())
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album.ifBlank { null })
            .setArtworkUri(artworkImgUri?.toUri())
            .setDurationMs(duration.toLong())
            .build()
    )
    .build()

/** Playlist indexes in the order they will play (follows the shuffle order when shuffle is on). */
private fun Player.playOrder(): List<Int> {
    val timeline = currentTimeline
    val order = mutableListOf<Int>()
    var index = timeline.getFirstWindowIndex(shuffleModeEnabled)
    while (index != C.INDEX_UNSET) {
        order += index
        index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, shuffleModeEnabled)
    }
    return order
}

private fun MediaItem.toQueueItem(index: Int) = QueueItem(
    index = index,
    songId = mediaId.toLongOrNull() ?: -1L,
    title = mediaMetadata.title?.toString().orEmpty(),
    artist = mediaMetadata.artist?.toString().orEmpty(),
    artworkUri = mediaMetadata.artworkUri?.toString(),
    durationMs = mediaMetadata.durationMs ?: 0L,
)

private fun Int.toRepeatMode() = when (this) {
    Player.REPEAT_MODE_ALL -> RepeatMode.ALL
    Player.REPEAT_MODE_ONE -> RepeatMode.ONE
    else -> RepeatMode.OFF
}

private fun RepeatMode.toMedia3() = when (this) {
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
}

/** Custom session command shared by [PlayerConnection] and the service. */
object SleepTimer {
    const val ACTION = "com.juandev.otobit.SLEEP_TIMER"
    const val KEY_DELAY_MS = "delay_ms"
}
