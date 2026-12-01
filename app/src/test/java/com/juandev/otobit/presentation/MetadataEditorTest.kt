package com.juandev.otobit.presentation

import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.MetadataIds
import com.juandev.otobit.domain.model.MetadataField.ALBUM
import com.juandev.otobit.domain.model.MetadataField.COVER
import com.juandev.otobit.domain.model.MetadataField.GENRE
import com.juandev.otobit.domain.model.MetadataField.TITLE
import com.juandev.otobit.domain.model.MetadataField.YEAR
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.presentation.screens.metadata.COVER_DOWNLOAD_ERROR
import com.juandev.otobit.presentation.screens.metadata.FieldSource
import com.juandev.otobit.presentation.screens.metadata.MetadataEditorViewModel
import com.juandev.otobit.presentation.screens.metadata.SearchState
import com.juandev.otobit.presentation.screens.metadata.candidateDiff
import com.juandev.otobit.presentation.screens.metadata.isBestMatch
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class MetadataEditorTest {

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val file = SongData(
        id = 5, title = "Koibito", artist = "Tokyo", displayName = "koibito.mp3", data = "/m/k.mp3", duration = 200_000,
        uri = "content://5", artworkImgUri = "content://art/5", album = "Old album", year = 2019, trackNumber = 2, genre = "Pop",
    )
    private val candidate = MetadataCandidate(
        title = "恋人と雨雲", artist = "東京", album = "New album", year = 2021, trackNumber = 4, genre = "Rock",
        coverUrl = "https://c/250", coverUrlLarge = "https://c/1200", score = 91.0, ids = MetadataIds(recording = "rec", artist = "art"),
    )

    private val metadata = FakeMetadataRepository()
    private val search = FakeMetadataSearchRepository()
    private val covers = FakeCoverDownloader()

    private fun vm(overlay: MetadataOverlay? = null): MetadataEditorViewModel {
        val songs = FakeSongRepository().apply { stored.value = listOf(file) }
        overlay?.let { metadata.overlays.value = mapOf(it.songId to it) }
        return MetadataEditorViewModel(SavedStateHandle(mapOf("songId" to 5L)), songs, metadata, search, covers) { flowOf(null) }
    }

    @Test
    fun prefill_usesTheSong_andOverlayLocksAndSources() {
        val v = vm(MetadataOverlay(5, album = "Mine", discNumber = 2, lockedFields = setOf(ALBUM)))

        val form = v.state.value.form
        assertEquals("Koibito", form.current.title)
        assertEquals("2019", form.current.year)
        assertEquals("2", form.current.disc)
        assertEquals("Koibito", v.state.value.query)
        assertEquals("content://art/5", v.state.value.cover)
        assertEquals(FieldSource.EDITED, form.source(ALBUM))
        assertEquals(FieldSource.FILE, form.source(TITLE))
        assertFalse(form.dirty)
    }

    @Test
    fun dirtyTracking_andSaveSendsOnlyChangedFields_thenLocksThem() {
        val v = vm()
        v.edit(TITLE, "  New title ")
        v.edit(YEAR, "20a21")
        v.edit(GENRE, "   ") // blank is not a change
        assertTrue(v.state.value.form.dirty)
        assertEquals(setOf(TITLE, YEAR), v.state.value.form.changed)

        v.save()

        val (patch, manual) = metadata.saves.single()
        assertTrue(manual)
        assertEquals("New title", patch.title)
        assertEquals(2021, patch.year)
        assertNull(patch.artist); assertNull(patch.album); assertNull(patch.genre); assertNull(patch.trackNumber)
        assertEquals(setOf(TITLE, YEAR), metadata.overlays.value.getValue(5).lockedFields)
        assertFalse(v.state.value.form.dirty)
        assertEquals("New title", v.state.value.form.original.title)
    }

    @Test
    fun typingBackTheOriginal_isNotDirty_andUnlockedLockIsSaved() {
        val v = vm()
        v.edit(TITLE, "x"); v.edit(TITLE, "Koibito")
        assertFalse(v.state.value.form.dirty)

        v.edit(ALBUM, "A new one")
        v.toggleLock(ALBUM) // edited but the user unlocks it again
        v.save()

        assertEquals("A new one", metadata.overlays.value.getValue(5).album)
        assertFalse(ALBUM in metadata.overlays.value.getValue(5).lockedFields)
    }

    @Test
    fun lockToggle_withoutEdits_isDirty_andPersistsOnSaveWithoutAPatch() {
        val v = vm()
        v.toggleLock(TITLE)
        assertTrue(v.state.value.form.dirty)

        v.save()

        assertTrue(metadata.saves.isEmpty())
        assertEquals(setOf(TITLE), metadata.overlays.value.getValue(5).lockedFields)
    }

    @Test
    fun applyCandidate_skipsLockedFields_andUncheckedOnes() {
        val v = vm(MetadataOverlay(5, album = "Mine", lockedFields = setOf(ALBUM)))
        v.select(candidate)
        assertTrue(ALBUM !in v.state.value.checked)
        assertTrue(GENRE in v.state.value.checked)

        v.toggleChecked(ALBUM) // locked: ignored
        v.toggleChecked(GENRE) // uncheck
        v.apply()

        val (patch, manual) = metadata.saves.first()
        assertFalse(manual)
        assertEquals("恋人と雨雲", patch.title)
        assertEquals(2021, patch.year)
        assertNull(patch.album); assertNull(patch.genre)
        assertEquals("rec", patch.mbRecordingId)
        assertEquals("Mine", metadata.overlays.value.getValue(5).album)
        assertEquals("恋人と雨雲", v.state.value.form.current.title)
        assertEquals("Pop", v.state.value.form.current.genre)
        assertNull(v.state.value.selected)
        assertEquals(listOf("https://c/1200"), covers.urls)
        assertEquals(1, metadata.covers.size)
    }

    @Test
    fun applyAll_appliesEveryUnlockedField_includingTheCover() {
        val v = vm()
        v.select(candidate)
        v.toggleChecked(TITLE)

        v.apply(all = true)

        assertEquals("Rock", metadata.overlays.value.getValue(5).genre)
        assertEquals("恋人と雨雲", metadata.overlays.value.getValue(5).title)
        assertEquals("/covers/5-1.jpg", v.state.value.cover)
    }

    @Test
    fun coverDownloadFailure_keepsTheSavedFields_andFallsBackToTheSmallCover() {
        val v = vm()
        covers.failUrls = setOf("https://c/1200")
        v.select(candidate)
        v.apply()
        assertEquals(listOf("https://c/1200", "https://c/250"), covers.urls)
        assertEquals(1, metadata.covers.size)

        metadata.overlays.value = emptyMap(); metadata.covers.clear()
        val w = vm()
        covers.failAll = true
        val messages = mutableListOf<String>()
        val job = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()).let { s -> s.launchCollect(w, messages) }
        w.select(candidate)
        w.apply()
        job.cancel()

        assertEquals(listOf(COVER_DOWNLOAD_ERROR), messages)
        assertEquals("Rock", metadata.overlays.value.getValue(5).genre)
        assertEquals("恋人と雨雲", w.state.value.form.current.title)
        assertFalse(w.state.value.applying)
    }

    @Test
    fun reset_deletesTheOverlay_andReloadsTheFileValues() {
        val v = vm(MetadataOverlay(5, title = "Mine", coverPath = "/covers/5-1.jpg", lockedFields = setOf(TITLE, COVER)))
        assertEquals("/covers/5-1.jpg", v.state.value.cover)

        v.reset()

        assertEquals(listOf(5L), metadata.resets)
        assertEquals("Koibito", v.state.value.form.current.title)
        assertTrue(v.state.value.form.locked.isEmpty())
        assertEquals("content://art/5", v.state.value.cover)
    }

    @Test
    fun searchStates_loading_results_empty_offline() {
        val v = vm()
        val gate = CompletableDeferred<Unit>().also { search.gate = it }
        search.result = listOf(candidate)
        v.search()
        assertEquals(SearchState.Searching, v.state.value.search)
        gate.complete(Unit)
        assertEquals(SearchState.Results(listOf(candidate)), v.state.value.search)
        assertEquals(listOf<Any?>("Koibito", "Tokyo", "Old album", 200_000L), search.queries.single())

        search.result = emptyList()
        v.setQuery("zzz"); v.search()
        assertEquals(SearchState.NoResults, v.state.value.search)

        search.error = IOException("offline")
        v.search()
        assertEquals(SearchState.Offline, v.state.value.search)

        v.setQuery("  "); search.error = null; search.result = listOf(candidate)
        v.search() // blank query: nothing happens
        assertEquals(SearchState.Offline, v.state.value.search)
    }

    @Test
    fun diff_listsOnlyDifferences_andBestMatchNeedsTheThreshold() {
        val v = vm()
        val same = candidate.copy(title = "Koibito", album = "Old album", year = 2019, trackNumber = 2, genre = "Pop", artist = "Tokyo", coverUrl = null, coverUrlLarge = null)
        assertTrue(candidateDiff(v.state.value.form, same).isEmpty())
        assertEquals(listOf(TITLE), candidateDiff(v.state.value.form, same.copy(title = "x")).map { it.field })

        assertTrue(isBestMatch(listOf(candidate, same), candidate))
        assertFalse(isBestMatch(listOf(candidate, same), same))
        assertFalse(isBestMatch(listOf(candidate.copy(score = MatchScorer.DEFAULT_THRESHOLD - 1)), candidate.copy(score = MatchScorer.DEFAULT_THRESHOLD - 1)))
    }

    private fun kotlinx.coroutines.CoroutineScope.launchCollect(v: MetadataEditorViewModel, into: MutableList<String>) =
        launch { v.messages.collect { into += it } }
}
