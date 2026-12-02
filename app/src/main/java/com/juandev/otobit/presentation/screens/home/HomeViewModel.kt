package com.juandev.otobit.presentation.screens.home

import java.time.LocalDate
import com.juandev.otobit.domain.model.summarizeListening
import com.juandev.otobit.domain.model.ListeningSummary
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.RankedSong
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.UserProfile
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalTime
import java.time.YearMonth
import javax.inject.Inject

enum class TimeOfDay(val greeting: String, val mixTitle: String) {
    MORNING("Good morning", "Morning mix"),
    AFTERNOON("Good afternoon", "Afternoon mix"),
    EVENING("Good evening", "Evening mix"),
    NIGHT("Good night", "Night mix");

    companion object {
        fun of(hour: Int): TimeOfDay = when (hour) {
            in 5..11 -> MORNING
            in 12..17 -> AFTERNOON
            in 18..21 -> EVENING
            else -> NIGHT
        }
    }
}

@HiltViewModel
class HomeViewModel(
    songRepository: SongRepository,
    listeningRepository: ListeningRepository,
    private val player: MusicPlayer,
    settingsRepository: AppSettingsRepository,
    currentMonth: () -> YearMonth = { YearMonth.now() },
    hourOfDay: () -> Int,
) : ViewModel() {

    @Inject
    constructor(songRepository: SongRepository, listeningRepository: ListeningRepository, player: MusicPlayer, settingsRepository: AppSettingsRepository) :
        this(songRepository, listeningRepository, player, settingsRepository, { YearMonth.now() }, { LocalTime.now().hour })

    private val timeOfDay = TimeOfDay.of(hourOfDay())
    val greeting: String = timeOfDay.greeting

    private fun <T> kotlinx.coroutines.flow.Flow<T>.eagerly(initial: T) = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val profile: StateFlow<UserProfile> = settingsRepository.getProfile().eagerly(UserProfile())

    val albums: StateFlow<List<Album>> = songRepository.observeAlbums().eagerly(emptyList())
    val librarySongs: StateFlow<List<SongData>> = songRepository.observeSongs().eagerly(emptyList())
    val recentlyPlayed: StateFlow<List<SongData>> = listeningRepository.observeRecentlyPlayed(SECTION_LIMIT).eagerly(emptyList())
    val recentlyAdded: StateFlow<List<SongData>> = listeningRepository.observeRecentlyAdded(SECTION_LIMIT).eagerly(emptyList())
    val forgotten: StateFlow<List<SongData>> = listeningRepository.observeForgotten(SECTION_LIMIT).eagerly(emptyList())
    /** The month's top 5 for the Home section. Reads the month again each time the screen comes back after 5 s away. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val monthlyTop: StateFlow<List<RankedSong>> = flow { emit(currentMonth()) }
        .flatMapLatest { listeningRepository.observeMonthlyTop(it) }
        .map { it.take(TOP_LIMIT) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val mostPlayed = listeningRepository.observeMostPlayed(SECTION_LIMIT).eagerly(emptyList())

    private val refreshes = MutableStateFlow(0)
    /** Another one every part of the day, and every time it is refreshed. */
    private val seed = LocalDate.now().toEpochDay() * TimeOfDay.entries.size + timeOfDay.ordinal

    /** The mix of the hour, from the whole library with what the user plays and adds up front, and the forgotten songs. */
    val mixes: StateFlow<List<HomeMix>> = combine(mostPlayed, recentlyAdded, forgotten, librarySongs, refreshes) { most, added, old, all, n ->
        val now = seed + n * REFRESH_STEP
        listOf(
            HomeMix(timeOfDay.mixTitle, "FOR THIS HOUR", suggestMix(listOf(most, added, old, all), now)),
            HomeMix("Rediscover", "FROM YOUR PAST", suggestMix(listOf(old), now)),
        ).filter { it.songs.isNotEmpty() }
    }.eagerly(emptyList())

    fun refreshMixes() { refreshes.value++ }

    /** Summed up again each time the screen comes back, so "today" follows the day. */
    val listening: StateFlow<ListeningSummary> = listeningRepository.observeListening()
        .map { summarizeListening(it, LocalDate.now()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), summarizeListening(emptyMap(), LocalDate.now()))

    fun playFrom(songs: List<SongData>, songId: Long) = player.playSongs(songs, songId)

    fun shuffleAll() = shufflePlay(librarySongs.value)

    private fun shufflePlay(songs: List<SongData>) {
        songs.randomOrNull()?.let { player.playSongs(songs, it.id, shuffle = true) }
    }

    private companion object {
        const val SECTION_LIMIT = 20
        const val TOP_LIMIT = 5
        const val REFRESH_STEP = 1_000_000L
    }
}
