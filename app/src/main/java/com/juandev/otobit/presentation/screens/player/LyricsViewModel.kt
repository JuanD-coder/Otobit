package com.juandev.otobit.presentation.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.lyrics.activeLineIndex
import com.juandev.otobit.domain.model.LyricLine
import com.juandev.otobit.domain.model.Lyrics
import com.juandev.otobit.domain.model.LyricsCandidate
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.LyricsRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

sealed interface LyricsStatus {
    data object Idle : LyricsStatus
    data object Loading : LyricsStatus
    data object NotFound : LyricsStatus
    data object Offline : LyricsStatus
    data class Ready(val lyrics: Lyrics) : LyricsStatus
}

data class LyricsUiState(
    val status: LyricsStatus = LyricsStatus.Idle,
    /** Index of the synced line being sung, -1 before the first one or without synced lyrics. */
    val activeIndex: Int = -1,
    /** Manual search results; null while no search is open. */
    val candidates: List<LyricsCandidate>? = null,
    val searchQuery: String = "",
)

/** Lyrics of the playing song, scoped to the player screen. */
@HiltViewModel
class LyricsViewModel @Inject constructor(
    private val player: MusicPlayer,
    private val songRepository: SongRepository,
    private val lyricsRepository: LyricsRepository,
) : ViewModel() {

    private val status = MutableStateFlow<LyricsStatus>(LyricsStatus.Idle)
    private val candidates = MutableStateFlow<List<LyricsCandidate>?>(null)
    private var song: SongData? = null

    val uiState: StateFlow<LyricsUiState> = combine(status, player.positionMs, candidates) { status, position, candidates ->
        val ready = status as? LyricsStatus.Ready
        LyricsUiState(
            status = status,
            activeIndex = ready?.let { activeLineIndex(it.lyrics.synced, position + it.lyrics.offsetMs) } ?: -1,
            candidates = candidates,
            searchQuery = song?.let { "${it.artist} ${it.title}" }.orEmpty(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsUiState())

    init {
        viewModelScope.launch {
            player.state.map { it.currentSongId }.distinctUntilChanged().collectLatest { id ->
                song = id?.let { songRepository.getSongDataById(it) }
                candidates.value = null
                load()
            }
        }
    }

    fun retry() {
        viewModelScope.launch { load() }
    }

    fun seekToLine(line: LyricLine) {
        val offset = (status.value as? LyricsStatus.Ready)?.lyrics?.offsetMs ?: 0L
        player.seekTo((line.timeMs - offset).coerceAtLeast(0L))
    }

    fun adjustOffset(deltaMs: Long) {
        val ready = status.value as? LyricsStatus.Ready ?: return
        val updated = ready.lyrics.copy(offsetMs = ready.lyrics.offsetMs + deltaMs)
        status.value = LyricsStatus.Ready(updated)
        viewModelScope.launch { lyricsRepository.setOffset(updated.songId, updated.offsetMs) }
    }

    fun search(query: String) {
        if (query.isBlank()) return
        viewModelScope.launch {
            candidates.value = try {
                lyricsRepository.search(query)
            } catch (e: IOException) {
                emptyList()
            }
        }
    }

    fun closeSearch() {
        candidates.value = null
    }

    fun choose(candidate: LyricsCandidate) {
        val songId = song?.id ?: return
        viewModelScope.launch {
            status.value = LyricsStatus.Ready(lyricsRepository.choose(songId, candidate))
            candidates.value = null
        }
    }

    private suspend fun load() {
        val current = song ?: run { status.value = LyricsStatus.Idle; return }
        status.value = LyricsStatus.Loading
        status.value = try {
            lyricsRepository.lyricsFor(current)?.let(LyricsStatus::Ready) ?: LyricsStatus.NotFound
        } catch (e: IOException) {
            LyricsStatus.Offline
        }
    }
}
