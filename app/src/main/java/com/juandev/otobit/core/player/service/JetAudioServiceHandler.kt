package com.juandev.otobit.core.player.service

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

class JetAudioServiceHandler @Inject constructor(
    private val exoPlayer: ExoPlayer,
) : Player.Listener {

    private val _audioState: MutableStateFlow<JetAudioState> =
        MutableStateFlow(JetAudioState.Initial)
    val audioState: StateFlow<JetAudioState> = _audioState.asStateFlow()

    private var progressJob: Job? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // No longer storing playlist here as ExoPlayer will manage its own playlist of MediaItems
    // private var currentPlaylist: List<MediaItem> = emptyList()
    // private var currentSongIdInPlaylist: Long = -1L // ExoPlayer's currentMediaItem.mediaId will be the source of truth

    init {
        exoPlayer.addListener(this)
    }

    // setMediaItem y setMediaItemList pueden ser eliminados o adaptados si aún los necesitas para casos simples
    // fun setMediaItem(mediaItem: MediaItem) {
    //     exoPlayer.setMediaItem(mediaItem)
    //     exoPlayer.prepare()
    // }

    // fun setMediaItemList(mediaItems: List<MediaItem>) {
    //     exoPlayer.setMediaItems(mediaItems)
    //     exoPlayer.prepare()
    // }

    @OptIn(UnstableApi::class)
    suspend fun onPlayerEvents(
        playerEvent: PlayerEvent,
        // selectedAudioIndex y seekPosition no se usan directamente aquí con los nuevos eventos
    ) {
        when (playerEvent) {
            PlayerEvent.Backward -> exoPlayer.seekBack()
            PlayerEvent.Forward -> exoPlayer.seekForward()
            PlayerEvent.SeekToPrevious -> if (exoPlayer.hasPreviousMediaItem()) exoPlayer.seekToPreviousMediaItem()
            PlayerEvent.SeekToNext -> if (exoPlayer.hasNextMediaItem()) exoPlayer.seekToNextMediaItem()
            PlayerEvent.PlayPause -> togglePlayOrPause()
            is PlayerEvent.SeekTo -> exoPlayer.seekTo(playerEvent.position) // Asumiendo que PlayerEvent.SeekTo tiene 'position'
            PlayerEvent.Stop -> { // Renombrado de PlayerEvent.Stop a algo más específico si es necesario
                stopProgressUpdate()
                exoPlayer.pause() // O exoPlayer.stop() si quieres liberar recursos
            }
            is PlayerEvent.UpdateProgress -> { // Este evento podría ser redundante si el slider actualiza directamente
                exoPlayer.seekTo(
                    (exoPlayer.duration * playerEvent.newProgress).toLong()
                )
            }
            is PlayerEvent.PrepareSongByIdAndPlaylist -> {
                exoPlayer.setMediaItems(playerEvent.songList, false) // No resetear posición aquí
                val initialIndex = playerEvent.songList.indexOfFirst { it.mediaId == playerEvent.initialSongId.toString() }
                if (initialIndex != -1) {
                    exoPlayer.seekToDefaultPosition(initialIndex)
                    exoPlayer.playWhenReady = playerEvent.playWhenReady
                    exoPlayer.prepare()
                    // El estado se emitirá a través de onMediaItemTransition o onIsPlayingChanged
                }
            }
            // Eliminar PlayerEvent.SelectedAudioChange si ya no es relevante con la nueva lógica
        }
    }

    @OptIn(UnstableApi::class)
    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            ExoPlayer.STATE_BUFFERING -> _audioState.value =
                JetAudioState.Buffering(exoPlayer.currentPosition.coerceAtLeast(0L))

            ExoPlayer.STATE_READY -> {
                val currentMediaItem = exoPlayer.currentMediaItem
                val songId = currentMediaItem?.mediaId?.toLongOrNull() ?: -1L
                _audioState.value = JetAudioState.Ready(exoPlayer.duration.coerceAtLeast(0L))
                // También es un buen momento para emitir CurrentPlaying si no lo hizo onMediaItemTransition
                if (songId != -1L) {
                     _audioState.value = JetAudioState.CurrentPlaying(
                        mediaItemIndex = songId.toInt(), // CUIDADO: songId (Long) a Int. Considera cambiar el tipo en JetAudioState.
                        isPlaying = exoPlayer.isPlaying,
                        duration = exoPlayer.duration.coerceAtLeast(0L)
                    )
                }
            }
            ExoPlayer.STATE_ENDED -> {
                // Aquí puedes manejar lo que sucede cuando termina la reproducción (ej. ir a la siguiente)
                // O dejar que ExoPlayer lo maneje si repeatMode está activado.
                 _audioState.value = JetAudioState.Playing(isPlaying = false) // Indicar que ya no está sonando
            }
            ExoPlayer.STATE_IDLE -> {
                // El reproductor está inactivo, no está reproduciendo nada.
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onIsPlayingChanged(isPlaying: Boolean) {
        _audioState.value = JetAudioState.Playing(isPlaying = isPlaying)

        val currentMediaItem = exoPlayer.currentMediaItem
        val songId = currentMediaItem?.mediaId?.toLongOrNull() ?: -1L
        val duration = exoPlayer.duration.coerceAtLeast(0L)

        if (songId != -1L) {
            _audioState.value = JetAudioState.CurrentPlaying(
                mediaItemIndex = songId.toInt(), // CUIDADO: songId (Long) a Int.
                isPlaying = isPlaying,
                duration = duration
            )
        }

        if (isPlaying) {
            serviceScope.launch { // No es necesario Dispatchers.Main si _audioState ya se observa desde el Main
                startProgressUpdate()
            }
        } else {
            stopProgressUpdate()
        }
    }
    
    @OptIn(UnstableApi::class)
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        // Este callback es crucial para cuando la canción cambia automáticamente o por seekToNext/Previous
        mediaItem?.let {
            val songId = it.mediaId.toLongOrNull() ?: -1L
            val duration = exoPlayer.duration.coerceAtLeast(0L) // La duración puede no estar lista inmediatamente, pero intentamos obtenerla

            if (songId != -1L) {
                 _audioState.value = JetAudioState.CurrentPlaying(
                    mediaItemIndex = songId.toInt(), // CUIDADO: songId (Long) a Int.
                    isPlaying = exoPlayer.isPlaying, // El estado de reproducción puede no haber cambiado aún
                    duration = duration
                )
            }
        }
        // Si la reproducción continúa, onIsPlayingChanged(true) se llamará y manejará startProgressUpdate
        // Si se detiene, onIsPlayingChanged(false) se llamará.
    }


    private suspend fun togglePlayOrPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
        // El estado se actualizará a través de onIsPlayingChanged
    }

    private suspend fun startProgressUpdate() {
        progressJob?.cancel() // Cancela cualquier trabajo anterior
        progressJob = serviceScope.launch {
            while (true) {
                delay(500) // O 1000ms para actualizaciones cada segundo
                if (exoPlayer.isPlaying) { // Solo actualiza si está sonando
                    _audioState.value = JetAudioState.Progress(
                        progress = exoPlayer.currentPosition.coerceAtLeast(0L)
                    )
                }
            }
        }
    }

    private fun stopProgressUpdate() {
        progressJob?.cancel()
        progressJob = null
        // No necesariamente emitir Playing(false) aquí, onIsPlayingChanged se encarga de eso.
    }

    // Asegúrate de limpiar el listener cuando el servicio se destruya (si es un Service de Android)
    // fun releasePlayer() {
    //     exoPlayer.removeListener(this)
    //     exoPlayer.release()
    //     progressJob?.cancel()
    // }
}

