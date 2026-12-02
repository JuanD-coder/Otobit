package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.PlayerBackground
import com.juandev.otobit.domain.player.PlaybackState
import com.juandev.otobit.domain.player.RepeatMode
import com.juandev.otobit.presentation.screens.allsongs.AllSongsViewModel
import com.juandev.otobit.presentation.screens.allsongs.ScreenLoadState
import com.juandev.otobit.presentation.screens.allsongs.UIEventsListSongs
import com.juandev.otobit.presentation.screens.player.PlayerViewModel
import com.juandev.otobit.presentation.screens.player.UIEventsPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun allSongs_refreshesLibrary_andIsReadyWithStoredSongs() = runTest(UnconfinedTestDispatcher()) {
        val repo = FakeSongRepository(mediaStore = listOf(song(1), song(2)))
        val vm = AllSongsViewModel(FakeMusicPlayer(), repo, FakeAppSettingsRepository(), UnconfinedTestDispatcher())
        backgroundScope.launch { vm.uiState.collect {} }

        assertEquals(1, repo.refreshCalls)
        assertEquals(ScreenLoadState.Ready, vm.uiState.value.loadState)
        assertEquals(listOf(1L, 2L), vm.uiState.value.songsList.map { it.id })
    }

    @Test
    fun allSongs_emptyLibrary_isError() = runTest(UnconfinedTestDispatcher()) {
        val vm = AllSongsViewModel(FakeMusicPlayer(), FakeSongRepository(), FakeAppSettingsRepository(), UnconfinedTestDispatcher())
        backgroundScope.launch { vm.uiState.collect {} }

        assertEquals(ScreenLoadState.Error("No songs found"), vm.uiState.value.loadState)
    }

    @Test
    fun allSongs_refreshFailure_isError_andKeepsCachedSongs() = runTest(UnconfinedTestDispatcher()) {
        val repo = FakeSongRepository(refreshError = SecurityException("no permission"))
        repo.stored.value = listOf(song(7))
        val vm = AllSongsViewModel(FakeMusicPlayer(), repo, FakeAppSettingsRepository(), UnconfinedTestDispatcher())
        backgroundScope.launch { vm.uiState.collect {} }

        assertEquals(ScreenLoadState.Error("Failed to load songs: no permission"), vm.uiState.value.loadState)
        assertEquals(listOf(7L), vm.uiState.value.songsList.map { it.id })
    }

    @Test
    fun allSongs_songSelected_playsWholeLibraryFromThatSong_keepingShuffleMode_andMarksCurrent() = runTest(UnconfinedTestDispatcher()) {
        val player = FakeMusicPlayer()
        val vm = AllSongsViewModel(player, FakeSongRepository(mediaStore = listOf(song(1), song(2), song(3))), FakeAppSettingsRepository(), UnconfinedTestDispatcher())
        backgroundScope.launch { vm.uiState.collect {} }
        player.state.value = PlaybackState(currentSongId = 2)

        vm.onUIEvents(UIEventsListSongs.SongSelected(2))

        assertEquals(listOf("playSongs([1, 2, 3], 2, null)"), player.commands)
        assertEquals(2L, vm.uiState.value.currentSongId)
        assertEquals(false, vm.uiState.value.isPlaying)
        player.state.value = PlaybackState(currentSongId = 2, isPlaying = true)
        assertEquals(true, vm.uiState.value.isPlaying)
    }

    @Test
    fun allSongs_shuffleAll_playsWholeLibraryWithShuffleOn() = runTest(UnconfinedTestDispatcher()) {
        val player = FakeMusicPlayer()
        val vm = AllSongsViewModel(player, FakeSongRepository(mediaStore = listOf(song(1), song(2), song(3))), FakeAppSettingsRepository(), UnconfinedTestDispatcher())
        backgroundScope.launch { vm.uiState.collect {} }

        vm.onUIEvents(UIEventsListSongs.ShuffleAll)

        assertEquals(1, player.commands.size)
        assertTrue(player.commands.single(), Regex("""playSongs\(\[1, 2, 3], [123], true\)""").matches(player.commands.single()))
    }

    @Test
    fun player_showsCurrentSongAndProgress_fromPlaybackState() = runTest(UnconfinedTestDispatcher()) {
        val player = FakeMusicPlayer()
        val repo = FakeSongRepository(mediaStore = listOf(song(1, "one"), song(2, "two")))
        repo.refreshLibrary()
        val vm = PlayerViewModel(player, repo, FakeListeningRepository(), FakeAppSettingsRepository())
        backgroundScope.launch { vm.uiStatePlayer.collect {} }

        player.state.value = PlaybackState(currentSongId = 2, isPlaying = true, durationMs = 200_000, repeatMode = RepeatMode.ONE)
        player.positionMs.value = 50_000

        val ui = vm.uiStatePlayer.value
        assertEquals("two", ui.currentSelectedSong.title)
        assertEquals(25f, ui.progress, 0.001f)
        assertEquals("00:50", ui.progressString)
        assertEquals("03:20", ui.durationString)
        assertEquals(true, ui.isPlaying)
        assertEquals(RepeatMode.ONE, ui.repeatMode)
    }

    @Test
    fun player_forwardsModeQueueAndSleepTimerCommands_andShowsBackgroundSetting() = runTest(UnconfinedTestDispatcher()) {
        val player = FakeMusicPlayer()
        val settings = FakeAppSettingsRepository()
        val vm = PlayerViewModel(player, FakeSongRepository(), FakeListeningRepository(), settings)
        backgroundScope.launch { vm.uiStatePlayer.collect {} }
        settings.updateThemeSettings { it.copy(playerBackground = PlayerBackground.BLUR) }

        vm.onUIEvents(UIEventsPlayer.ToggleShuffle)
        vm.onUIEvents(UIEventsPlayer.CycleRepeatMode)
        vm.onUIEvents(UIEventsPlayer.PlayQueueItem(3))
        vm.onUIEvents(UIEventsPlayer.RemoveQueueItem(4))
        vm.onUIEvents(UIEventsPlayer.SetSleepTimer(30))
        vm.onUIEvents(UIEventsPlayer.SetSleepTimer(null))

        assertEquals(
            listOf("toggleShuffle", "cycleRepeatMode", "playQueueItem(3)", "removeQueueItem(4)", "setSleepTimer(30)", "setSleepTimer(null)"),
            player.commands,
        )
        assertEquals(PlayerBackground.BLUR, vm.uiStatePlayer.value.background)
    }

    @Test
    fun player_toggleFavorite_flipsIsFavoriteOfTheCurrentSong() = runTest(UnconfinedTestDispatcher()) {
        val player = FakeMusicPlayer()
        val repo = FakeSongRepository(mediaStore = listOf(song(1), song(2))).also { it.refreshLibrary() }
        val listening = FakeListeningRepository()
        val vm = PlayerViewModel(player, repo, listening, FakeAppSettingsRepository())
        backgroundScope.launch { vm.uiStatePlayer.collect {} }
        player.state.value = PlaybackState(currentSongId = 2)
        assertEquals(false, vm.uiStatePlayer.value.isFavorite)

        vm.onUIEvents(UIEventsPlayer.ToggleFavorite)
        assertEquals(setOf(2L), listening.favoriteIds.value)
        assertEquals(true, vm.uiStatePlayer.value.isFavorite)

        player.state.value = PlaybackState(currentSongId = 1)
        assertEquals(false, vm.uiStatePlayer.value.isFavorite)

        player.state.value = PlaybackState(currentSongId = 2)
        vm.onUIEvents(UIEventsPlayer.ToggleFavorite)
        assertEquals(emptySet<Long>(), listening.favoriteIds.value)
    }
}
