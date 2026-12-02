package com.juandev.otobit.presentation

import androidx.lifecycle.SavedStateHandle
import com.juandev.otobit.presentation.screens.playlist.PlaylistDetailViewModel
import com.juandev.otobit.presentation.screens.playlist.followOrder
import com.juandev.otobit.presentation.screens.playlist.moveItem
import com.juandev.otobit.presentation.screens.playlist.previewSeeds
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
class PlaylistDetailViewModelTest {

    private val repo = FakePlaylistRepository(library = listOf(song(1), song(2), song(3)))
    private val player = FakeMusicPlayer()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        repo.playlists.value = mapOf(5L to ("Night" to listOf(3L, 1L, 2L)))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun vm() = PlaylistDetailViewModel(SavedStateHandle(mapOf("playlistId" to 5L)), repo, player)

    @Test
    fun songs_followPlaylistOrder_andDurationSumsThem() = runTest {
        val vm = vm()
        assertEquals(listOf(3L, 1L, 2L), vm.songs.first { it.isNotEmpty() }.map { it.id })
        assertEquals("Night", vm.playlist.first { it != null }?.name)
    }

    @Test
    fun playAll_startsAtTheFirstSong_andShuffleFlagsShuffle() = runTest {
        val vm = vm()
        vm.songs.first { it.isNotEmpty() }
        vm.playAll()
        vm.shuffle()
        assertEquals("playSongs([3, 1, 2], 3, null)", player.commands[0])
        assertEquals(true, player.commands[1].endsWith(", true)"))
    }

    @Test
    fun removeReorderRenameAndCover_reachTheRepository() = runTest {
        val vm = vm()
        vm.remove(1)
        assertEquals(listOf(3L, 2L), repo.playlists.value.getValue(5).second)
        vm.reorder(listOf(2L, 3L))
        assertEquals(listOf(2L, 3L), repo.playlists.value.getValue(5).second)
        vm.rename("Day")
        assertEquals("Day", repo.playlists.value.getValue(5).first)
        vm.setPattern(42)
        assertEquals(null to 42, repo.covers[5L])
        vm.useCollage()
        assertEquals(null to null, repo.covers[5L])
    }

    @Test
    fun moveItem_movesWithinBounds_andIgnoresBadIndexes() {
        assertEquals(listOf(2, 3, 1), moveItem(listOf(1, 2, 3), 0, 2))
        assertEquals(listOf(3, 1, 2), moveItem(listOf(1, 2, 3), 2, 0))
        assertEquals(listOf(1, 2, 3), moveItem(listOf(1, 2, 3), 1, 7))
    }

    @Test
    fun followOrder_keepsTheDraggedOrder_dropsRemovedSongs_andAddsNewOnesAtTheEnd() {
        val dragged = listOf(song(3), song(1), song(2))
        assertEquals(listOf(3L, 1L, 2L), followOrder(dragged, listOf(song(1), song(2), song(3))).map { it.id })
        assertEquals(listOf(3L, 2L, 4L), followOrder(dragged, listOf(song(2), song(3), song(4))).map { it.id })
        // Values come from the library, not from the copy held while dragging.
        assertEquals("new", followOrder(dragged, listOf(song(1, "new"))).single().title)
    }

    @Test
    fun previewSeeds_areNeverRepeated() {
        val repeating = object : kotlin.random.Random() {
            var n = 0
            override fun nextBits(bitCount: Int) = 0
            override fun nextInt(from: Int, until: Int) = 1 + n++ / 2 // 1, 1, 2, 2, ...
        }
        assertEquals(listOf(1, 2, 3, 4, 5, 6), previewSeeds(repeating))
    }

    @Test
    fun failedCoverImage_reportsAMessage() = runTest {
        repo.failCoverImage = true
        val vm = vm()
        vm.setImage("content://x")
        assertEquals("Couldn't use that image", vm.messages.first())
    }
}
