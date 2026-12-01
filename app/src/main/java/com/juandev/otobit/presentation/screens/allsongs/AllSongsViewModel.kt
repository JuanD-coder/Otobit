package com.juandev.otobit.presentation.screens.allsongs

import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.player.PlayerConnection
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.core.player.positionForPercent
import com.juandev.otobit.core.player.progressPercent
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AllSongsViewModel @Inject constructor(
    private val playerConnection: PlayerConnection,
    private val songRepository: SongRepository,
) : ViewModel() {

    private val songs = songRepository.observeSongs()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val loadState = MutableStateFlow<ScreenLoadState>(ScreenLoadState.Initial)

    val uiState: StateFlow<AllSongsScreenUiState> = combine(
        songs, loadState, playerConnection.state, playerConnection.positionMs
    ) { songs, loadState, playback, position ->
        AllSongsScreenUiState(
            loadState = loadState,
            duration = playback.durationMs,
            currentPosition = position,
            progress = progressPercent(position, playback.durationMs),
            progressString = formatDuration(position),
            isPlaying = playback.isPlaying,
            currentSelectedSong = songs.find { it.id == playback.currentSongId } ?: EMPTY_SONG_DATA,
            songsList = songs,
            currentPlayingIndex = songs.indexOfFirst { it.id == playback.currentSongId },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AllSongsScreenUiState())

    init {
        loadSongData()
    }

    fun onUIEvents(uiEvent: UIEventsListSongs) {
        when (uiEvent) {
            UIEventsListSongs.PlayPause -> playerConnection.playPause()
            UIEventsListSongs.SeekToNext -> playerConnection.next()
            is UIEventsListSongs.SongSelected -> playerConnection.playSongs(songs.value, uiEvent.songId)
            is UIEventsListSongs.SeekToProgress ->
                playerConnection.seekTo(positionForPercent(uiEvent.progress, uiState.value.duration))
        }
    }

    private fun loadSongData() {
        viewModelScope.launch {
            loadState.value = ScreenLoadState.Loading
            loadState.value = try {
                songRepository.refreshLibrary()
                // Room has committed the sync; the stored library is the source of truth.
                if (songRepository.observeSongs().first().isEmpty()) ScreenLoadState.Error("No songs found")
                else ScreenLoadState.Ready
            } catch (e: Exception) {
                ScreenLoadState.Error("Failed to load songs: ${e.message}")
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
    val progress: Float = 0f, // 0..100
    val progressString: String = "00:00",
    val isPlaying: Boolean = false,
    val currentSelectedSong: SongData = EMPTY_SONG_DATA,
    val songsList: List<SongData> = emptyList(),
    val currentPlayingIndex: Int = -1
)

sealed class UIEventsListSongs {
    data object PlayPause : UIEventsListSongs()
    data object SeekToNext : UIEventsListSongs()
    data class SongSelected(val songId: Long) : UIEventsListSongs()
    data class SeekToProgress(val progress: Float) : UIEventsListSongs() // 0..100
}

sealed class ScreenLoadState {
    data object Initial : ScreenLoadState()
    data object Loading : ScreenLoadState()
    data object Ready : ScreenLoadState()
    data class Error(val message: String?) : ScreenLoadState()
}
