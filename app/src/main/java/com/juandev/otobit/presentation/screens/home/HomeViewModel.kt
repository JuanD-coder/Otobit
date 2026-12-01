package com.juandev.otobit.presentation.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.model.UserProfile
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalTime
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
    hourOfDay: () -> Int,
) : ViewModel() {

    @Inject
    constructor(songRepository: SongRepository, listeningRepository: ListeningRepository, player: MusicPlayer, settingsRepository: AppSettingsRepository) :
        this(songRepository, listeningRepository, player, settingsRepository, { LocalTime.now().hour })

    private val timeOfDay = TimeOfDay.of(hourOfDay())
    val greeting: String = timeOfDay.greeting
    val mixTitle: String = timeOfDay.mixTitle

    private fun <T> kotlinx.coroutines.flow.Flow<T>.eagerly(initial: T) = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val profile: StateFlow<UserProfile> = settingsRepository.getProfile().eagerly(UserProfile())

    val albums: StateFlow<List<Album>> = songRepository.observeAlbums().eagerly(emptyList())
    val librarySongs: StateFlow<List<SongData>> = songRepository.observeSongs().eagerly(emptyList())
    val recentlyPlayed: StateFlow<List<SongData>> = listeningRepository.observeRecentlyPlayed(SECTION_LIMIT).eagerly(emptyList())
    val recentlyAdded: StateFlow<List<SongData>> = listeningRepository.observeRecentlyAdded(SECTION_LIMIT).eagerly(emptyList())
    val forgotten: StateFlow<List<SongData>> = listeningRepository.observeForgotten(SECTION_LIMIT).eagerly(emptyList())
    private val mostPlayed = listeningRepository.observeMostPlayed(SECTION_LIMIT).eagerly(emptyList())

    /** The hour-mix: most played plus recently added, deduplicated and shuffle-played. */
    fun playMix() = shufflePlay((mostPlayed.value + recentlyAdded.value).distinctBy { it.id })

    fun playFrom(songs: List<SongData>, songId: Long) = player.playSongs(songs, songId)

    fun shuffleAll() = shufflePlay(librarySongs.value)

    private fun shufflePlay(songs: List<SongData>) {
        songs.randomOrNull()?.let { player.playSongs(songs, it.id, shuffle = true) }
    }

    private companion object {
        const val SECTION_LIMIT = 20
    }
}
