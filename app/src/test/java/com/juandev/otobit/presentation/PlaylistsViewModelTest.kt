package com.juandev.otobit.presentation

import kotlinx.coroutines.launch
import com.juandev.otobit.core.navigation.SongCollection
import com.juandev.otobit.presentation.screens.playlist.PlaylistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
        val vm = PlaylistsViewModel(repo, FakeAppSettingsRepository(), FakeListeningRepository())

        vm.create("   ")
        vm.createWithSongs("", listOf(7))

        assertEquals(emptyMap<Long, Pair<String, List<Long>>>(), repo.playlists.value)
    }

    @Test
    fun createWithSongs_createsThePlaylistHoldingThem_andAddSongsAppendsInOrder() {
        val repo = FakePlaylistRepository()
        val vm = PlaylistsViewModel(repo, FakeAppSettingsRepository(), FakeListeningRepository())

        vm.createWithSongs("Night", listOf(7))
        vm.addSongs(playlistId = 1, listOf(9, 8))
        vm.delete(playlistId = 99) // unknown id: no effect on others

        assertEquals(mapOf(1L to ("Night" to listOf(7L, 9L, 8L))), repo.playlists.value)
    }

    @Test
    fun renameAndCover_updateThePlaylist_blankRenameIgnored() {
        val repo = FakePlaylistRepository()
        val vm = PlaylistsViewModel(repo, FakeAppSettingsRepository(), FakeListeningRepository())
        vm.createWithSongs("Night", listOf(7))

        vm.rename(1, "  ")
        vm.rename(1, " Day ")
        vm.setPattern(1, 9)
        assertEquals("Day", repo.playlists.value.getValue(1).first)
        assertEquals(null to 9, repo.covers[1L])

        vm.useCollage(1)
        assertEquals(null to null, repo.covers[1L])
    }

    @Test
    fun failedCoverImage_reportsAMessage_andKeepsTheCover() = runTest {
        val repo = FakePlaylistRepository().apply { failCoverImage = true }
        val vm = PlaylistsViewModel(repo, FakeAppSettingsRepository(), FakeListeningRepository())
        vm.setImage(1, "content://x")
        assertEquals("Couldn't use that image", vm.messages.first())
        assertEquals(null, repo.covers[1L])
    }

    @Test
    fun autoPlaylists_showTheCoversOfTheirSongs() = runTest(UnconfinedTestDispatcher()) {
        val listening = FakeListeningRepository()
        fun art(id: Long) = song(id).copy(artworkImgUri = "art$id")
        listening.favorites.value = (1L..6L).map(::art)
        listening.mostPlayed.value = listOf(art(1), art(1), song(2).copy(artworkImgUri = null))
        val vm = PlaylistsViewModel(FakePlaylistRepository(), FakeAppSettingsRepository(), listening)
        backgroundScope.launch { vm.autoCovers.collect {} }
        assertEquals(listOf("art1", "art2", "art3", "art4", "art5", "art6"), vm.autoCovers.value[SongCollection.FAVORITES])
        assertEquals(listOf("art1"), vm.autoCovers.value[SongCollection.MOST_PLAYED])
        assertEquals(emptyList<String>(), vm.autoCovers.value[SongCollection.RECENT])
    }
}
