package com.juandev.otobit.presentation.screens.allsongs

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.model.SongSort
import com.juandev.otobit.domain.model.SongSortBy
import com.juandev.otobit.domain.model.sortSongs
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AllSongsViewModel(
    private val player: MusicPlayer,
    private val songRepository: SongRepository,
    private val settings: AppSettingsRepository,
    work: CoroutineDispatcher,
) : ViewModel() {

    @Inject
    constructor(player: MusicPlayer, songRepository: SongRepository, settings: AppSettingsRepository) : this(player, songRepository, settings, Dispatchers.Default)

    val sort: StateFlow<SongSort> = settings.getSongSort().stateIn(viewModelScope, SharingStarted.Eagerly, SongSort())

    private val songs = combine(songRepository.observeSongs(), settings.getSongSort(), ::sortSongs).flowOn(work)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val loadState = MutableStateFlow<ScreenLoadState>(ScreenLoadState.Initial)

    val uiState: StateFlow<AllSongsScreenUiState> = combine(
        songs, loadState, player.state
    ) { songs, loadState, playback ->
        AllSongsScreenUiState(
            loadState = loadState,
            songsList = songs,
            currentSongId = playback.currentSongId,
            isPlaying = playback.isPlaying,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AllSongsScreenUiState())

    init {
        loadSongData()
    }

    fun onUIEvents(uiEvent: UIEventsListSongs) {
        when (uiEvent) {
            is UIEventsListSongs.SongSelected -> player.playSongs(songs.value, uiEvent.songId)
            UIEventsListSongs.ShuffleAll -> songs.value.randomOrNull()?.let {
                player.playSongs(songs.value, it.id, shuffle = true)
            }
            is UIEventsListSongs.PlaySelected -> uiEvent.songs.firstOrNull()?.let { player.playSongs(uiEvent.songs, it.id) }
        }
    }

    fun sortBy(by: SongSortBy) {
        viewModelScope.launch { settings.setSongSort(sort.value.choose(by)) }
    }

    private fun loadSongData() {
        viewModelScope.launch {
            loadState.value = ScreenLoadState.Loading
            loadState.value = try {
                if (songRepository.refreshLibrary().total == 0) ScreenLoadState.Error("No songs found")
                else ScreenLoadState.Ready
            } catch (e: Exception) {
                ScreenLoadState.Error("Failed to load songs: ${e.message}")
            }
        }
    }
}

data class AllSongsScreenUiState(
    val loadState: ScreenLoadState = ScreenLoadState.Initial,
    val songsList: List<SongData> = emptyList(),
    val currentSongId: Long? = null,
    val isPlaying: Boolean = false,
)

sealed class UIEventsListSongs {
    data class SongSelected(val songId: Long) : UIEventsListSongs()
    data object ShuffleAll : UIEventsListSongs()
    data class PlaySelected(val songs: List<SongData>) : UIEventsListSongs()
}

sealed class ScreenLoadState {
    data object Initial : ScreenLoadState()
    data object Loading : ScreenLoadState()
    data object Ready : ScreenLoadState()
    data class Error(val message: String?) : ScreenLoadState()
}
