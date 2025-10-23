package com.juandev.otobit.presentation.screens.player

import android.annotation.SuppressLint
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem // Importar MediaItem
import androidx.media3.common.MediaMetadata
import com.juandev.otobit.core.player.service.JetAudioServiceHandler
import com.juandev.otobit.core.player.service.JetAudioState
import com.juandev.otobit.core.player.service.PlayerEvent
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val audioServiceHandler: JetAudioServiceHandler,
    private val songRepository: SongRepository,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    // No necesitas navArgs aquí si solo usas el songId del savedStateHandle
    // val navArgs: PlayerNow = savedStateHandle.toRoute<PlayerNow>()
    // private var songIdFromNav = navArgs.songId // Ya lo obtienes en init

    private val _uiStatePlayer = MutableStateFlow(PlayerScreenUiState())
    val uiStatePlayer: StateFlow<PlayerScreenUiState> = _uiStatePlayer.asStateFlow()

    init {
        val initialSongId = savedStateHandle.get<Long>("songId") ?: -1L
        if (initialSongId != -1L) {
            loadInitialSongDataAndPlaylist(initialSongId)
        }

        viewModelScope.launch {
            audioServiceHandler.audioState.collectLatest { mediaState -> // Usar collectLatest
                when (mediaState) {
                    JetAudioState.Initial -> _uiStatePlayer.update { it.copy(loadState = ScreenLoadState.Initial) }
                    is JetAudioState.Buffering -> calculateProgressValue(mediaState.progress)
                    is JetAudioState.CurrentPlaying -> {
                        // mediaState.mediaItemIndex ahora DEBERÍA ser el songId (como Int, lo convertimos a Long)
                        // Si JetAudioState.CurrentPlaying se actualizó para tener songId: Long directamente, mejor.
                        // Por ahora, asumimos que mediaItemIndex es el songId convertido a Int en el servicio.
                        val newSongIdFromService = mediaState.mediaItemIndex.toLong()

                        if (newSongIdFromService != _uiStatePlayer.value.currentSelectedSong.id ||
                            mediaState.duration != _uiStatePlayer.value.duration || // También chequear si la duración cambió
                            mediaState.isPlaying != _uiStatePlayer.value.isPlaying) { // O el estado de reproducción

                            if (newSongIdFromService != _uiStatePlayer.value.currentSelectedSong.id) {
                                // La canción cambió, necesitamos cargar sus detalles
                                _uiStatePlayer.update { it.copy(loadState = ScreenLoadState.Loading) } // Indicar carga
                                val newSongDetails = songRepository.getSongDataById(newSongIdFromService)
                                if (newSongDetails != null) {
                                    _uiStatePlayer.update {
                                        it.copy(
                                            currentSelectedSong = newSongDetails,
                                            isPlaying = mediaState.isPlaying,
                                            duration = mediaState.duration,
                                            currentPosition = 0L, // Resetear posición para nueva canción
                                            progress = 0f,      // Resetear progreso
                                            progressString = formatDuration(0L),
                                            // currentPlayingIndex = newSongIdFromService.toInt(), // O el índice real si lo necesitas
                                            loadState = ScreenLoadState.Ready
                                        )
                                    }
                                } else {
                                    _uiStatePlayer.update { it.copy(loadState = ScreenLoadState.Error("Nueva canción no encontrada: $newSongIdFromService")) }
                                }
                            } else {
                                // La canción es la misma, solo actualiza isPlaying, duration, etc.
                                _uiStatePlayer.update {
                                    it.copy(
                                        isPlaying = mediaState.isPlaying,
                                        duration = mediaState.duration
                                        // No actualices currentPosition/progress aquí, eso lo hace JetAudioState.Progress
                                    )
                                }
                            }
                        }
                    }

                    is JetAudioState.Playing -> _uiStatePlayer.update { it.copy(isPlaying = mediaState.isPlaying) } // Esto podría ser redundante si CurrentPlaying lo maneja
                    is JetAudioState.Progress -> calculateProgressValue(mediaState.progress)
                    is JetAudioState.Ready -> { // Ready ahora podría indicar que el player está listo, no necesariamente una canción nueva
                        _uiStatePlayer.update {
                            it.copy(
                                duration = mediaState.duration, // Actualizar duración si es relevante aquí
                                loadState = ScreenLoadState.Ready // O un estado más específico
                            )
                        }
                    }
                }
            }
        }
    }

    private fun loadInitialSongDataAndPlaylist(songId: Long) {
        viewModelScope.launch {
            _uiStatePlayer.update { it.copy(loadState = ScreenLoadState.Loading) }
            try {
                val initialSong = songRepository.getSongDataById(songId)
                if (initialSong != null) {
                    _uiStatePlayer.update {
                        it.copy(
                            currentSelectedSong = initialSong,
                            // currentPlayingIndex = songId.toInt(), // O el índice real de la playlist
                            loadState = ScreenLoadState.Ready // Temporalmente Ready, el servicio confirmará
                        )
                    }

                    val allSongs = songRepository.getAllSongs() // List<SongData>
                    if (allSongs.isNotEmpty()) {
                        val mediaItems = allSongs.map { songData ->
                            MediaItem.Builder()
                                .setMediaId(songData.id.toString()) // CRUCIAL: mediaId es el songId
                                .setUri(songData.uri)
                                .setMediaMetadata(
                                    MediaMetadata.Builder()
                                        .setAlbumArtist(songData.artist)
                                        .setDisplayTitle(songData.title)
                                        .setSubtitle(songData.displayName)
                                        .setArtworkUri(songData.artworkImgUri)
                                        .build()
                                )
                                .build()
                        }
                        audioServiceHandler.onPlayerEvents(
                            PlayerEvent.PrepareSongByIdAndPlaylist(
                                songList = mediaItems,
                                initialSongId = initialSong.id,
                                playWhenReady = true // O true si quieres que empiece a sonar de inmediato
                            )
                        )
                    } else {
                         _uiStatePlayer.update { it.copy(loadState = ScreenLoadState.Error("Playlist vacía")) }
                    }

                } else {
                    _uiStatePlayer.update { it.copy(loadState = ScreenLoadState.Error("No song found with ID: $songId")) }
                }
            } catch (e: Exception) {
                 _uiStatePlayer.update { it.copy(loadState = ScreenLoadState.Error("Error cargando datos: ${e.message}")) }
            }
        }
    }


    fun onUIEvents(uiEvent: UIEventsPlayer) = viewModelScope.launch { // No es necesario que sea una corutina aquí
        when (uiEvent) {
            UIEventsPlayer.SeekToPrevious -> audioServiceHandler.onPlayerEvents(PlayerEvent.SeekToPrevious)
            UIEventsPlayer.SeekToNext -> audioServiceHandler.onPlayerEvents(PlayerEvent.SeekToNext)
            is UIEventsPlayer.PlayPause -> {
                audioServiceHandler.onPlayerEvents(PlayerEvent.PlayPause)
            }

            is UIEventsPlayer.SeekToProgress -> {
                // La lógica de cálculo de seekPosition se mueve mejor al servicio si es posible,
                // pero si no, asegúrate que _uiStatePlayer.value.duration es correcto.
                val seekPosition = ((_uiStatePlayer.value.duration * uiEvent.progress) / 100f).toLong()
                audioServiceHandler.onPlayerEvents(
                    PlayerEvent.SeekTo(seekPosition), // Asegúrate que este evento existe y JetAudioServiceHandler lo maneja
                )
            }
        }
    }

    private fun calculateProgressValue(currentProgress: Long) {
        val duration = _uiStatePlayer.value.duration
        val progressFraction = if (duration > 0L) {
            ((currentProgress.toFloat() / duration.toFloat()) * 100f) // No multiplicar por 100f aquí si el slider espera 0.0 a 1.0
        } else {
            0f
        }


        _uiStatePlayer.update {
            it.copy(
                currentPosition = currentProgress,
                progress = progressFraction, // progress es Float de 0f a 1f para el Slider usualmente
                progressString = formatDuration(currentProgress)
            )
        }
    }

    @SuppressLint("DefaultLocale")
    fun formatDuration(duration: Long): String {
        val minutes = TimeUnit.MINUTES.convert(duration, TimeUnit.MILLISECONDS)
        val seconds = TimeUnit.SECONDS.convert(duration, TimeUnit.MILLISECONDS) -
                TimeUnit.MINUTES.toSeconds(minutes)
        return String.format("%02d:%02d", minutes, seconds)
    }
}

