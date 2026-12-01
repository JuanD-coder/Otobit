package com.juandev.otobit.presentation

import com.juandev.otobit.presentation.screens.playlist.PlaylistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistsViewModelTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun blankNames_createNothing() {
        val repo = FakePlaylistRepository()
        val vm = PlaylistsViewModel(repo)

        vm.create("   ")
        vm.createWithSong("", songId = 7)

        assertEquals(emptyMap<Long, Pair<String, List<Long>>>(), repo.playlists.value)
    }

    @Test
    fun createWithSong_createsThePlaylistHoldingTheSong_andAddSongAppends() {
        val repo = FakePlaylistRepository()
        val vm = PlaylistsViewModel(repo)

        vm.createWithSong("Night", songId = 7)
        vm.addSong(playlistId = 1, songId = 9)
        vm.delete(playlistId = 99) // unknown id: no effect on others

        assertEquals(mapOf(1L to ("Night" to listOf(7L, 9L))), repo.playlists.value)
    }
}
