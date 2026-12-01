package com.juandev.otobit.core.names

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.repository.PlaylistRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/** Root-level owner of the romaji work: loads the file cache, then fills in the library's names whenever it changes. */
@HiltViewModel
class NameReadingsViewModel @Inject constructor(
    private val readings: NameReadings,
    songs: SongRepository,
    playlists: PlaylistRepository,
) : ViewModel() {
    val romaji = readings.romaji

    init {
        viewModelScope.launch {
            readings.load()
            combine(songs.observeSongs(), playlists.observePlaylists()) { s, p ->
                s.flatMap { listOf(it.title, it.artist, it.album) } + p.map { it.name }
            }.debounce(500).collect { readings.ensure(it) }
        }
    }
}
