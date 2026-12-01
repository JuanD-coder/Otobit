package com.juandev.otobit.presentation.screens.collection

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.juandev.otobit.core.navigation.SongCollection
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.PlaylistRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CollectionViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    songRepository: SongRepository,
    private val playlistRepository: PlaylistRepository,
    private val player: MusicPlayer,
) : ViewModel() {

    private val route = savedStateHandle.toRoute<SongCollection>()
    val title: String = route.title
    private val playlistId: Long? = route.key.toLongOrNull()?.takeIf { route.kind == SongCollection.PLAYLIST }
    val isPlaylist: Boolean = playlistId != null

    val songs: StateFlow<List<SongData>> = when (route.kind) {
        SongCollection.ARTIST -> songRepository.observeSongsByArtist(route.key)
        SongCollection.ALBUM -> route.key.toLongOrNull()?.let(songRepository::observeSongsByAlbum) ?: flowOf(emptyList())
        SongCollection.PLAYLIST -> playlistId?.let(playlistRepository::observeSongs) ?: flowOf(emptyList())
        else -> flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentSongId: StateFlow<Long?> = player.state.map { it.currentSongId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun play(songId: Long) = player.playSongs(songs.value, songId)

    fun removeFromPlaylist(songId: Long) {
        val id = playlistId ?: return
        viewModelScope.launch { playlistRepository.removeSong(id, songId) }
    }

    fun shuffle() {
        songs.value.randomOrNull()?.let { player.playSongs(songs.value, it.id, shuffle = true) }
    }
}
