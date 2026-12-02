package com.juandev.otobit.presentation.screens.artists

import com.juandev.otobit.presentation.screens.metadata.FileWrite
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.presentation.FakeMetadataRepository
import com.juandev.otobit.presentation.FakeSongRepository
import com.juandev.otobit.presentation.song
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ArtistMergeViewModelTest {
    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    // Songs 1-3 "Radiohead", 4 "Radiohea", 5 "radiohead " (strong), 6-7 unrelated.
    private val names = mapOf(1L to "Radiohead", 2L to "Radiohead", 3L to "Radiohead", 4L to "Radiohea", 5L to "radiohead ", 6L to "Blur", 7L to "Oasis")
    private val songs = FakeSongRepository().apply { stored.value = names.map { (id, a) -> song(id).copy(artist = a) } }
    private val metadata = FakeMetadataRepository()
    private var brokenRead = 0L
    private val flaky = object : com.juandev.otobit.domain.repository.SongRepository by songs {
        override suspend fun getSongDataById(id: Long) = if (id == brokenRead) error("db") else songs.getSongDataById(id)
    }
    private var saving = CompletableDeferred(Unit)
    private val store = object : com.juandev.otobit.domain.repository.MetadataRepository by metadata {
        override suspend fun save(patch: MetadataOverlay, manual: Boolean) { saving.await(); metadata.save(patch, manual) }
    }
    private val file = java.io.File.createTempFile("merges", ".json").apply { delete(); deleteOnExit() }
    private fun merger(songs: com.juandev.otobit.domain.repository.SongRepository = flaky) =
        ArtistMerger(songs, store, CoroutineScope(Dispatchers.Main), file, Dispatchers.Main)
    private var merger = lazy { merger() }
    /** The process ended: what comes back is only what was stored. */
    private fun restart() { merger = lazy { merger() } }
    private fun vm() = ArtistMergeViewModel(flaky, merger.value, Dispatchers.Main).also { v ->
        CoroutineScope(Dispatchers.Main).launch { v.state.collect {} }
        CoroutineScope(Dispatchers.Main).launch { v.duplicateCount.collect {} }
    }
    private fun ArtistMergeViewModel.group() = state.value.groups.single()

    @Test fun counts_the_groups_and_preselects_only_the_strong_variants() {
        val v = vm()
        assertEquals(1, v.duplicateCount.value)
        val g = v.group()
        assertEquals("Radiohead", g.keep)
        assertEquals(mapOf("Radiohead" to true, "radiohead " to true, "Radiohea" to false), g.variants.associate { it.name to it.selected })
        assertEquals(mapOf("Radiohead" to 3, "radiohead " to 1, "Radiohea" to 1), g.variants.associate { it.name to it.songs })
    }

    @Test fun merge_changes_only_the_chosen_variants_songs_and_only_their_artist() {
        metadata.overlays.value = mapOf(5L to MetadataOverlay(5, title = "Mine", album = "A", lockedFields = setOf(MetadataField.TITLE)))
        val v = vm()
        v.merge(v.group().id)
        assertEquals(listOf(5L), metadata.saves.map { it.first.songId })          // song 4 was not chosen, 1-3 already match
        assertTrue(metadata.saves.single().second)
        val o = metadata.overlays.value.getValue(5)
        assertEquals("Radiohead", o.artist); assertEquals("Mine", o.title); assertEquals("A", o.album)
        assertEquals(setOf(MetadataField.TITLE, MetadataField.ARTIST), o.lockedFields)
        assertNull(metadata.overlays.value[6]); assertNull(metadata.overlays.value[4])
        assertEquals("Merged 1 song into Radiohead", v.state.value.notice?.text)
    }

    @Test fun a_chosen_weak_variant_and_a_custom_name_are_merged_with_a_trimmed_name() {
        val v = vm(); val id = v.group().id
        v.toggle(id, "Radiohea"); v.setKeep(id, "  Radiohead (UK) ")
        v.merge(id)
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), metadata.overlays.value.keys)
        assertTrue(metadata.overlays.value.values.all { it.artist == "Radiohead (UK)" })
        assertEquals("Merged 5 songs into Radiohead (UK)", v.state.value.notice?.text)
    }

    @Test fun a_blank_or_unknown_name_cannot_be_merged() {
        val v = vm(); val id = v.group().id
        v.setKeep(id, "  "); assertFalse(v.group().canMerge); v.merge(id)
        v.setKeep(id, "<unknown>"); assertFalse(v.group().canMerge); v.merge(id)
        assertEquals(0, metadata.saves.size)
    }

    @Test fun a_failing_save_is_counted_and_the_rest_still_change() {
        metadata.failingSaves += 2L
        val v = vm(); val id = v.group().id
        v.toggle(id, "Radiohea"); v.setKeep(id, "Radiohea")
        v.merge(id)
        assertEquals(setOf(1L, 3L, 5L), metadata.overlays.value.keys)
        assertEquals("Merged 3 of 4 songs into Radiohea; 1 couldn't be changed", v.state.value.notice?.text)
        v.undo()                                                                    // undo covers only what changed
        assertTrue(metadata.overlays.value.isEmpty())
    }

    @Test fun a_song_that_cannot_be_read_is_counted_and_the_rest_still_change() {
        brokenRead = 2L
        val v = vm(); val id = v.group().id
        v.toggle(id, "Radiohea"); v.setKeep(id, "Radiohea"); v.merge(id)
        assertEquals(setOf(1L, 3L, 5L), metadata.overlays.value.keys)
        assertEquals("Merged 3 of 4 songs into Radiohea; 1 couldn't be changed", v.state.value.notice?.text)
        v.undo()
        assertTrue(metadata.overlays.value.isEmpty())
    }

    @Test fun a_song_that_disappeared_is_skipped_and_repeating_a_merge_changes_nothing() {
        val v = vm()
        songs.stored.value = songs.stored.value.filter { it.id != 5L }
        v.merge(v.group().id)
        assertEquals(emptySet<Long>(), metadata.overlays.value.keys)               // 5 gone, the other "Radiohead" songs match already
        assertNull(v.state.value.notice)                                           // nothing left to merge
    }

    @Test fun undo_restores_the_previous_artist_override_and_its_lock_or_none() {
        metadata.overlays.value = mapOf(
            4L to MetadataOverlay(4, artist = "Radiohea", lockedFields = emptySet()),
            5L to MetadataOverlay(5, title = "Mine", lockedFields = setOf(MetadataField.TITLE)),
        )
        val v = vm(); val id = v.group().id
        v.toggle(id, "Radiohea"); v.merge(id)
        assertEquals("Radiohead", metadata.overlays.value.getValue(4).artist)
        assertEquals(setOf(4L, 5L), metadata.overlays.value.keys)
        v.undo()
        assertEquals(MetadataOverlay(4, artist = "Radiohea").copy(updatedAt = 2L), metadata.overlays.value.getValue(4))
        val five = metadata.overlays.value.getValue(5)
        assertNull(five.artist); assertEquals("Mine", five.title); assertEquals(setOf(MetadataField.TITLE), five.lockedFields)
        assertEquals("Restored 2 songs", v.state.value.notice?.text)
        assertFalse(v.state.value.notice!!.undoable)
    }

    @Test fun undo_deletes_an_overlay_the_merge_created_and_never_clobbers_a_later_edit() {
        val v = vm(); val id = v.group().id
        v.merge(id)                                                                 // song 5 only (strong, preselected)
        assertEquals(setOf(5L), metadata.overlays.value.keys)
        metadata.overlays.value += 5L to metadata.overlays.value.getValue(5).copy(artist = "Thom Yorke")
        v.undo()
        assertEquals("Thom Yorke", metadata.overlays.value.getValue(5).artist)
        assertEquals("Restored 0 songs; 1 was edited since and left alone", v.state.value.notice?.text)
    }

    @Test fun a_merge_that_changes_nothing_keeps_the_undo_of_the_one_before() {
        val v = vm(); v.merge(v.group().id)                                         // song 5
        metadata.failingSaves += 4L
        songs.stored.value = songs.stored.value.map { if (it.id == 5L) it.copy(artist = "Radiohead") else it }
        val id = v.group().id
        v.toggle(id, "Radiohea"); v.merge(id)
        assertEquals("Merged 0 of 1 songs into Radiohead; 1 couldn't be changed. Undo still applies to the merge into Radiohead", v.state.value.notice?.text)
        assertTrue(v.state.value.notice!!.undoable)
        v.undo()
        assertTrue(metadata.overlays.value.isEmpty())
    }

    @Test fun a_song_that_could_not_be_restored_can_be_tried_again() {
        val v = vm(); val id = v.group().id
        v.toggle(id, "Radiohea"); v.merge(id)                                       // songs 4 and 5
        metadata.failingRestores += 4L
        v.undo()
        assertEquals("Restored 1 song; 1 couldn't be restored", v.state.value.notice?.text)
        assertEquals(listOf(4L), v.state.value.notice?.songIds)
        metadata.failingRestores.clear()
        assertTrue(v.state.value.notice!!.undoable)
        v.undo()
        assertTrue(metadata.overlays.value.isEmpty())
        assertFalse(v.state.value.notice!!.undoable)
    }

    @Test fun leaving_the_screen_neither_stops_a_merge_nor_loses_its_undo() {
        saving = CompletableDeferred()
        val left = vm(); val id = left.group().id
        left.toggle(id, "Radiohea"); left.merge(id)
        assertTrue(left.state.value.busy)
        left.undo(); left.merge(id)                                                 // busy: nothing else starts
        left.viewModelScope.cancel()
        saving.complete(Unit)
        assertEquals(setOf(4L, 5L), metadata.overlays.value.keys)
        assertEquals(2, metadata.saves.size)
        val back = vm()
        assertEquals("Merged 2 songs into Radiohead", back.state.value.notice?.text)
        back.undo()
        assertTrue(metadata.overlays.value.isEmpty())
    }

    @Test fun a_song_written_to_its_file_is_no_longer_undone() {
        val v = vm(); val id = v.group().id
        v.toggle(id, "Radiohea"); v.merge(id)                                       // songs 4 and 5
        v.onFile(4, FileWrite.WRITTEN); v.onFile(4, FileWrite.WRITTEN); v.onFile(99, FileWrite.WRITTEN)
        assertEquals("Merged 2 songs into Radiohead. 1 music file was changed too; Undo covers the rest", v.state.value.notice?.text)
        v.undo()
        assertEquals(setOf(4L), metadata.overlays.value.keys)                       // the file and the app still agree
        assertEquals("Restored 1 song", v.state.value.notice?.text)
    }

    @Test fun nothing_can_be_undone_once_every_file_is_written() {
        val v = vm(); v.merge(v.group().id); v.onFile(5, FileWrite.WRITTEN)
        assertEquals("Merged 1 song into Radiohead. The music files were changed too, so this can't be undone here", v.state.value.notice?.text)
        assertFalse(v.state.value.notice!!.undoable)
        v.undo()
        assertEquals(setOf(5L), metadata.overlays.value.keys)
    }

    @Test fun a_library_that_cannot_be_read_is_reported() {
        val broken = object : com.juandev.otobit.domain.repository.SongRepository by songs {
            override fun observeSongs() = kotlinx.coroutines.flow.flow<List<com.juandev.otobit.domain.model.SongData>> { error("db") }
        }
        val m = merger(broken)
        m.merge(setOf("Radiohea"), "Radiohead")
        assertEquals(MergeStatus(false, MergeNotice("Couldn't read the library", emptyList())), m.status.value)
    }

    @Test fun undo_with_no_later_edit_leaves_no_overlay() {
        val v = vm(); v.merge(v.group().id); v.undo()
        assertTrue(metadata.overlays.value.isEmpty())
    }

    @Test fun undo_waits_for_a_file_that_is_being_written() {
        val left = vm(); val id = left.group().id
        left.toggle(id, "Radiohea"); left.merge(id)                                 // songs 4 and 5
        left.onFile(4, FileWrite.STARTED)
        left.viewModelScope.cancel()                                                // the write goes on
        val back = vm()
        assertTrue(back.state.value.busy)
        back.undo()
        assertEquals(setOf(4L, 5L), metadata.overlays.value.keys)
        back.onFile(4, FileWrite.WRITTEN)
        assertFalse(back.state.value.busy)
        back.undo()
        assertEquals(setOf(4L), metadata.overlays.value.keys)
    }

    @Test fun a_file_that_could_not_be_written_is_still_undone() {
        val v = vm(); v.merge(v.group().id)
        v.onFile(5, FileWrite.STARTED); v.onFile(5, FileWrite.UNTOUCHED)
        assertFalse(v.state.value.busy)
        v.undo()
        assertTrue(metadata.overlays.value.isEmpty())
    }

    /** Merges "Radiohea" (song 4) and then, as another merge, "Blur" (song 6) into "Oasis". */
    private fun twoMerges(v: ArtistMergeViewModel) {
        val id = v.group().id
        v.toggle(id, "radiohead "); v.toggle(id, "Radiohea"); v.merge(id)
        merger.value.merge(setOf("Blur"), "Oasis")
    }

    @Test fun several_merges_are_undone_newest_first() {
        val v = vm(); twoMerges(v)
        assertEquals(setOf(4L, 6L), metadata.overlays.value.keys)
        v.undo()
        assertEquals(setOf(4L), metadata.overlays.value.keys)
        assertEquals("Restored 1 song. Undo still applies to the merge into Radiohead", v.state.value.notice?.text)
        assertEquals(listOf(4L), v.state.value.notice?.songIds)
        v.undo()
        assertTrue(metadata.overlays.value.isEmpty())
        assertEquals("Restored 1 song", v.state.value.notice?.text)
        assertFalse(v.state.value.notice!!.undoable)
    }

    @Test fun merges_can_be_undone_after_the_app_was_closed() {
        twoMerges(vm())
        restart()
        val v = vm()
        assertEquals("Last merge: 1 song into Oasis", v.state.value.notice?.text)
        v.undo()
        restart()
        val again = vm()
        assertEquals("Last merge: 1 song into Radiohead", again.state.value.notice?.text)
        again.undo()
        assertTrue(metadata.overlays.value.isEmpty())
        restart()
        assertNull(vm().state.value.notice)
    }

    @Test fun a_merge_the_app_was_closed_in_the_middle_of_can_be_undone() {
        saving = CompletableDeferred()
        val v = vm(); val id = v.group().id
        v.toggle(id, "Radiohea"); v.merge(id)                                       // stuck before song 4 is saved
        kotlinx.coroutines.runBlocking { metadata.save(MetadataOverlay(4, artist = "Radiohead"), true) } // it got that far
        restart()
        saving = CompletableDeferred(Unit)
        val back = vm()
        back.undo()
        assertTrue(metadata.overlays.value.isEmpty())
        assertEquals("Restored 1 song; 1 was edited since and left alone", back.state.value.notice?.text)
    }

    @Test fun a_file_being_written_when_the_app_closed_is_not_undone() {
        val v = vm(); val id = v.group().id
        v.toggle(id, "Radiohea"); v.merge(id)                                       // songs 4 and 5
        v.onFile(4, FileWrite.STARTED)
        restart()
        val back = vm(); back.undo()
        assertEquals(setOf(4L), metadata.overlays.value.keys)
    }

    @Test fun writing_the_files_of_the_last_merge_leaves_the_one_before_to_undo() {
        val v = vm(); twoMerges(v)
        v.onFile(6, FileWrite.STARTED); v.onFile(6, FileWrite.WRITTEN)
        assertEquals("Merged 1 song into Oasis. The music files were changed too, so this can't be undone here. Undo still applies to the merge into Radiohead", v.state.value.notice?.text)
        v.undo()
        assertEquals(setOf(6L), metadata.overlays.value.keys)
    }

    @Test fun a_broken_history_file_is_ignored() {
        file.writeText("{not json")
        val v = vm()
        assertNull(v.state.value.notice); assertFalse(v.state.value.busy)
        v.merge(v.group().id)
        assertEquals("Merged 1 song into Radiohead", v.state.value.notice?.text)
    }
}
