package com.juandev.otobit.presentation.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.names.NameReadings
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.SongRepository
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
    private val player: MusicPlayer,
    names: NameReadings,
) : ViewModel() {
    val query = MutableStateFlow("")

    val results: StateFlow<SearchResults> = combine(
        query, songRepository.observeSongs(), songRepository.observeAlbums(), songRepository.observeArtists(), names.romaji,
    ) { q, songs, albums, artists, romaji -> searchLibrary(q, songs, albums, artists, romaji::get) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults())

    /** Plays [songId] inside the current results. */
    fun play(songId: Long) = player.playSongs(results.value.songs, songId)

    fun playOnly(selected: List<SongData>) {
        selected.firstOrNull()?.let { player.playSongs(selected, it.id) }
    }
}
