package com.juandev.otobit.presentation.screens.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.LibraryLayout
import com.juandev.otobit.domain.model.LibrarySection
import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.PlaylistRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import com.juandev.otobit.presentation.ui.components.IMAGE_ERROR_MESSAGE
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Lists playlists and creates, deletes or fills them; also backs the "Add to playlist" dialog. */
@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    private val playlistRepository: PlaylistRepository,
    private val settings: AppSettingsRepository,
) : ViewModel() {

    val layout: StateFlow<LibraryLayout> = settings.getLibraryLayout(LibrarySection.PLAYLISTS)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryLayout.default(LibrarySection.PLAYLISTS))

    fun setLayout(layout: LibraryLayout) {
        viewModelScope.launch { settings.setLibraryLayout(LibrarySection.PLAYLISTS, layout) }
    }

    val playlists: StateFlow<List<Playlist>> = playlistRepository.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** One-off messages for the screen to show, e.g. when an image can't be used. */
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun create(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { playlistRepository.create(name) }
    }

    fun delete(playlistId: Long) {
        viewModelScope.launch { playlistRepository.delete(playlistId) }
    }

    fun addSongs(playlistId: Long, songIds: List<Long>) {
        viewModelScope.launch { songIds.forEach { playlistRepository.addSong(playlistId, it) } }
    }

    /** Creates a playlist named [name] holding [songIds]. */
    fun createWithSongs(name: String, songIds: List<Long>) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = playlistRepository.create(name)
            songIds.forEach { playlistRepository.addSong(id, it) }
        }
    }

    fun rename(playlistId: Long, name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { playlistRepository.rename(playlistId, name.trim()) }
    }

    fun setPattern(playlistId: Long, seed: Int) {
        viewModelScope.launch { playlistRepository.setCover(playlistId, null, seed) }
    }

    fun useCollage(playlistId: Long) {
        viewModelScope.launch { playlistRepository.setCover(playlistId, null, null) }
    }

    /** Copies the picked image into app storage and uses it as the cover. */
    fun setImage(playlistId: Long, sourceUri: String) {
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
}
