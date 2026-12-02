package com.juandev.otobit.presentation.screens.player

import com.juandev.otobit.core.metadata.searchTitle
import com.juandev.otobit.core.metadata.queryFrom
import kotlinx.coroutines.Job
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.lyrics.JapaneseReadings
import com.juandev.otobit.core.lyrics.activeLineIndex
import com.juandev.otobit.domain.model.LyricLine
import com.juandev.otobit.domain.model.Lyrics
import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.LyricsCandidate
import com.juandev.otobit.domain.model.ReadingMode
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.AppSettingsRepository
import com.juandev.otobit.domain.repository.LyricsRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    /** The words a manual search starts with, and the length it compares with. */
    val searchTitle: String = "",
    val searchArtist: String = "",
    val durationMs: Long = 0L,
    /** Reading under each line (synced lines, or plain lines); empty when not Japanese or OFF. */
    val readings: List<String?> = emptyList(),
    val readingMode: ReadingMode = ReadingMode.ROMAJI,
    val isJapanese: Boolean = false,
    /** True when the last manual search could not reach LRCLIB (as opposed to finding nothing). */
    val searchFailed: Boolean = false,
    /** A manual search is on its way. */
    val searching: Boolean = false,
    val animation: LyricsAnimation = LyricsAnimation.FOCUS,
    /** Playback position plus the lyrics offset, for the karaoke fill; 0 in the other styles so they do not recompose on every tick. */
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
)

