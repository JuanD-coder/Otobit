package com.juandev.otobit.presentation.screens.search

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.conflate
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.names.NameReadings
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.PlaylistRepository
import com.juandev.otobit.domain.repository.SongRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class SearchViewModel @Inject constructor(
    songRepository: SongRepository,
    playlistRepository: PlaylistRepository,
    private val player: MusicPlayer,
    names: NameReadings,
) : ViewModel() {
    val query = MutableStateFlow("")
    val filter = MutableStateFlow(SearchFilter.ALL)

    private val library = combine(
        songRepository.observeSongs(), songRepository.observeAlbums(), songRepository.observeArtists(), playlistRepository.observePlaylists(),
    ) { songs, albums, artists, playlists -> SearchResults(songs, albums, artists, playlists) }

    /** Only used by [results], one at a time. ponytail: grows with the names of the library, gone with the screen. */
    private val normalized = HashMap<String, String>()

    val results: StateFlow<SearchResults> = combine(query, library, names.romaji, ::Triple)
        .conflate() // typing faster than it searches skips what was already typed over
        .map { (q, all, romaji) ->
            searchLibrary(q, all.songs, all.albums, all.artists, all.playlists, romaji::get) { normalized.getOrPut(it) { normalizeForSearch(it) } }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults())

    /** Plays [songId] inside the current results. */
    fun play(songId: Long) = player.playSongs(results.value.songs, songId)

    fun playOnly(selected: List<SongData>) {
        selected.firstOrNull()?.let { player.playSongs(selected, it.id) }
    }
}
