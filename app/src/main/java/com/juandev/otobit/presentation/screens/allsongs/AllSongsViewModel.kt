package com.juandev.otobit.presentation.screens.allsongs

import android.annotation.SuppressLint
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.juandev.otobit.core.player.service.JetAudioServiceHandler
import com.juandev.otobit.core.player.service.JetAudioState
import com.juandev.otobit.core.player.service.PlayerEvent
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

@OptIn(SavedStateHandleSaveableApi::class)
@HiltViewModel
class AllSongsViewModel @Inject constructor(
    private val audioServiceHandler: JetAudioServiceHandler,
    private val songRepository: SongRepository,
) : ViewModel() {

    private val _uiStateListSongs = MutableStateFlow(AllSongsScreenUiState())
    val uiState: StateFlow<AllSongsScreenUiState> = _uiStateListSongs.asStateFlow()

    init {
        loadSongData()
    }

    init {
        viewModelScope.launch {
            audioServiceHandler.audioState.collectLatest { mediaState ->
                when (mediaState) {
                    JetAudioState.Initial -> _uiStateListSongs.update { it.copy(loadState = ScreenLoadState.Initial) }
                    is JetAudioState.Buffering -> {
                        // Update loading state or a specific buffering indicator
                        _uiStateListSongs.update { it.copy(progress = mediaState.progress / 1000f) } // Assuming progress is in millis
                    }
                    is JetAudioState.CurrentPlaying -> {
                        // mediaState.mediaItemIndex is now treated as songId (as Int)
                        // IMPORTANT: Strongly consider changing mediaItemIndex to songId: Long in JetAudioState
                        val currentSongId = mediaState.mediaItemIndex.toLong() 
                        val currentSong = _uiStateListSongs.value.songsList.find { it.id == currentSongId }

                        _uiStateListSongs.update {
                            it.copy(
                                currentSelectedSong = currentSong ?: EMPTY_SONG_DATA,
                                currentPlayingIndex = _uiStateListSongs.value.songsList.indexOfFirst { song -> song.id == currentSongId }, // Update index if needed for UI
                                isPlaying = mediaState.isPlaying,
                                duration = mediaState.duration,
                                // Reset progress for new song, actual progress will come from JetAudioState.Progress
                                currentPosition = 0L,
                                progress = 0f,
                                progressString = formatDuration(0L)
                            )
                        }
                    }
                    is JetAudioState.Playing -> _uiStateListSongs.update { it.copy(isPlaying = mediaState.isPlaying) }
                    is JetAudioState.Progress -> calculateProgressValue(mediaState.progress)
                    is JetAudioState.Ready -> { 
                        _uiStateListSongs.update {
                            it.copy(
                                loadState = ScreenLoadState.Ready 
                            )
                        }
                    }
                    // is JetAudioState.Error -> _uiStateListSongs.update { it.copy(loadState = ScreenLoadState.Error(mediaState.message)) }
                    else -> { /* Handle other states if necessary */ }
                }
            }
        }
    }

    fun onUIEvents(uiEvent: UIEventsListSongs) = viewModelScope.launch {
        when (uiEvent) {
            UIEventsListSongs.Backward -> audioServiceHandler.onPlayerEvents(PlayerEvent.Backward)
            UIEventsListSongs.Forward -> audioServiceHandler.onPlayerEvents(PlayerEvent.Forward)
            UIEventsListSongs.SeekToPrevious -> audioServiceHandler.onPlayerEvents(PlayerEvent.SeekToPrevious)
            UIEventsListSongs.SeekToNext -> audioServiceHandler.onPlayerEvents(PlayerEvent.SeekToNext)
            is UIEventsListSongs.PlayPause -> {
                audioServiceHandler.onPlayerEvents(PlayerEvent.PlayPause)
            }
            is UIEventsListSongs.SeekToProgress -> {
                audioServiceHandler.onPlayerEvents(
                    PlayerEvent.SeekTo(_uiStateListSongs.value.duration * uiEvent.progress.toLong())
                    //seekPosition = (_uiStateListSongs.value.duration * uiEvent.progress).toLong() // uiEvent.progress should be 0f to 1f
                )
            }
            is UIEventsListSongs.SongSelected -> { 
                val songsToPlay = _uiStateListSongs.value.songsList
                if (songsToPlay.isNotEmpty()) {
                    val mediaItems = songsToPlay.map { songData ->
                        MediaItem.Builder()
                            .setUri(songData.uri)
                            .setMediaId(songData.id.toString()) // Crucial: Set mediaId to song's unique ID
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
                            initialSongId = uiEvent.songId,
                            playWhenReady = true // Start playing when selected
                        )
                    )
                }
            }
            is UIEventsListSongs.UpdateProgress -> {
                _uiStateListSongs.update { it.copy(progress = uiEvent.newProgress) }
                 audioServiceHandler.onPlayerEvents(PlayerEvent.SeekTo(_uiStateListSongs.value.duration * uiEvent.newProgress.toLong()))
            }
        }
    }

    @SuppressLint("DefaultLocale")
    fun formatDuration(duration: Long): String {
        if (duration <= 0L) return "00:00"
        val minutes = TimeUnit.MILLISECONDS.toMinutes(duration)
        val seconds = TimeUnit.MILLISECONDS.toSeconds(duration) - TimeUnit.MINUTES.toSeconds(minutes)
        return String.format("%02d:%02d", minutes, seconds)
    }

    override fun onCleared() {
        // audioServiceHandler.onPlayerEvents(PlayerEvent.Stop) // Consider if Stop is still the right event or if service handles its lifecycle
        super.onCleared()
    }

    private fun calculateProgressValue(currentProgress: Long) {
        val duration = _uiStateListSongs.value.duration
        val progressFraction = if (duration > 0L && currentProgress >= 0L && currentProgress <= duration) {
            currentProgress.toFloat() / duration.toFloat() // Value between 0.0 and 1.0
        } else {
            0f
        }

        _uiStateListSongs.update {
            it.copy(
                currentPosition = currentProgress,
                progress = progressFraction,
                progressString = formatDuration(currentProgress)
            )
        }
    }

    private fun loadSongData() {
        viewModelScope.launch {
            _uiStateListSongs.update { it.copy(loadState = ScreenLoadState.Loading) }
            try {
                val songs = songRepository.getAllSongs()
                _uiStateListSongs.update {
                    it.copy(
                        songsList = songs,
                        loadState = if (songs.isEmpty()) ScreenLoadState.Error("No songs found") else ScreenLoadState.Ready
                    )
                }
                // Optional: Prepare playlist on load without playing
                /*
                if (songs.isNotEmpty()) {
                    val mediaItems = songs.map { songData ->
                        MediaItem.Builder()
                            .setUri(songData.uri)
                            .setMediaId(songData.id.toString())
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
                            initialSongId = songs.first().id, // Example: prepare with the first song
                            playWhenReady = false 
                        )
                    )
                }
                */
            } catch (e: Exception) {
                _uiStateListSongs.update {
                    it.copy(
                        loadState = ScreenLoadState.Error("Failed to load songs: ${e.message}")
                    )
                }
            }
        }
    }
}