/** Lyrics of the playing song, scoped to the player screen. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LyricsViewModel @Inject constructor(
    private val player: MusicPlayer,
    private val songRepository: SongRepository,
    private val lyricsRepository: LyricsRepository,
    private val settingsRepository: AppSettingsRepository,
    private val japaneseReadings: JapaneseReadings,
) : ViewModel() {

    private val status = MutableStateFlow<LyricsStatus>(LyricsStatus.Idle)
    private val candidates = MutableStateFlow<List<LyricsCandidate>?>(null)
    private val searchFailed = MutableStateFlow(false)
    private val searching = MutableStateFlow(false)
    private var searchJob: Job? = null
    private var song: SongData? = null
    private val offsetWrites = Mutex()
    private val visible = MutableStateFlow(false)
    /** Song whose lookup finished; a hidden pane never looks anything up. */
    private var loadedFor: Long? = null

    private val readingMode = settingsRepository.getReadingMode()
        .stateIn(viewModelScope, SharingStarted.Eagerly, ReadingMode.ROMAJI)

    private val animation = settingsRepository.getLyricsAnimation()
        .stateIn(viewModelScope, SharingStarted.Eagerly, LyricsAnimation.FOCUS)

    private val playing = player.state.map { it.isPlaying }.distinctUntilChanged()

    /** Lines of the current lyrics; offset changes do not count as new lines. */
    private val lines = status
        .map { (it as? LyricsStatus.Ready)?.lyrics?.let(::linesOf).orEmpty() }
        .distinctUntilChanged()

    /** Readings tagged with the lines they belong to, so a stale result never sits under new lyrics. */
    private val readings: StateFlow<Readings> = combine(lines, readingMode) { lines, mode -> lines to mode }
        .mapLatest { (lines, mode) ->
            // Kuromoji loads its dictionary on first use: keep it off the main thread.
            withContext(Dispatchers.Default) {
                val japanese = japaneseReadings.isJapanese(lines)
                Readings(lines, japanese, if (japanese && mode != ReadingMode.OFF) lines.map { japaneseReadings.reading(it, mode) } else emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Readings(emptyList(), false, emptyList()))

    val uiState: StateFlow<LyricsUiState> = combine(
        combine(status, player.positionMs, playing, ::Triple), candidates, readings, combine(readingMode, animation, ::Pair), combine(searchFailed, searching, ::Pair)
    ) { (status, position, isPlaying), candidates, allReadings, (mode, animation), (failed, searching) ->
        val ready = status as? LyricsStatus.Ready
        val readings = allReadings.takeIf { ready != null && it.lines == linesOf(ready.lyrics) } ?: Readings(emptyList(), false, emptyList())
        LyricsUiState(
            status = status,
            activeIndex = ready?.let { activeLineIndex(it.lyrics.synced, position + it.lyrics.offsetMs) } ?: -1,
            candidates = candidates,
            searchTitle = song?.let { searchTitle(queryFrom(it.title, it.knownArtist).title) }.orEmpty(),
            searchArtist = song?.knownArtist.orEmpty(),
            durationMs = song?.duration?.toLong() ?: 0L,
            readings = readings.values,
            readingMode = mode,
            isJapanese = readings.japanese,
            searchFailed = failed,
            searching = searching,
            animation = animation,
            positionMs = if (animation == LyricsAnimation.KARAOKE) position + (ready?.lyrics?.offsetMs ?: 0L) else 0L,
            isPlaying = animation == LyricsAnimation.KARAOKE && isPlaying,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsUiState())

    init {
        viewModelScope.launch {
            combine(player.state.map { it.currentSongId }.distinctUntilChanged(), visible, ::Pair).collectLatest { (id, shown) ->
                if (song?.id != id) {
                    song = id?.let { songRepository.getSongDataById(it) }
                    candidates.value = null
                    searching.value = false
                    loadedFor = null
                    status.value = LyricsStatus.Idle
                }
                if (shown && loadedFor != id) {
                    load()
                    if (song?.id == id) loadedFor = id
                }
            }
        }
    }

    /** The lyrics lookup (and the Kuromoji dictionary behind the readings) runs only while the pane is shown. */
    fun setVisible(shown: Boolean) {
        visible.value = shown
    }

    /** Romaji -> hiragana -> katakana -> off -> romaji. */
    fun cycleReadingMode() {
        val next = ReadingMode.entries[(readingMode.value.ordinal + 1) % ReadingMode.entries.size]
        viewModelScope.launch { settingsRepository.setReadingMode(next) }
    }

    /** Focus -> karaoke -> plain -> focus. */
    fun cycleAnimation() {
        val next = LyricsAnimation.entries[(animation.value.ordinal + 1) % LyricsAnimation.entries.size]
        viewModelScope.launch { settingsRepository.setLyricsAnimation(next) }
    }

    fun retry() {
        if (!visible.value) return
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
        // Writes run in tap order (fair mutex) and survive the screen closing right after a tap.
        viewModelScope.launch(NonCancellable) {
            offsetWrites.withLock { lyricsRepository.setOffset(updated.songId, updated.offsetMs) }
        }
    }

    fun search(title: String, artist: String) {
        if (title.isBlank()) return
        val forSong = song?.id
        searchJob?.cancel()
        searchFailed.value = false
        searching.value = true
        searchJob = viewModelScope.launch {
            val results = try {
                lyricsRepository.search(title, artist, song?.duration?.toLong()?.takeIf { it > 0 })
            } catch (e: IOException) {
                null
            }
            if (song?.id == forSong) {
                searchFailed.value = results == null
                candidates.value = results.orEmpty()
                searching.value = false
            }
        }
    }

    fun closeSearch() {
        searchJob?.cancel()
        searching.value = false
        candidates.value = null
        searchFailed.value = false
    }

    fun choose(candidate: LyricsCandidate) {
        val songId = song?.id ?: return
        viewModelScope.launch {
            val chosen = lyricsRepository.choose(songId, candidate)
            if (song?.id == songId) {
                status.value = LyricsStatus.Ready(chosen)
                candidates.value = null
            }
        }
    }

    /** Looks up the current song's lyrics; a result arriving after the song changed is dropped. */
    private suspend fun load() {
        val current = song ?: run { status.value = LyricsStatus.Idle; return }
        status.value = LyricsStatus.Loading
        val result = try {
            lyricsRepository.lyricsFor(current)?.let(LyricsStatus::Ready) ?: LyricsStatus.NotFound
        } catch (e: IOException) {
            LyricsStatus.Offline
        }
        if (song?.id == current.id) status.value = result
    }
}

/** Lines a reading is shown for: synced lines, or the plain text split by line. */
fun linesOf(lyrics: Lyrics): List<String> =
    if (lyrics.isSynced) lyrics.synced.map { it.text } else lyrics.plain.orEmpty().lines()

private data class Readings(val lines: List<String>, val japanese: Boolean, val values: List<String?>)

