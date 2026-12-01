package com.juandev.otobit.presentation.screens.ranking

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.RankedSong
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.ListeningRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.YearMonth
import javax.inject.Inject

/** The ranking of one month, switchable back in time but never past the current month. */
@HiltViewModel
class RankingViewModel(
    listeningRepository: ListeningRepository,
    private val player: MusicPlayer,
    private val currentMonth: () -> YearMonth,
) : ViewModel() {

    @Inject
    constructor(listeningRepository: ListeningRepository, player: MusicPlayer) :
        this(listeningRepository, player, { YearMonth.now() })

    private val _month = MutableStateFlow(currentMonth())
    val month: StateFlow<YearMonth> = _month

    val canGoNext: StateFlow<Boolean> = _month.map { it < currentMonth() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val entries: StateFlow<List<RankedSong>> = _month.flatMapLatest { listeningRepository.observeMonthlyTop(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun previousMonth() = _month.update { it.minusMonths(1) }

    fun nextMonth() = _month.update { if (it < currentMonth()) it.plusMonths(1) else it }

    fun playFrom(songId: Long) = player.playSongs(entries.value.map { it.song }, songId)

    fun shuffle() {
        val songs = entries.value.map { it.song }
        songs.randomOrNull()?.let { player.playSongs(songs, it.id, shuffle = true) }
    }
}
