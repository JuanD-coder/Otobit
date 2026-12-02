package com.juandev.otobit.presentation

import com.juandev.otobit.domain.model.LibraryChange
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.player.PlaybackState
import com.juandev.otobit.domain.player.QueueItem
import com.juandev.otobit.domain.repository.SongRepository
import com.juandev.otobit.presentation.screens.allsongs.SongDeleteViewModel
import com.juandev.otobit.presentation.screens.allsongs.SongListState
import com.juandev.otobit.presentation.screens.allsongs.deletedMessage
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SongDeleteViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    /** What is on the device; "Android" deletes from here when a request is granted. */
    private var device = (1L..4L).toList()
    private var refreshFails = false
    private var refreshing = kotlinx.coroutines.CompletableDeferred(Unit)
    private val stored = FakeSongRepository().apply { stored.value = device.map { song(it) } }
    private val songs = object : SongRepository by stored {
        override suspend fun refreshLibrary(): LibraryChange {
            refreshing.await()
            if (refreshFails) error("no permission")
            stored.stored.value = device.map { song(it) }
            return LibraryChange(device.size)
        }
    }
    private val metadata = FakeMetadataRepository().apply { overlays.value = (1L..4L).associateWith { MetadataOverlay(it, title = "t") } }
    private val listening = FakeListeningRepository().apply { favoriteIds.value = setOf(1, 2, 3) }
    private val brokenReset = mutableSetOf<Long>()
    private val store = object : com.juandev.otobit.domain.repository.MetadataRepository by metadata {
        override suspend fun reset(songId: Long) = if (songId in brokenReset) error("disk full") else metadata.reset(songId)
    }
    private val player = FakeMusicPlayer().apply {
        state.value = PlaybackState(queue = listOf(4L, 1L, 3L, 1L).mapIndexed { i, id -> QueueItem(i, id, "", "", null) })
    }
    private val asked = mutableListOf<List<String>>()
    private val messages = mutableListOf<String>()
    private fun vm() = SongDeleteViewModel(songs, store, listening, player).also { vm ->
        CoroutineScope(Dispatchers.Main).launch { vm.deleteRequests.collect { asked += it } }
        CoroutineScope(Dispatchers.Main).launch { vm.messages.collect { messages += it } }
    }
    private fun uri(id: Long) = "content://media/external/audio/media/$id"

    @Test fun deletedSongs_leaveTheLibraryTheQueueTheFavoritesAndTheirEdits() {
        val vm = vm()
        vm.delete(listOf(1, 3))
        assertEquals(listOf(listOf(uri(1), uri(3))), asked)
        assertEquals(4, stored.stored.value.size) // nothing happens before Android's answer
        device = listOf(2, 4)
        vm.onAnswer(true)

        assertEquals(listOf(2L, 4L), stored.stored.value.map { it.id })
        assertEquals(listOf("removeQueueItem(3)", "removeQueueItem(2)", "removeQueueItem(1)"), player.commands)
        assertEquals(setOf(2L), listening.favoriteIds.value)
        assertEquals(setOf(2L, 4L), metadata.overlays.value.keys)
        assertEquals(listOf("Deleted 2 songs"), messages)
    }

    @Test fun aDeclinedRequest_keepsEverything_andSaysNothing() {
        val vm = vm()
        vm.delete(listOf(1)); vm.onAnswer(false)
        assertEquals(4, stored.stored.value.size)
        assertTrue(player.commands.isEmpty()); assertTrue(metadata.resets.isEmpty()); assertTrue(messages.isEmpty())
        vm.delete(listOf(2))
        assertEquals(2, asked.size) // and another deletion can start
    }

    @Test fun aSongAndroidDidNotDelete_keepsItsData() {
        val vm = vm()
        vm.delete(listOf(1, 2)); device = listOf(2, 3, 4); vm.onAnswer(true)
        assertEquals(listOf(1L), metadata.resets)
        assertEquals(listOf("Deleted 1 of 2 songs"), messages)
    }

    @Test fun aFailedRefresh_forgetsNothing() {
        val vm = vm()
        refreshFails = true
        vm.delete(listOf(1)); vm.onAnswer(true)
        assertTrue(metadata.resets.isEmpty())
        assertEquals(listOf("Couldn't refresh the library"), messages)
    }

    @Test fun leavingTheScreenWhileTheLibraryRefreshes_stillCleansUp() {
        refreshing = kotlinx.coroutines.CompletableDeferred()
        val vm = vm()
        vm.delete(listOf(1)); device = listOf(2, 3, 4); vm.onAnswer(true)
        vm.viewModelScope.cancel()
        refreshing.complete(Unit)
        assertEquals(setOf(2L, 3L), listening.favoriteIds.value)
        assertEquals(setOf(2L, 3L, 4L), metadata.overlays.value.keys)
        assertTrue(player.commands.isNotEmpty())
    }

    @Test fun aStorageErrorInOneSong_doesNotStopTheRest_norBlameTheRefresh() {
        brokenReset += 1
        val vm = vm()
        vm.delete(listOf(1, 3)); device = listOf(2, 4); vm.onAnswer(true)
        assertEquals(setOf(2L), listening.favoriteIds.value)
        assertEquals(setOf(1L, 2L, 4L), metadata.overlays.value.keys)
        assertEquals(listOf("Deleted 2 songs. Some saved info couldn't be removed"), messages)
    }

    @Test fun aPlayerError_doesNotStopTheRest() {
        val broken = object : com.juandev.otobit.domain.player.MusicPlayer by player {
            override fun removeQueueItem(index: Int) = error("released")
        }
        val vm = SongDeleteViewModel(songs, store, listening, broken)
        CoroutineScope(Dispatchers.Main).launch { vm.messages.collect { messages += it } }
        vm.delete(listOf(1)); device = listOf(2, 3, 4); vm.onAnswer(true)
        assertEquals(setOf(2L, 3L), listening.favoriteIds.value)
        assertEquals(listOf("Song deleted. Some saved info couldn't be removed"), messages)
    }

    @Test fun aSecondTap_doesNotStartAnotherRequest() {
        val vm = vm()
        vm.delete(listOf(1)); vm.delete(listOf(2))
        assertEquals(1, asked.size)
    }

    @Test fun manySongs_areAskedInParts_andDecliningStops() {
        device = (1L..1001L).toList(); stored.stored.value = device.map { song(it) }
        val vm = vm()
        vm.delete(device)
        assertEquals(listOf(500), asked.map { it.size })
        device = (501L..1001L).toList()
        vm.onAnswer(true)
        assertEquals(listOf(500, 500), asked.map { it.size })
        vm.onAnswer(false)
        assertEquals(2, asked.size)
        assertEquals(listOf("Deleted 500 of 1001 songs"), messages)
    }

    @Test fun aRequestThatCanNotBeShown_saysSo_andAllowsARetry() {
        val vm = vm()
        vm.delete(listOf(1)); vm.requestUnavailable()
        assertEquals(listOf("Couldn't ask for permission"), messages)
        vm.delete(listOf(1))
        assertEquals(2, asked.size)
    }

    @Test fun anAnswerAfterTheAppWasRestarted_stillRefreshesTheLibrary() {
        device = listOf(2, 3, 4)
        vm().onAnswer(true)
        assertEquals(listOf(2L, 3L, 4L), stored.stored.value.map { it.id })
        assertTrue(messages.isEmpty())
    }

    @Test fun messages_countWhatWasReallyDeleted() {
        assertEquals("Nothing was deleted", deletedMessage(0, 1))
        assertEquals("Song deleted", deletedMessage(1, 1))
        assertEquals("Deleted 1 of 3 songs", deletedMessage(1, 3))
        assertEquals("Deleted 3 songs", deletedMessage(3, 3))
    }

    @Test fun selection_togglesSelectsAllAndClears_inListOrder() {
        val all = listOf(song(3), song(1), song(2))
        val s = SongListState()
        assertFalse(s.selecting)
        s.toggle(1); s.toggle(3); s.toggle(9) // 9 is no longer in the list
        assertEquals(listOf(3L, 1L), s.chosen(all).map { it.id })
        s.toggle(3)
        assertEquals(listOf(1L), s.chosen(all).map { it.id })
        s.selectAll(all)
        assertEquals(3, s.chosen(all).size)
        s.clear()
        assertFalse(s.selecting)
    }

    @Test fun rowMenu_hasDeleteAndSelect_andRemoveOnlyInAPlaylist() {
        val s = SongListState()
        assertEquals(listOf("Edit info", "Add to playlist", "Select", "Delete from device"), s.menuFor(song(1), {}).map { it.label })
        val removed = mutableListOf<Long>()
        val menu = s.menuFor(song(1), {}, { removed += it })
        menu.forEach { it.onClick() }
        assertEquals(listOf(1L), removed)
        assertEquals(listOf(1L), s.adding); assertEquals(listOf(1L), s.deleting); assertEquals(setOf(1L), s.selected)
    }
}
