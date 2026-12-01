package com.juandev.otobit.presentation.screens.player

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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Shows whatever the session is playing; the queue is started from the library screens. */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val playerConnection: PlayerConnection,
    private val songRepository: SongRepository,
) : ViewModel() {

    private val currentSong = playerConnection.state
        .map { it.currentSongId }
        .distinctUntilChanged()
        .map { id -> id?.let { songRepository.getSongDataById(it) } }

    val uiStatePlayer: StateFlow<PlayerScreenUiState> = combine(
        currentSong, playerConnection.state, playerConnection.positionMs
    ) { song, playback, position ->
        PlayerScreenUiState(
            duration = playback.durationMs,
            currentPosition = position,
            progress = progressPercent(position, playback.durationMs),
            progressString = formatDuration(position),
            isPlaying = playback.isPlaying,
            currentSelectedSong = song ?: EMPTY_SONG_DATA,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerScreenUiState())

    fun onUIEvents(uiEvent: UIEventsPlayer) {
        when (uiEvent) {
            UIEventsPlayer.PlayPause -> playerConnection.playPause()
            UIEventsPlayer.SeekToPrevious -> playerConnection.previous()
            UIEventsPlayer.SeekToNext -> playerConnection.next()
            is UIEventsPlayer.SeekToProgress ->
                playerConnection.seekTo(positionForPercent(uiEvent.progress, uiStatePlayer.value.duration))
        }
    }
}

val EMPTY_SONG_DATA = SongData(
    0L, "No se encontro la canción", "No Found", "", "", 0, "".toUri(), "".toUri()
)

data class PlayerScreenUiState(
    val duration: Long = 0L,
    val currentPosition: Long = 0L,
    val progress: Float = 0f, // 0..100
    val progressString: String = "00:00",
    val isPlaying: Boolean = false,
    val currentSelectedSong: SongData = EMPTY_SONG_DATA,
)

sealed class UIEventsPlayer {
    data object PlayPause : UIEventsPlayer()
    data object SeekToPrevious : UIEventsPlayer()
    data object SeekToNext : UIEventsPlayer()
    data class SeekToProgress(val progress: Float) : UIEventsPlayer() // 0..100
}
