package com.juandev.otobit.presentation

import com.juandev.otobit.presentation.screens.metadata.NamesState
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
import com.juandev.otobit.core.metadata.CoverOption
import com.juandev.otobit.presentation.screens.metadata.CoverTiles
import com.juandev.otobit.presentation.screens.metadata.COVER_DOWNLOAD_ERROR
import com.juandev.otobit.presentation.screens.metadata.defaultChecked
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
    private val catalog = FakeCoverCatalog()
    private val recognizer = FakeAudioRecognizer()
    private val songsRepo = FakeSongRepository()

    private fun vm(overlay: MetadataOverlay? = null, album: List<SongData> = emptyList(), base: SongData = file): MetadataEditorViewModel {
        val songs = songsRepo.apply { stored.value = listOf(base) + album }
        overlay?.let { metadata.overlays.value = mapOf(it.songId to it) }
        return MetadataEditorViewModel(SavedStateHandle(mapOf("songId" to 5L)), songs, metadata, search, covers, catalog, recognizer) { flowOf(null) }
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
    fun theJapaneseName_isOffered_andSearchesWhenChosen() {
        val v = vm()
        val gate = CompletableDeferred<Unit>().also { search.gate = it }
        search.names = listOf("恋人へ", "恋人")
        v.findNames()
        assertEquals(NamesState.Searching, v.state.value.names)
        gate.complete(Unit)
        assertEquals(NamesState.Found(listOf("恋人へ", "恋人")), v.state.value.names)
        assertEquals(listOf<Any?>("Koibito", "Tokyo", 200_000L), search.nameQueries.single())

        search.result = listOf(candidate)
        v.searchAs("恋人へ")
        assertEquals("恋人へ", v.state.value.query)
        assertEquals("恋人へ", search.queries.single().first())
        assertEquals(NamesState.Found(listOf("恋人へ", "恋人")), v.state.value.names) // the others stay at hand
        v.searchAs("Koibito") // and so does the way back
        assertEquals("Koibito", v.state.value.query)
        assertEquals("Koibito", v.state.value.form.current.title) // the song itself is not renamed by searching
    }

    @Test
    fun theJapaneseName_unknownOrOffline_saysSo_andATypedTitleStartsOver() {
        val v = vm()
        v.findNames()
        assertEquals(NamesState.None, v.state.value.names)
        search.namesError = IOException("offline")
        v.findNames()
        assertEquals(NamesState.Offline, v.state.value.names)
        v.setQuery("Other")
        assertEquals(NamesState.Idle, v.state.value.names)
        v.setQuery(" "); v.findNames()
        assertEquals(2, search.nameQueries.size)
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

    // --- cover picker ---------------------------------------------------------------------------

    private val option = CoverOption("https://c/500", "https://c/1200", "caa", 1200, "Album")
    private val other = CoverOption("https://d/big", "https://d/xl", "deezer", 1000, "Other")
    private val sibling = file.copy(id = 6, albumId = 3, displayName = "b.mp3", data = "/m/b.mp3", uri = "content://6")
    private val inAlbum = file.copy(albumId = 3)

    private fun pickerVm() = vm(album = listOf(sibling), base = inAlbum)

    @Test
    fun picker_states_loading_tiles_empty_offline() {
        val v = vm()
        val gate = CompletableDeferred<Unit>().also { catalog.gate = it }
        catalog.result = listOf(option, other)
        search.result = listOf(candidate)
        v.openPicker()
        assertEquals(CoverTiles.Loading, v.state.value.picker!!.tiles)
        gate.complete(Unit)
        assertEquals(CoverTiles.Ready(listOf(option, other)), v.state.value.picker!!.tiles)
        assertEquals(listOf(candidate), catalog.calls.single()[0])
        assertEquals(listOf<Any?>("Koibito", "Tokyo", "Old album"), catalog.calls.single().drop(1))

        catalog.result = emptyList()
        v.openPicker()
        assertEquals(CoverTiles.Empty, v.state.value.picker!!.tiles)

        catalog.error = IOException("offline"); search.error = IOException("offline")
        v.openPicker()
        assertEquals(CoverTiles.Offline, v.state.value.picker!!.tiles)

        v.closePicker()
        assertNull(v.state.value.picker)
    }

    @Test
    fun picker_reusesTheCandidatesOfTheSearchInsteadOfSearchingAgain() {
        val v = vm()
        search.result = listOf(candidate)
        v.search()
        catalog.result = listOf(option)
        v.openPicker()
        assertEquals(1, search.queries.size)
        assertEquals(listOf(candidate), catalog.calls.single()[0])
    }

    @Test
    fun picker_aFailedSearchStillShowsTheOnlineCovers() {
        val v = vm()
        search.error = IOException("offline")
        catalog.result = listOf(other)
        v.openPicker()
        assertEquals(CoverTiles.Ready(listOf(other)), v.state.value.picker!!.tiles)
        assertTrue(catalog.calls.single()[0] == emptyList<MetadataCandidate>())
    }

    @Test
    fun picker_wholeAlbumIsOnlyDefaultWhenTheAlbumHasOtherSongs() {
        val alone = vm()
        alone.openPicker()
        assertEquals(1, alone.state.value.picker!!.albumSongs)
        assertFalse(alone.state.value.picker!!.wholeAlbum)

        val album = pickerVm()
        album.openPicker()
        assertEquals(2, album.state.value.picker!!.albumSongs)
        assertTrue(album.state.value.picker!!.wholeAlbum)
        album.setWholeAlbum(false)
        assertFalse(album.state.value.picker!!.wholeAlbum)
    }

    @Test
    fun applyCover_wholeAlbum_downloadsOnce_andSetsItOnEverySongOfTheAlbum() {
        val v = pickerVm()
        v.openPicker()
        v.previewCover(option)
        v.applyPickedCover()

        assertEquals(listOf("https://c/1200"), covers.urls)
        assertEquals(listOf(5L, 6L), metadata.covers.map { it.first })
        assertEquals(1, metadata.covers.map { it.second }.distinct().size)
        assertNull(v.state.value.picker)
        assertEquals("/covers/5-1.jpg", v.state.value.cover)
        assertTrue(COVER in metadata.overlays.value.getValue(5).lockedFields)
    }

    @Test
    fun applyCover_singleSong_onlyTouchesThatSong_andFallsBackToTheSmallUrl() {
        val v = pickerVm()
        v.openPicker()
        v.setWholeAlbum(false)
        covers.failUrls = setOf("https://c/1200")
        v.previewCover(option)
        v.applyPickedCover()

        assertEquals(listOf("https://c/1200", "https://c/500"), covers.urls)
        assertEquals(listOf(5L), metadata.covers.map { it.first })
    }

    @Test
    fun applyCover_downloadFailure_keepsThePickerOpen_andTellsTheUser() {
        val v = vm()
        covers.failAll = true
        val messages = mutableListOf<String>()
        val job = kotlinx.coroutines.CoroutineScope(UnconfinedTestDispatcher()).launchCollect(v, messages)
        v.openPicker(); v.previewCover(option)
        v.applyPickedCover()
        job.cancel()

        assertEquals(listOf(COVER_DOWNLOAD_ERROR), messages)
        assertTrue(metadata.covers.isEmpty())
        assertNotNull(v.state.value.picker)
        assertFalse(v.state.value.picker!!.applying)
    }

    @Test
    fun galleryCover_followsTheAlbumToggle_andClosesThePicker() {
        val v = pickerVm()
        v.openPicker()
        v.setCover(java.io.File.createTempFile("gal", ".img"))
        assertEquals(listOf(5L, 6L), metadata.covers.map { it.first })
        assertNull(v.state.value.picker)

        metadata.covers.clear()
        v.setCover(java.io.File.createTempFile("gal", ".img")) // picker closed: just this song
        assertEquals(listOf(5L), metadata.covers.map { it.first })
    }

    @Test
    fun useFileCover_clearsOnlyThisSongsOverride_andShowsTheFilesCoverAgain() {
        // The library already applies the overlay, so a song opened with an override reports it as its artwork.
        val v = vm(MetadataOverlay(5, title = "Mine", coverPath = "/covers/5-1.jpg", lockedFields = setOf(TITLE, COVER)), base = file.copy(artworkImgUri = "/covers/5-1.jpg"))
        assertTrue(v.state.value.hasCoverOverride)
        assertEquals("/covers/5-1.jpg", v.state.value.cover)
        v.openPicker()

        songsRepo.stored.value = listOf(file) // what the library reports once the override is gone
        v.useFileCover()

        assertEquals(listOf(5L), metadata.clears)
        assertEquals("content://art/5", v.state.value.cover)
        assertFalse(v.state.value.hasCoverOverride)
        assertEquals(setOf(TITLE), v.state.value.form.locked)
        assertNull(v.state.value.picker)
    }

    @Test
    fun aCandidateWithoutACover_showsADisabledUncheckedCoverRow() {
        val v = vm()
        val none = candidate.copy(coverUrl = null, coverUrlLarge = null, coverUnavailable = true)
        v.select(none)
        val row = v.state.value.diff.single { it.field == COVER }
        assertTrue(row.unavailable)
        assertEquals("No cover", row.candidate)
        assertTrue(COVER !in v.state.value.checked)
        v.toggleChecked(COVER)
        assertTrue(COVER !in v.state.value.checked)
        assertTrue(COVER !in defaultChecked(v.state.value.diff))

        v.apply(all = true)
        assertTrue(covers.urls.isEmpty())
        assertEquals("恋人と雨雲", v.state.value.form.current.title)
    }

    private val full = candidate.copy(albumArtist = "東京", discNumber = 1, totalTracks = 10, totalDiscs = 1, label = "Lbl", releaseType = "Album", enriched = true)

    @Test
    fun diffOfAnEnrichedCandidate_listsEveryDifferingField() {
        val v = vm()
        v.select(full)
        val fields = v.state.value.diff.map { it.field }
        assertEquals(listOf(TITLE, com.juandev.otobit.domain.model.MetadataField.ARTIST, ALBUM, com.juandev.otobit.domain.model.MetadataField.ALBUM_ARTIST, YEAR,
            com.juandev.otobit.domain.model.MetadataField.TRACK, com.juandev.otobit.domain.model.MetadataField.DISC, GENRE, com.juandev.otobit.domain.model.MetadataField.LANGUAGE, COVER), fields)
    }

    @Test
    fun selecting_showsEnrichingThenTheEnrichedDiff_andNewRowsAreChecked() {
        search.enrichGate = CompletableDeferred()
        val v = vm()
        v.select(candidate)
        assertTrue(v.state.value.enriching)
        assertFalse(com.juandev.otobit.domain.model.MetadataField.DISC in v.state.value.diff.map { it.field })
        v.toggleChecked(GENRE) // a choice made meanwhile survives

        search.enrichment = { full }
        search.enrichGate!!.complete(Unit)

        assertFalse(v.state.value.enriching); assertFalse(v.state.value.enrichFailed)
        assertTrue(com.juandev.otobit.domain.model.MetadataField.DISC in v.state.value.diff.map { it.field })
        assertTrue(com.juandev.otobit.domain.model.MetadataField.DISC in v.state.value.checked)
        assertFalse(GENRE in v.state.value.checked)
        assertEquals(listOf(candidate), search.enriched)
    }

    @Test
    fun enrichmentFailure_fallsBackToTheSearchDataWithANote() {
        search.enrichError = IOException("offline")
        val v = vm()
        v.select(candidate)
        assertFalse(v.state.value.enriching)
        assertTrue(v.state.value.enrichFailed)
        assertEquals(candidate, v.state.value.selected)
        assertTrue(GENRE in v.state.value.checked)
        v.apply(all = true)
        assertEquals("Rock", metadata.overlays.value.getValue(5).genre)
    }

    @Test
    fun applyAll_whileEnriching_waitsAndAppliesTheEnrichedValues() {
        search.enrichGate = CompletableDeferred()
        search.enrichment = { full }
        val v = vm()
        v.select(candidate)

        v.apply(all = true)
        assertTrue(metadata.saves.isEmpty())

        search.enrichGate!!.complete(Unit)

        val patch = metadata.saves.first().first
        assertEquals(1, patch.discNumber)
        assertEquals("東京", patch.albumArtist)
        assertFalse(v.state.value.applying)
    }

    @Test
    fun goingBack_cancelsTheEnrichment() {
        search.enrichGate = CompletableDeferred()
        val v = vm()
        v.select(candidate)
        v.select(null)
        assertFalse(v.state.value.enriching)
        search.enrichment = { full }
        search.enrichGate!!.complete(Unit)
        assertNull(v.state.value.selected)
    }

    private fun kotlinx.coroutines.CoroutineScope.launchCollect(v: MetadataEditorViewModel, into: MutableList<String>) =
        launch { v.messages.collect { into += it } }

    // --- Audio recognition ---

    private fun match(id: String, score: Double) = com.juandev.otobit.domain.repository.RecordingMatch(id, score, "Koibito", "Tokyo", null)

    @Test fun recognitionOutcomesThatFoundNothingEachHaveTheirState() {
        val cases = mapOf(
            com.juandev.otobit.domain.repository.RecognitionResult.NotFound to com.juandev.otobit.presentation.screens.metadata.RecognitionState.NotFound,
            com.juandev.otobit.domain.repository.RecognitionResult.NoKey to com.juandev.otobit.presentation.screens.metadata.RecognitionState.NoKey,
            com.juandev.otobit.domain.repository.RecognitionResult.InvalidKey to com.juandev.otobit.presentation.screens.metadata.RecognitionState.InvalidKey,
            com.juandev.otobit.domain.repository.RecognitionResult.Offline to com.juandev.otobit.presentation.screens.metadata.RecognitionState.Offline,
            com.juandev.otobit.domain.repository.RecognitionResult.Failed("boom") to com.juandev.otobit.presentation.screens.metadata.RecognitionState.Failed("boom"),
        )
        for ((result, expected) in cases) {
            recognizer.result = result
            val vm = vm()
            vm.recognize()
            assertEquals(expected, vm.state.value.recognition)
            assertEquals(listOf("content://5" to 200_000L), recognizer.calls.takeLast(1))
        }
    }

    @Test fun aThrowingRecognizerIsAFailedState() {
        recognizer.error = IllegalStateException("no codec")
        val vm = vm()
        vm.recognize()
        assertEquals(com.juandev.otobit.presentation.screens.metadata.RecognitionState.Failed("no codec"), vm.state.value.recognition)
    }

    @Test fun listeningWhileInFlightAndCancelStopsIt() {
        recognizer.gate = CompletableDeferred()
        val vm = vm()
        vm.recognize()
        assertEquals(com.juandev.otobit.presentation.screens.metadata.RecognitionState.Listening, vm.state.value.recognition)
        vm.cancelRecognition()
        assertTrue(recognizer.cancelled)
        assertEquals(com.juandev.otobit.presentation.screens.metadata.RecognitionState.Idle, vm.state.value.recognition)
    }

    @Test fun foundMatchesBecomeCandidatesFromTheRecordingLookupScoredByConfidenceBestFirst() {
        search.recordings = mapOf("r1" to listOf(candidate.copy(title = "One", album = "A")), "r2" to listOf(candidate.copy(title = "Two"), candidate.copy(title = "Two b")))
        recognizer.result = com.juandev.otobit.domain.repository.RecognitionResult.Found(listOf(match("r1", 0.95), match("r2", 0.6)))
        val vm = vm()
        vm.recognize()
        val results = (vm.state.value.search as SearchState.Results).candidates
        assertEquals(listOf("One", "Two", "Two b"), results.map { it.title })
        assertEquals(listOf(95.0, 60.0, 60.0), results.map { it.score })
        assertEquals(com.juandev.otobit.presentation.screens.metadata.RecognitionState.Idle, vm.state.value.recognition)
        // the same apply flow as a text result
        vm.select(results.first())
        assertEquals(results.first(), vm.state.value.selected)
    }

    @Test fun aMatchWhoseLookupFindsNothingStillOffersItsOwnTitleAndArtist() {
        recognizer.result = com.juandev.otobit.domain.repository.RecognitionResult.Found(listOf(match("gone", 0.8)))
        val vm = vm()
        vm.recognize()
        val only = (vm.state.value.search as SearchState.Results).candidates.single()
        assertEquals("Koibito", only.title)
        assertEquals("gone", only.ids.recording)
    }

    @Test fun lookupsAllFailingOfflineIsOfflineAndOneFailingKeepsTheOthers() {
        search.lookupErrors = mapOf("r1" to IOException("x"), "r2" to IOException("x"))
        recognizer.result = com.juandev.otobit.domain.repository.RecognitionResult.Found(listOf(match("r1", 0.9), match("r2", 0.8)))
        val a = vm()
        a.recognize()
        assertEquals(com.juandev.otobit.presentation.screens.metadata.RecognitionState.Offline, a.state.value.recognition)
        search.lookupErrors = mapOf("r1" to IOException("x"))
        search.recordings = mapOf("r2" to listOf(candidate.copy(title = "Two")))
        val b = vm()
        b.recognize()
        assertEquals(listOf("Two"), (b.state.value.search as SearchState.Results).candidates.map { it.title })
    }

    @Test fun onlyTheBestThreeMatchesAreLookedUp() {
        recognizer.result = com.juandev.otobit.domain.repository.RecognitionResult.Found((1..6).map { match("r$it", 0.9) })
        vm().recognize()
        assertEquals(listOf("r1", "r2", "r3"), search.lookups)
    }

    @Test fun aTextSearchClearsARecognitionState() {
        recognizer.result = com.juandev.otobit.domain.repository.RecognitionResult.NotFound
        val vm = vm()
        vm.recognize()
        vm.search()
        assertEquals(com.juandev.otobit.presentation.screens.metadata.RecognitionState.Idle, vm.state.value.recognition)
    }
}
