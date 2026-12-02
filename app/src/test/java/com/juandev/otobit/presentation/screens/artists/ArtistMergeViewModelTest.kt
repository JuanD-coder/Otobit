package com.juandev.otobit.presentation.screens.artists

import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.presentation.FakeMetadataRepository
import com.juandev.otobit.presentation.FakeSongRepository
import com.juandev.otobit.presentation.song
import kotlinx.coroutines.CoroutineScope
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
    private fun vm() = ArtistMergeViewModel(flaky, metadata).also { v ->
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

    @Test fun undo_with_no_later_edit_leaves_no_overlay() {
        val v = vm(); v.merge(v.group().id); v.undo()
        assertTrue(metadata.overlays.value.isEmpty())
    }
}
