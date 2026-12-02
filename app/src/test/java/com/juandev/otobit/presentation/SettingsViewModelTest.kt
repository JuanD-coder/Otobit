package com.juandev.otobit.presentation

import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.domain.player.PlaybackState
import kotlinx.coroutines.launch
import com.juandev.otobit.domain.model.ThemeMode
import com.juandev.otobit.presentation.screens.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val repo = FakeAppSettingsRepository()
    private val spotify = FakeSpotifyCredentials()
    private val recognizer = FakeAudioRecognizer()
    private val player = FakeMusicPlayer()
    private fun vm() = SettingsViewModel(repo, spotify, recognizer, player)

    @Test fun thePreviewShowsThePlayingSong() = runTest(UnconfinedTestDispatcher()) {
        val vm = vm()
        backgroundScope.launch { vm.nowPlaying.collect {} }
        assertEquals(null, vm.nowPlaying.value)
        player.state.value = PlaybackState(queue = listOf(QueueItem(0, 1, "a", "", null), QueueItem(1, 2, "b", "", null)), currentIndex = 1)
        assertEquals("b", vm.nowPlaying.value?.title)
    }

    @Test fun profileUpdates_reachTheRepository() {
        val vm = vm()
        vm.setName(" Juan ")
        vm.setAvatar("content://pick/1")
        assertEquals("Juan", repo.profile.value.name)
        assertEquals("/profile/avatar.jpg", repo.profile.value.avatarPath)
        vm.removeAvatar()
        assertEquals(null, repo.profile.value.avatarPath)
    }

    @Test fun failedAvatar_reportsAMessage() = runTest {
        repo.failAvatar = true
        val vm = vm()
        vm.setAvatar("content://pick/1")
        assertEquals("Couldn't use that image", vm.messages.first())
        assertEquals(null, repo.profile.value.avatarPath)
    }

    @Test fun themeAndReadingMode_stillUpdate() {
        val vm = vm()
        vm.update { it.copy(themeMode = ThemeMode.BLACK) }
        vm.setReadingMode(com.juandev.otobit.domain.model.ReadingMode.KATAKANA)
        assertEquals(ThemeMode.BLACK, repo.theme.value.themeMode)
        assertEquals(com.juandev.otobit.domain.model.ReadingMode.KATAKANA, repo.readingMode.value)
    }

    @Test fun lyricsAnimation_defaultsToFocus_andIsSaved() {
        val vm = vm()
        assertEquals(com.juandev.otobit.domain.model.LyricsAnimation.FOCUS, repo.lyricsAnimation.value)
        vm.setLyricsAnimation(com.juandev.otobit.domain.model.LyricsAnimation.KARAOKE)
        assertEquals(com.juandev.otobit.domain.model.LyricsAnimation.KARAOKE, repo.lyricsAnimation.value)
    }

    @Test fun spotifyConnect_trimsAndStoresOnlyWhenGranted() = runTest {
        val vm = vm()
        spotify.result = com.juandev.otobit.domain.repository.SpotifyConnectResult.INVALID
        vm.connectSpotify(" fake-id ", " fake-secret ")
        assertEquals(SettingsViewModel.SpotifyAttempt.INVALID, vm.spotifyAttempt.value)
        assertEquals(null, spotify.stored.value)
        assertEquals("fake-id", spotify.connectCalls.single().clientId)
        spotify.result = com.juandev.otobit.domain.repository.SpotifyConnectResult.CONNECTED
        vm.connectSpotify("fake-id", "fake-secret")
        assertEquals(SettingsViewModel.SpotifyAttempt.IDLE, vm.spotifyAttempt.value)
        assertEquals("fake-secret", spotify.stored.value!!.clientSecret)
        vm.disconnectSpotify()
        assertEquals(null, spotify.stored.value)
    }

    @Test fun spotifyConnect_storeFailureIsShownInTheSheet() = runTest {
        val vm = vm()
        spotify.result = com.juandev.otobit.domain.repository.SpotifyConnectResult.STORE_FAILED
        vm.connectSpotify("fake-id", "fake-secret")
        assertEquals(SettingsViewModel.SpotifyAttempt.STORE_FAILED, vm.spotifyAttempt.value)
        assertEquals(null, spotify.stored.value)
    }

    @Test fun spotifyStatus_followsTheRepository() = runTest {
        val vm = vm()
        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch { vm.spotifyStatus.collect { } }
        assertEquals(com.juandev.otobit.domain.repository.SpotifyStatus.NOT_CONNECTED, vm.spotifyStatus.value)
        spotify.stored.value = com.juandev.otobit.domain.repository.SpotifyCredentials("a", "b")
        spotify.invalid.value = true
        assertEquals(com.juandev.otobit.domain.repository.SpotifyStatus.NEEDS_RECONNECT, vm.spotifyStatus.value)
        job.cancel()
    }

    @Test fun audioKeyIsSetChangedAndRemovedThroughTheRecognizer() = runTest {
        val vm = vm()
        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined).launch { vm.audioKeySet.collect { } }
        assertEquals(false, vm.audioKeySet.value)
        vm.setAudioKey("  abc123  ")
        assertEquals(true, vm.audioKeySet.value)
        vm.setAudioKey(null)
        assertEquals(false, vm.audioKeySet.value)
        job.cancel()
    }
}
