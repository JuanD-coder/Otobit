package com.juandev.otobit.presentation.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.player.formatDuration
import com.juandev.otobit.core.player.positionForPercent
import com.juandev.otobit.core.player.progressPercent
import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.domain.player.RepeatMode
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shows whatever the session is playing; the queue is started from the library screens. */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val player: MusicPlayer,
    private val songRepository: SongRepository,
    private val listeningRepository: ListeningRepository,
    settingsRepository: AppSettingsRepository,
) : ViewModel() {

    // Re-reads the song whenever the library changes, so a metadata edit shows in the player right away.
    private val currentSong = combine(player.state.map { it.currentSongId }.distinctUntilChanged(), songRepository.observeSongs()) { id, songs ->
        songs.find { it.id == id }
    }

    val uiStatePlayer: StateFlow<PlayerScreenUiState> = combine(
        currentSong, player.state, player.positionMs, settingsRepository.getThemeSettings(), listeningRepository.observeFavoriteIds()
    ) { song, playback, position, settings, favorites ->
        PlayerScreenUiState(
            duration = playback.durationMs,
            currentPosition = position,
            progress = progressPercent(position, playback.durationMs),
            progressString = formatDuration(position),
            durationString = formatDuration(playback.durationMs),
            isPlaying = playback.isPlaying,
            currentSelectedSong = song ?: EMPTY_SONG_DATA,
            shuffleEnabled = playback.shuffleEnabled,
            repeatMode = playback.repeatMode,
            queue = playback.queue,
            currentQueueIndex = playback.currentIndex,
            sleepTimerEndsAtMs = playback.sleepTimerEndsAtMs,
            background = settings.playerBackground,
            isFavorite = playback.currentSongId?.let { it in favorites } == true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlayerScreenUiState())

    fun toggleFavorite(songId: Long) { viewModelScope.launch { listeningRepository.toggleFavorite(songId) } }

    val favoriteIds: StateFlow<Set<Long>> = listeningRepository.observeFavoriteIds()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    fun onUIEvents(uiEvent: UIEventsPlayer) {
        when (uiEvent) {
            UIEventsPlayer.PlayPause -> player.playPause()
            UIEventsPlayer.SeekToPrevious -> player.previous()
            UIEventsPlayer.SeekToNext -> player.next()
            UIEventsPlayer.ToggleShuffle -> player.toggleShuffle()
            UIEventsPlayer.CycleRepeatMode -> player.cycleRepeatMode()
            is UIEventsPlayer.SeekToProgress ->
                player.seekTo(positionForPercent(uiEvent.progress, uiStatePlayer.value.duration))
            is UIEventsPlayer.SetSleepTimer -> player.setSleepTimer(uiEvent.minutes)
            is UIEventsPlayer.PlayQueueItem -> player.playQueueItem(uiEvent.index)
            is UIEventsPlayer.RemoveQueueItem -> player.removeQueueItem(uiEvent.index)
            UIEventsPlayer.ToggleFavorite -> player.state.value.currentSongId?.let { id ->
                viewModelScope.launch { listeningRepository.toggleFavorite(id) }
            }
        }
    }
}

val EMPTY_SONG_DATA = SongData(
    0L, "No se encontro la canción", "No Found", "", "", 0, "", null
)

data class PlayerScreenUiState(
    val duration: Long = 0L,
    val currentPosition: Long = 0L,
    val progress: Float = 0f, // 0..100
    val progressString: String = "00:00",
    val durationString: String = "00:00",
    val isPlaying: Boolean = false,
    val currentSelectedSong: SongData = EMPTY_SONG_DATA,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val queue: List<QueueItem> = emptyList(),
    val currentQueueIndex: Int = -1,
    val sleepTimerEndsAtMs: Long? = null,
    val background: PlayerBackground = PlayerBackground.GRADIENT,
    val isFavorite: Boolean = false,
)

sealed class UIEventsPlayer {
    data object PlayPause : UIEventsPlayer()
    data object SeekToPrevious : UIEventsPlayer()
    data object SeekToNext : UIEventsPlayer()
    data object ToggleShuffle : UIEventsPlayer()
    data object CycleRepeatMode : UIEventsPlayer()
    data object ToggleFavorite : UIEventsPlayer()
    data class SeekToProgress(val progress: Float) : UIEventsPlayer() // 0..100
    data class SetSleepTimer(val minutes: Int?) : UIEventsPlayer() // null cancels
    data class PlayQueueItem(val index: Int) : UIEventsPlayer()
    data class RemoveQueueItem(val index: Int) : UIEventsPlayer()
}