val EMPTY_SONG_DATA = SongData(
    0L, "No se encontro la canción", "No Found", "", "", 0, "".toUri(), "".toUri()
)

data class PlayerScreenUiState(
    val loadState: ScreenLoadState = ScreenLoadState.Initial,
    val duration: Long = 0L,
    val currentPosition: Long = 0L,
    val progress: Float = 0f, // De 0.0f a 1.0f
    val progressString: String = "00:00",
    val isPlaying: Boolean = false,
    val currentSelectedSong: SongData = EMPTY_SONG_DATA,
    // val songsList: List<SongData> = emptyList(), // No parece usarse en la UI directamente
    // val currentPlayingIndex: Int = -1 // Puede ser útil para la UI si muestras "Canción X de Y"
)

sealed class UIEventsPlayer {
    object PlayPause : UIEventsPlayer()
    data class SeekToProgress(val progress: Float) : UIEventsPlayer() // progress aquí es 0f a 100f? o 0f a 1f? Ajustar
    object SeekToPrevious : UIEventsPlayer()
    object SeekToNext : UIEventsPlayer()
    // data class UpdateProgress(val newProgress: Float) : UIEventsPlayer() // Probablemente no necesario
}

sealed class ScreenLoadState {
    object Initial : ScreenLoadState()
    object Loading : ScreenLoadState()
    object Ready : ScreenLoadState()
    data class Error(val message: String?) : ScreenLoadState()
}