// --- Definiciones de Eventos y Estados (mueve a su propio archivo si prefieres) ---

sealed class PlayerEvent {
    object PlayPause : PlayerEvent()
    // object SelectedAudioChange : PlayerEvent() // Evalúa si aún es necesario
    object Backward : PlayerEvent()
    object Forward : PlayerEvent()
    object Stop : PlayerEvent()
    object SeekToPrevious : PlayerEvent()
    object SeekToNext : PlayerEvent()
    data class SeekTo(val position: Long) : PlayerEvent() // Añadido para claridad
    data class UpdateProgress(val newProgress: Float) : PlayerEvent() // Puede ser redundante

    // Nuevo evento para pasar la lista y la canción inicial
    data class PrepareSongByIdAndPlaylist(
        val songList: List<MediaItem>, // El ViewModel preparará MediaItems
        val initialSongId: Long,
        val playWhenReady: Boolean
    ) : PlayerEvent()
}

sealed class JetAudioState {
    object Initial : JetAudioState()
    data class Ready(val duration: Long) : JetAudioState()
    data class Progress(val progress: Long) : JetAudioState()
    data class Buffering(val progress: Long) : JetAudioState()
    data class Playing(val isPlaying: Boolean) : JetAudioState()
    // data class Error(val message: String) : JetAudioState() // Descomenta si lo usas

    // Actualizado para incluir isPlaying y duration.
    // Considera seriamente cambiar mediaItemIndex: Int a songId: Long si tus IDs son Long.
    data class CurrentPlaying(
        val mediaItemIndex: Int, // Representa el songId (convertido a Int)
        val isPlaying: Boolean,
        val duration: Long
    ) : JetAudioState()

    // PlayingState y el otro CurrentPlaying pueden ser eliminados si el de arriba los cubre.
    // data class PlayingState(...) : JetAudioState()
}
