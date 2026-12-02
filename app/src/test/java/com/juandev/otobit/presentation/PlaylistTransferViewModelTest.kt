package com.juandev.otobit.presentation

import com.juandev.otobit.core.audio.chromaprint.Chromaprint
import com.juandev.otobit.core.playlist.readPlaylist
import com.juandev.otobit.domain.repository.PlaylistFiles
import com.juandev.otobit.presentation.screens.playlist.PlaylistTransferViewModel
import com.juandev.otobit.presentation.screens.playlist.importedMessage
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaylistTransferViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val library = (1L..3L).map { song(it) }
    private val songs = FakeSongRepository().apply { stored.value = library }
    private val playlists = FakePlaylistRepository(library)
    private var file: String? = null
    private val files = object : PlaylistFiles {
        override suspend fun read(uri: String) = "list.m3u8" to (file ?: throw IOException("gone"))
        override suspend fun write(uri: String, text: String) { if (uri == "full") throw IOException("disk full"); file = text }
    }
    private var fingerprint: suspend (String) -> String = { "AQAB" }
    private val messages = mutableListOf<String>()
    private fun vm() = PlaylistTransferViewModel(songs, playlists, files, { fingerprint(it) }, Dispatchers.Main).also { vm ->
        CoroutineScope(Dispatchers.Main).launch { vm.messages.collect { messages += it } }
    }
    private suspend fun list() = playlists.create("Mix").also { id -> listOf(3L, 1L).forEach { playlists.addSong(id, it) } }

    @Test fun export_writesTheSongsInOrderWithTheirFingerprints() = runTest {
        val vm = vm()
        vm.export(list(), "out")
        val written = readPlaylist(file!!, "")
        assertEquals("Mix", written.name)
        assertEquals(listOf("song 3", "song 1"), written.entries.map { it.title })
        assertEquals(listOf("AQAB", "AQAB"), written.entries.map { it.fingerprint })
        assertEquals(listOf("Exported 2 songs"), messages)
        assertNull(vm.transfer.value)
    }

    @Test fun export_aSongThatCanNotBeRead_isWrittenWithoutFingerprint_andSkipStopsMakingThem() = runTest {
        val gate = CompletableDeferred<Unit>()
        var asked = 0
        fingerprint = { asked++; gate.await(); throw IOException("no audio") }
        val vm = vm()
        vm.export(list(), "out")
        assertEquals(0 to 2, vm.transfer.value!!.let { it.done to it.total })
        vm.skip(); gate.complete(Unit)
        assertEquals(1, asked)
        assertEquals(listOf(null, null), readPlaylist(file!!, "").entries.map { it.fingerprint })
    }

    @Test fun export_thatCanNotBeWritten_saysSo() = runTest {
        vm().export(list(), "full")
        assertEquals(listOf("Couldn't write the file"), messages)
    }

    @Test fun import_createsThePlaylistWithTheSongsFound_andCountsTheRest() = runTest {
        file = "#EXTM3U\n#PLAYLIST:Trip\n#EXTINF:60,artist - song 2\nx.mp3\n#EXTINF:60,nobody - nothing here\ny.mp3\n#EXTINF:60,artist - song 1\nz.mp3\n"
        val vm = vm()
        vm.import("in")
        val (name, ids) = playlists.playlists.value.values.single()
        assertEquals("Trip", name); assertEquals(listOf(2L, 1L), ids)
        assertEquals(listOf("Imported 2 songs. 1 isn't in your library"), messages)
        assertNull(vm.transfer.value)
    }

    @Test fun import_withNothingFound_createsNothing() = runTest {
        file = "#EXTM3U\n#EXTINF:9,nobody - nothing here\ny.mp3\n"
        vm().import("in")
        file = "just some words that are\u0000 not a list"
        vm().import("in")
        file = null
        vm().import("in")
        assertTrue(playlists.playlists.value.isEmpty())
        assertEquals(listOf("None of these songs are in your library", "This file isn't a playlist", "Couldn't read the file"), messages.distinct())
    }

    @Test fun import_cancelled_createsNothing() = runTest {
        val gate = CompletableDeferred<Unit>()
        fingerprint = { gate.await(); "AQAB" }
        file = "#EXTM3U\n#OTOBIT-FP:${Chromaprint.encode(IntArray(99) { it * 7919 })}\n#EXTINF:60,nobody - nothing\ny.mp3\n"
        val vm = vm()
        vm.import("in")
        assertEquals(1, vm.transfer.value!!.total)
        vm.cancel(); gate.complete(Unit)
        assertTrue(playlists.playlists.value.isEmpty()); assertTrue(messages.isEmpty()); assertNull(vm.transfer.value)
    }

    @Test fun messages_countTheSongs() {
        assertEquals("Imported 1 song", importedMessage(1, 0))
        assertEquals("Imported 5 songs. 2 aren't in your library", importedMessage(5, 2))
    }
}
