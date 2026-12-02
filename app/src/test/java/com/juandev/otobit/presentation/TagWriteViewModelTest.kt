package com.juandev.otobit.presentation

import com.juandev.otobit.presentation.screens.metadata.FileWrite
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.repository.TagData
import com.juandev.otobit.domain.repository.TagWriteResult
import com.juandev.otobit.domain.repository.TagWriter
import com.juandev.otobit.presentation.screens.metadata.TagWriteViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class FakeTagWriter : TagWriter {
    val writes = mutableListOf<Triple<String, String, TagData>>()
    val failing = mutableSetOf<String>()
    /** Android refuses every write until this is true (a granted consent request or the media-management switch). */
    var access = false
    override suspend fun recoverInterrupted() = Unit
    override suspend fun write(uri: String, path: String, data: TagData): TagWriteResult = when {
        !access -> TagWriteResult.NoAccess
        else -> { writes += Triple(uri, path, data); if (uri in failing) TagWriteResult.Failed("read-only") else TagWriteResult.Ok }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TagWriteViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val uri1 = "content://media/external/audio/media/1"
    private val uri2 = "content://media/external/audio/media/2"
    private val songs = FakeSongRepository().apply { stored.value = listOf(song(1), song(2), song(3)) }
    private val metadata = FakeMetadataRepository().apply {
        overlays.value = mapOf(1L to MetadataOverlay(1, title = "One"), 2L to MetadataOverlay(2, album = "Two"))
    }
    private val writer = FakeTagWriter()
    private fun vm() = TagWriteViewModel(songs, metadata, writer)

    private fun TagWriteViewModel.requests(): MutableList<List<String>> {
        val seen = mutableListOf<List<String>>()
        CoroutineScope(Dispatchers.Main).launch { consentRequests.collect { seen += it } }
        return seen
    }

    @Test fun asks_consent_once_for_every_refused_song_and_writes_after_it() {
        val v = vm(); val asked = v.requests(); val msgs = mutableListOf<String>()
        CoroutineScope(Dispatchers.Main).launch { v.messages.collect { msgs += it } }
        v.saveSongs(listOf(1, 2, 3))
        assertEquals(listOf(listOf(uri1, uri2)), asked)
        assertEquals(0, writer.writes.size)
        writer.access = true
        v.onConsent(true)
        assertEquals(listOf(uri1, uri2), writer.writes.map { it.first })
        assertEquals("/music/song 1.mp3", writer.writes[0].second)
        assertEquals(TagData(title = "One"), writer.writes[0].third)
        assertEquals(listOf("Saved to 2 files"), msgs)
        assertNull(v.state.value.running)
    }

    @Test fun artist_only_writes_nothing_else_and_skips_songs_without_an_edited_artist() {
        writer.access = true
        metadata.overlays.value = mapOf(1L to MetadataOverlay(1, artist = "A", album = "Unlocked", coverPath = "/c.jpg"), 2L to MetadataOverlay(2, album = "Two"))
        vm().saveSongs(listOf(1, 2), artistOnly = true)
        assertEquals(listOf(TagData(artist = "A")), writer.writes.map { it.third })
    }

    @Test fun only_the_files_really_written_are_reported() {
        writer.access = true; writer.failing += uri1
        val told = mutableListOf<Pair<Long, FileWrite>>()
        val v = vm(); v.saveSongs(listOf(1, 2, 3), onFile = { id, write -> told += id to write })
        val expected = listOf(1L to FileWrite.STARTED, 1L to FileWrite.UNTOUCHED, 2L to FileWrite.STARTED, 2L to FileWrite.WRITTEN)
        assertEquals(expected, told)
        v.saveSongs(listOf(2)) // a later batch doesn't tell the earlier caller
        assertEquals(expected, told)
    }

    @Test fun with_access_already_granted_no_consent_is_asked() {
        writer.access = true
        val v = vm(); val asked = v.requests()
        v.saveSongs(listOf(1, 2))
        assertEquals(0, asked.size)
        assertEquals(2, writer.writes.size)
    }

    @Test fun a_failing_file_does_not_stop_the_rest() {
        writer.access = true; writer.failing += uri1
        val v = vm(); v.saveSongs(listOf(1, 2))
        assertEquals(2, writer.writes.size)
        assertEquals(listOf(2L), v.state.value.results.filter { it.second is TagWriteResult.Ok }.map { it.first })
    }

    @Test fun declined_consent_writes_nothing_and_reports_failures() {
        val v = vm(); val msgs = mutableListOf<String>()
        CoroutineScope(Dispatchers.Main).launch { v.messages.collect { msgs += it } }
        v.saveSongs(listOf(1, 2)); v.onConsent(false)
        assertEquals(0, writer.writes.size)
        assertEquals(listOf("Couldn't save to the files"), msgs)
    }

    private val many = (1L..1001L).toList()
    private fun manyVm(): TagWriteViewModel {
        songs.stored.value = many.map { song(it) }
        metadata.overlays.value = many.associateWith { MetadataOverlay(it, title = "t$it") }
        return vm()
    }

    @Test fun a_huge_batch_is_asked_in_parts_and_every_file_is_written() {
        val v = manyVm(); val asked = v.requests(); val msgs = mutableListOf<String>()
        CoroutineScope(Dispatchers.Main).launch { v.messages.collect { msgs += it } }
        v.saveSongs(many)
        assertEquals(listOf(500), asked.map { it.size })
        writer.access = true
        v.onConsent(true)
        assertEquals(listOf(500, 500), asked.map { it.size })
        assertEquals(500, writer.writes.size)
        v.onConsent(true); v.onConsent(true)
        assertEquals(listOf(500, 500, 1), asked.map { it.size })
        assertEquals(1001, writer.writes.map { it.first }.toSet().size)
        assertEquals(listOf("Saved to 1001 files"), msgs)
        assertNull(v.state.value.running)
    }

    @Test fun declining_one_part_stops_asking_and_fails_the_rest() {
        val v = manyVm(); val asked = v.requests(); val msgs = mutableListOf<String>()
        CoroutineScope(Dispatchers.Main).launch { v.messages.collect { msgs += it } }
        v.saveSongs(many); writer.access = true; v.onConsent(true); v.onConsent(false)
        assertEquals(2, asked.size)
        assertEquals(500, writer.writes.size)
        assertEquals(listOf("Saved to 500 of 1001 files"), msgs)
        assertNull(v.state.value.running)
    }

    @Test fun a_part_that_cannot_be_asked_fails_everything_still_pending() {
        val v = manyVm(); val asked = v.requests(); val msgs = mutableListOf<String>()
        CoroutineScope(Dispatchers.Main).launch { v.messages.collect { msgs += it } }
        v.saveSongs(many); v.consentUnavailable()
        assertEquals(1, asked.size)
        assertEquals(listOf("Couldn't save to the files"), msgs)
        assertNull(v.state.value.running)
    }

    @Test fun nothing_to_write_asks_nothing() {
        val v = vm(); val asked = v.requests()
        v.saveSongs(listOf(3))
        assertEquals(0, asked.size)
    }

    @Test fun all_edited_songs_come_from_the_overlays_and_open_the_sheet() {
        val v = vm(); val asked = v.requests()
        v.saveAllEdited(); writer.access = true; v.onConsent(true)
        assertEquals(2, asked.single().size)
        assertEquals(true, v.state.value.showSheet)
        assertEquals(2, writer.writes.size)
    }

    @Test fun two_rapid_calls_start_only_one_batch() {
        writer.access = true
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        val slow = object : com.juandev.otobit.domain.repository.SongRepository by songs {
            override suspend fun getSongDataById(songId: Long) = gate.await().let { songs.getSongDataById(songId) }
        }
        val v = TagWriteViewModel(slow, metadata, writer)
        v.saveSongs(listOf(1)); v.saveSongs(listOf(1))
        gate.complete(Unit)
        assertEquals(1, writer.writes.size)
        assertNull(v.state.value.running)
    }

    @Test fun a_batch_with_nothing_to_write_can_be_followed_by_another() {
        writer.access = true
        val v = vm()
        v.saveSongs(listOf(3)); assertNull(v.state.value.running)
        v.saveSongs(listOf(1)); assertEquals(1, writer.writes.size)
    }
}