private val EMPTY_SONG_DATA = SongData(
    0L, "", "", "", "", 0, "".toUri(), "".toUri()
)

data class AllSongsScreenUiState(
    val loadState: ScreenLoadState = ScreenLoadState.Initial,
    val duration: Long = 0L,
    val currentPosition: Long = 0L,
    val progress: Float = 0f, // Should be 0.0 to 1.0
    val progressString: String = "00:00",
    val isPlaying: Boolean = false,
    val currentSelectedSong: SongData = EMPTY_SONG_DATA,
    val songsList: List<SongData> = emptyList(),
    val currentPlayingIndex: Int = -1
)

sealed class UIEventsListSongs {
    object PlayPause : UIEventsListSongs()
    data class SongSelected(val songId: Long) : UIEventsListSongs() 
    data class SeekToProgress(val progress: Float) : UIEventsListSongs() 
    object SeekToPrevious : UIEventsListSongs()
    object SeekToNext : UIEventsListSongs()
    object Backward : UIEventsListSongs()
    object Forward : UIEventsListSongs()
    data class UpdateProgress(val newProgress: Float) : UIEventsListSongs()
}

sealed class ScreenLoadState {
    object Initial : ScreenLoadState()
    object Loading : ScreenLoadState()
    object Ready : ScreenLoadState()
    data class Error(val message: String?) : ScreenLoadState()
}
