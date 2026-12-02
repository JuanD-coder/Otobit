package com.juandev.otobit.presentation

import com.juandev.otobit.core.lyrics.JapaneseReadings
import com.juandev.otobit.domain.model.LyricLine
import com.juandev.otobit.domain.model.Lyrics
import com.juandev.otobit.domain.model.LyricsAnimation
import com.juandev.otobit.domain.model.LyricsCandidate
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.PlaybackState
import com.juandev.otobit.domain.repository.LyricsRepository
import com.juandev.otobit.presentation.screens.player.LyricsStatus
import com.juandev.otobit.presentation.screens.player.LyricsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsViewModelTest {

    private val lines = listOf(LyricLine(1_000, "いち"), LyricLine(5_000, "に"), LyricLine(9_000, "さん"))

    private class FakeLyrics(var result: () -> Lyrics?) : LyricsRepository {
        val offsets = mutableListOf<Pair<Long, Long>>()
        override suspend fun lyricsFor(song: SongData) = result()
        override suspend fun search(title: String, artist: String, durationMs: Long?) = emptyList<LyricsCandidate>()
        override suspend fun choose(songId: Long, candidate: LyricsCandidate) = error("unused")
        override suspend fun setOffset(songId: Long, offsetMs: Long) { offsets += songId to offsetMs }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun setup(lyrics: FakeLyrics, settings: FakeAppSettingsRepository = FakeAppSettingsRepository()): Pair<FakeMusicPlayer, LyricsViewModel> {
        val player = FakeMusicPlayer()
        val songs = FakeSongRepository(mediaStore = listOf(song(1))).also { it.refreshLibrary() }
        val vm = LyricsViewModel(player, songs, lyrics, settings, JapaneseReadings())
        vm.setVisible(true)
        player.state.value = PlaybackState(currentSongId = 1)
        return player to vm
    }

    @Test
    fun activeLine_followsPositionPlusOffset_andOffsetIsSavedAndUsedWhenSeeking() = runTest(UnconfinedTestDispatcher()) {
        val repo = FakeLyrics { Lyrics(1, lines, null, "LRCLIB") }
        val (player, vm) = setup(repo)
        backgroundScope.launch { vm.uiState.collect {} }
        // Kana lines make the readings run on Dispatchers.Default; their late arrival would be processed on that
        // thread, so a position set meanwhile might not be in uiState yet when read: wait for the state instead of reading it right away.
        vm.uiState.first { it.isJapanese }

        player.positionMs.value = 4_800
        assertEquals(0, vm.uiState.first { it.activeIndex == 0 }.activeIndex)

        vm.adjustOffset(500)
        assertEquals(1, vm.uiState.first { it.activeIndex == 1 }.activeIndex) // 4_800 + 500 reaches line 2
        assertEquals(listOf(1L to 500L), repo.offsets)

        vm.seekToLine(lines[2])
        assertEquals("seekTo(8500)", player.commands.last())
    }

    @Test
    fun uiState_exposesTheAnimation_andThePositionOnlyForKaraoke() = runTest(UnconfinedTestDispatcher()) {
        val settings = FakeAppSettingsRepository()
        val (player, vm) = setup(FakeLyrics { Lyrics(1, lines, null, "LRCLIB") }, settings)
        backgroundScope.launch { vm.uiState.collect {} }
        vm.uiState.first { it.isJapanese }
        player.positionMs.value = 2_000
        assertEquals(LyricsAnimation.FOCUS, vm.uiState.value.animation)
        assertEquals(0L, vm.uiState.value.positionMs)

        settings.lyricsAnimation.value = LyricsAnimation.KARAOKE
        vm.uiState.first { it.animation == LyricsAnimation.KARAOKE }
        assertEquals(2_000L, vm.uiState.value.positionMs)
    }

    @Test
    fun lateResultOfThePreviousSong_doesNotReplaceTheNewSongsState() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Lyrics?>()
        var songOneCalls = 0
        val repo = object : LyricsRepository {
            override suspend fun lyricsFor(song: SongData): Lyrics? =
                if (song.id == 1L && ++songOneCalls > 1) gate.await() else null
            override suspend fun search(title: String, artist: String, durationMs: Long?) = emptyList<LyricsCandidate>()
            override suspend fun choose(songId: Long, candidate: LyricsCandidate) = error("unused")
            override suspend fun setOffset(songId: Long, offsetMs: Long) = Unit
        }
        val player = FakeMusicPlayer()
        val songs = FakeSongRepository(mediaStore = listOf(song(1), song(2))).also { it.refreshLibrary() }
        val vm = LyricsViewModel(player, songs, repo, FakeAppSettingsRepository(), JapaneseReadings())
        vm.setVisible(true)
        backgroundScope.launch { vm.uiState.collect {} }
        player.state.value = PlaybackState(currentSongId = 1)

        vm.retry() // slow lookup for song 1
        player.state.value = PlaybackState(currentSongId = 2)
        gate.complete(Lyrics(1, lines, null, "LRCLIB"))

        assertEquals(LyricsStatus.NotFound, vm.uiState.value.status)
    }

    @Test
    fun searchFailure_isReported_andLateSearchResultsOfThePreviousSongAreDropped() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<List<LyricsCandidate>>()
        var fail = true
        val repo = object : LyricsRepository {
            override suspend fun lyricsFor(song: SongData): Lyrics? = null
            override suspend fun search(title: String, artist: String, durationMs: Long?): List<LyricsCandidate> = if (fail) throw IOException("offline") else gate.await()
            override suspend fun choose(songId: Long, candidate: LyricsCandidate) = error("unused")
            override suspend fun setOffset(songId: Long, offsetMs: Long) = Unit
        }
        val player = FakeMusicPlayer()
        val songs = FakeSongRepository(mediaStore = listOf(song(1), song(2))).also { it.refreshLibrary() }
        val vm = LyricsViewModel(player, songs, repo, FakeAppSettingsRepository(), JapaneseReadings())
        vm.setVisible(true)
        backgroundScope.launch { vm.uiState.collect {} }
        player.state.value = PlaybackState(currentSongId = 1)

        vm.search("x", "")
        assertEquals(true, vm.uiState.value.searchFailed)
        assertEquals(false, vm.uiState.value.searching)

        fail = false
        vm.search("y", "") // slow search for song 1
        assertEquals(true, vm.uiState.value.searching)
        player.state.value = PlaybackState(currentSongId = 2)
        gate.complete(listOf(LyricsCandidate(9, "t", "a", "al", 1.0, "[00:01.00] x", null, false)))
        assertEquals(null, vm.uiState.value.candidates)
    }

    @Test
    fun missingLyrics_isNotFound_andOfflineIsReported() = runTest(UnconfinedTestDispatcher()) {
        val repo = FakeLyrics { null }
        val (_, vm) = setup(repo)
        backgroundScope.launch { vm.uiState.collect {} }
        assertEquals(LyricsStatus.NotFound, vm.uiState.value.status)

        repo.result = { throw IOException("offline") }
        vm.retry()
        assertEquals(LyricsStatus.Offline, vm.uiState.value.status)
    }

    @Test
    fun noLookupWhileHidden_oneWhenShown_andOnSongChangeOnlyWhileVisible() = runTest(UnconfinedTestDispatcher()) {
        var lookups = 0
        val repo = FakeLyrics { lookups++; null }
        val player = FakeMusicPlayer()
        // setup() made it visible and looked up song 1; start over hidden with a fresh VM.
        lookups = 0
        val songs = FakeSongRepository(mediaStore = listOf(song(1), song(2))).also { it.refreshLibrary() }
        val hidden = LyricsViewModel(player, songs, repo, FakeAppSettingsRepository(), JapaneseReadings())
        backgroundScope.launch { hidden.uiState.collect {} }

        player.state.value = PlaybackState(currentSongId = 1)
        player.state.value = PlaybackState(currentSongId = 2)
        assertEquals(0, lookups)

        hidden.setVisible(true)
        assertEquals(1, lookups) // only the current song
        assertEquals(LyricsStatus.NotFound, hidden.uiState.value.status)

        player.state.value = PlaybackState(currentSongId = 1)
        assertEquals(2, lookups)

        hidden.setVisible(false)
        player.state.value = PlaybackState(currentSongId = 2)
        assertEquals(2, lookups)
    }
}
