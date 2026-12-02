package com.juandev.otobit.presentation.screens.ranking

import kotlinx.coroutines.flow.combine
import androidx.lifecycle.SavedStateHandle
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
import java.time.YearMonth
import javax.inject.Inject

/** The ranking of one month, switchable back in time but never past the current month. */
@HiltViewModel
class RankingViewModel(
    listeningRepository: ListeningRepository,
    private val player: MusicPlayer,
    private val savedState: SavedStateHandle,
    private val currentMonth: () -> YearMonth,
) : ViewModel() {

    @Inject
    constructor(listeningRepository: ListeningRepository, player: MusicPlayer, savedState: SavedStateHandle) :
        this(listeningRepository, player, savedState, { YearMonth.now() })

    private val _month = MutableStateFlow(savedState.get<String>(MONTH)?.let(YearMonth::parse) ?: currentMonth())
    val month: StateFlow<YearMonth> = _month

    val canGoNext: StateFlow<Boolean> = _month.map { it < currentMonth() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    @OptIn(ExperimentalCoroutinesApi::class)
    val entries: StateFlow<List<RankedSong>> = _month.flatMapLatest { listeningRepository.observeMonthlyTop(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Time listened in the shown month. */
    val listenedMs: StateFlow<Long> = combine(_month, listeningRepository.observeListening()) { month, days ->
        days.filterKeys { YearMonth.from(it) == month }.values.sum()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun previousMonth() = select(_month.value.minusMonths(1))

    fun nextMonth() { if (_month.value < currentMonth()) select(_month.value.plusMonths(1)) }

    private fun select(month: YearMonth) {
        _month.value = month
        savedState[MONTH] = month.toString() // survives the process being killed in the background
    }

    fun playFrom(songId: Long) = player.playSongs(entries.value.map { it.song }, songId)

    fun shuffle() {
        val songs = entries.value.map { it.song }
        songs.randomOrNull()?.let { player.playSongs(songs, it.id, shuffle = true) }
    }

    private companion object {
        const val MONTH = "month"
    }
}
