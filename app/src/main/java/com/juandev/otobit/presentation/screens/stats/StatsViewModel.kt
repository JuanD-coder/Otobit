package com.juandev.otobit.presentation.screens.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.ListeningStats
import com.juandev.otobit.domain.model.StatsRange
import com.juandev.otobit.domain.model.artistKey
import com.juandev.otobit.domain.model.buildStats
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.ArtistImageSource
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class StatsViewModel(
    listening: ListeningRepository,
    songs: SongRepository,
    images: ArtistImageSource,
    private val player: MusicPlayer,
    private val savedState: SavedStateHandle,
    today: () -> LocalDate,
    zone: () -> ZoneId,
    work: CoroutineDispatcher,
) : ViewModel() {

    @Inject
    constructor(listening: ListeningRepository, songs: SongRepository, images: ArtistImageSource, player: MusicPlayer, savedState: SavedStateHandle) :
        this(listening, songs, images, player, savedState, LocalDate::now, ZoneId::systemDefault, Dispatchers.Default)

    private val _range = MutableStateFlow(savedState.get<String>(RANGE)?.let(StatsRange::valueOf) ?: StatsRange.WEEK)
    val range: StateFlow<StatsRange> = _range

    /** Null until it was read. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val stats: StateFlow<ListeningStats?> = _range.flatMapLatest { range ->
        combine(listening.observeLog(range.start(today())), listening.observeListening(), songs.observeSongs(), images.observeImages()) { log, days, library, photos ->
            val stats = buildStats(range, log, days, library, today(), zone())
            stats.copy(topArtists = stats.topArtists.map { it.copy(artworkUri = photos[artistKey(it.name)] ?: it.artworkUri) })
        }
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun show(range: StatsRange) {
        _range.value = range
        savedState[RANGE] = range.name
    }

    fun play(songId: Long) { stats.value?.let { player.playSongs(it.topSongs.map { top -> top.song }, songId) } }

    private companion object { const val RANGE = "range" }
}
