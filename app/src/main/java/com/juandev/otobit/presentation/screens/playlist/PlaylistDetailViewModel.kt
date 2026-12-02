package com.juandev.otobit.presentation.screens.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.PlaylistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import com.juandev.otobit.presentation.ui.components.IMAGE_ERROR_MESSAGE
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One playlist: header data, its songs in order, playback and editing. */
@HiltViewModel
class PlaylistDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val playlistRepository: PlaylistRepository,
    private val player: MusicPlayer,
) : ViewModel() {

    private val playlistId: Long = savedStateHandle["playlistId"] ?: -1L

    val playlist: StateFlow<Playlist?> = playlistRepository.observePlaylists()
        .map { list -> list.find { it.id == playlistId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val songs: StateFlow<List<SongData>> = playlistRepository.observeSongs(playlistId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentSongId: StateFlow<Long?> = player.state.map { it.currentSongId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val isPlaying: StateFlow<Boolean> = player.state.map { it.isPlaying }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun play(songId: Long) = player.playSongs(songs.value, songId)

    fun playOnly(selected: List<SongData>) {
        selected.firstOrNull()?.let { player.playSongs(selected, it.id) }
    }

    fun playAll() {
        songs.value.firstOrNull()?.let { play(it.id) }
    }

    fun shuffle() {
        songs.value.randomOrNull()?.let { player.playSongs(songs.value, it.id, shuffle = true) }
    }

    fun remove(songId: Long) {
        viewModelScope.launch { playlistRepository.removeSong(playlistId, songId) }
    }

    fun reorder(songIds: List<Long>) {
        viewModelScope.launch { playlistRepository.reorder(playlistId, songIds) }
    }

    fun rename(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { playlistRepository.rename(playlistId, name.trim()) }
    }

    fun setPattern(seed: Int) {
        viewModelScope.launch { playlistRepository.setCover(playlistId, null, seed) }
    }

    fun useCollage() {
        viewModelScope.launch { playlistRepository.setCover(playlistId, null, null) }
    }

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun setImage(sourceUri: String) {
        viewModelScope.launch {
            try {
                playlistRepository.setCoverImage(playlistId, sourceUri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.trySend(IMAGE_ERROR_MESSAGE)
            }
        }
    }

    /** The screen closes right after confirming, so the delete must outlive the ViewModel scope. */
    fun delete() {
        viewModelScope.launch(NonCancellable) { playlistRepository.delete(playlistId) }
    }
}

/** [songs] in the order of [order]: songs no longer there are dropped, new ones go to the end. */
fun followOrder(order: List<SongData>, songs: List<SongData>): List<SongData> {
    val place = order.withIndex().associate { (i, s) -> s.id to i }
    return songs.sortedBy { place[it.id] ?: Int.MAX_VALUE }
}

/** [items] with the element at [from] moved to [to]; unchanged when either index is out of range. */
fun <T> moveItem(items: List<T>, from: Int, to: Int): List<T> {
    if (from !in items.indices || to !in items.indices) return items
    return items.toMutableList().apply { add(to, removeAt(from)) }
}
