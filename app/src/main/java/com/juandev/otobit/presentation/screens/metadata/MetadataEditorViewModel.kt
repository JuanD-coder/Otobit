package com.juandev.otobit.presentation.screens.metadata

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.core.metadata.MetadataIds
import com.juandev.otobit.domain.repository.AudioRecognizer
import com.juandev.otobit.domain.repository.RecognitionResult
import com.juandev.otobit.domain.repository.RecordingMatch
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.ArtistImageSource
import com.juandev.otobit.core.metadata.CoverOption
import com.juandev.otobit.domain.repository.CoverCatalog
import com.juandev.otobit.domain.repository.CoverDownloader
import com.juandev.otobit.domain.repository.MetadataRepository
import com.juandev.otobit.domain.repository.MetadataSearchRepository
import com.juandev.otobit.domain.repository.SongRepository
import com.juandev.otobit.presentation.ui.components.IMAGE_ERROR_MESSAGE
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import javax.inject.Inject

private const val MAX_RECOGNIZED = 3

const val COVER_DOWNLOAD_ERROR = "Couldn't download the cover"
const val SAVED_MESSAGE = "Saved"
const val APPLIED_MESSAGE = "Metadata applied"
const val COVER_APPLIED_MESSAGE = "Cover applied"
const val FILE_COVER_MESSAGE = "Back to the file's cover"
const val RESET_MESSAGE = "Back to the file's tags"

data class EditorUiState(
    val song: SongData? = null,
    val form: EditorForm = EditorForm(),
    /** Effective cover: the overlay's, else the song's own. */
    val cover: String? = null,
    val query: String = "",
    val search: SearchState = SearchState.Idle,
    val names: NamesState = NamesState.Idle,
    /** The title [names] were looked up for: the way back from them. */
    val namedTitle: String = "",
    val recognition: RecognitionState = RecognitionState.Idle,
    val selected: MetadataCandidate? = null,
    val checked: Set<MetadataField> = emptySet(),
    val applying: Boolean = false,
    /** The selected candidate's full details are being fetched. */
    val enriching: Boolean = false,
    /** Enrichment failed (offline): the diff shows the search-level data only. */
    val enrichFailed: Boolean = false,
    val picker: PickerState? = null,
    /** The song has its own cover (overlay) over the file's. */
    val hasCoverOverride: Boolean = false,
) {
    val diff: List<DiffRow> get() = selected?.let { candidateDiff(form, it) }.orEmpty()
}

/** Whether [candidate] is a confident match: the first result that passes the scorer's threshold. */
fun isBestMatch(candidates: List<MetadataCandidate>, candidate: MetadataCandidate): Boolean =
    candidates.firstOrNull() === candidate && candidate.score >= MatchScorer.DEFAULT_THRESHOLD

@HiltViewModel
class MetadataEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val songs: SongRepository,
    private val metadata: MetadataRepository,
    private val searchRepository: MetadataSearchRepository,
    private val covers: CoverDownloader,
    private val catalog: CoverCatalog,
    private val recognizer: AudioRecognizer,
    artistImages: ArtistImageSource,
) : ViewModel() {

    private val songId: Long = savedStateHandle["songId"] ?: -1L

    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** The song's own artwork; the overlay's cover (if any) is shown over it. */
    private var baseCover: String? = null
    private var coverOverride: String? = null
    private var searchJob: Job? = null
    private var namesJob: Job? = null
    private var recognizeJob: Job? = null
    private var enrichJob: Job? = null
    private var pickerJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val artistImage: StateFlow<String?> = _state.map { it.form.current.artist.trim() }.distinctUntilChanged()
        .flatMapLatest { name -> if (name.isEmpty()) kotlinx.coroutines.flow.flowOf(null) else artistImages.observeImage(name) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            metadata.observeOverlay(songId).collect { overlay ->
                coverOverride = overlay?.coverPath
                // The cover lock is set by the cover itself (a manual or applied cover), not by the form.
                val coverLocked = overlay?.lockedFields?.contains(MetadataField.COVER) == true
                fun Set<MetadataField>.withCover() = if (coverLocked) this + MetadataField.COVER else this - MetadataField.COVER
                _state.update {
                    it.copy(
                        cover = coverOverride ?: baseCover,
                        hasCoverOverride = coverOverride != null,
                        form = it.form.copy(locked = it.form.locked.withCover(), savedLocked = it.form.savedLocked.withCover()),
                    )
                }
            }
        }
    }

    private suspend fun load() {
        val song = songs.getSongDataById(songId) ?: return
        val overlay = metadata.observeOverlay(songId).first()
        baseCover = song.artworkImgUri
        val values = FormValues(
            title = song.title,
            artist = song.knownArtist.orEmpty(),
            album = song.album,
            albumArtist = song.albumArtist.orEmpty(),
            year = song.year?.toString().orEmpty(),
            track = song.trackNumber?.toString().orEmpty(),
            disc = overlay?.discNumber?.toString().orEmpty(),
            genre = song.genre.orEmpty(),
            language = overlay?.language.orEmpty(),
        )
        _state.update {
            it.copy(song = song, form = EditorForm.of(values, overlay), cover = coverOverride ?: baseCover, query = values.title)
        }
    }

    fun edit(field: MetadataField, text: String) = _state.update { it.copy(form = it.form.edit(field, text)) }

    fun toggleLock(field: MetadataField) = _state.update { it.copy(form = it.form.toggleLock(field)) }

    /** A title typed by hand is another search: the names found for the one before no longer apply. */
    fun setQuery(text: String) {
        namesJob?.cancel()
        _state.update { it.copy(query = text, names = NamesState.Idle) }
    }

    /** Looks up what the song may be called in Japanese. */
    fun findNames() {
        val s = _state.value
        val query = s.query.trim()
        if (query.isEmpty()) return
        namesJob?.cancel()
        _state.update { it.copy(names = NamesState.Searching, namedTitle = query) }
        namesJob = viewModelScope.launch {
            val result = try {
                val found = searchRepository.japaneseTitles(query, s.form.current.artist.trim().ifEmpty { null }, s.song?.duration?.toLong())
                if (found.isEmpty()) NamesState.None else NamesState.Found(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                NamesState.Offline
            }
            _state.update { it.copy(names = result) }
        }
    }

    /** Searches by another name of the song; the names found stay to choose from. */
    fun searchAs(name: String) {
        _state.update { it.copy(query = name) }
        search()
    }

    /** Saves the edits to the overlay; [onSaved] runs once they are stored (at once when there is nothing to save). */
    fun save(onSaved: () -> Unit = {}) {
        val form = _state.value.form
        if (!form.dirty) { onSaved(); return }
        viewModelScope.launch {
            try {
                if (form.changed.isNotEmpty()) metadata.save(form.patch(songId), manual = true)
                if (form.locked != form.lockedAfterManualSave) metadata.setLockedFields(songId, form.locked)
                _state.update { it.copy(form = it.form.saved()) }
                _messages.trySend(SAVED_MESSAGE)
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.trySend("Couldn't save")
            }
        }
    }

    fun reset() {
        viewModelScope.launch {
            metadata.reset(songId)
            load()
            _state.update { it.copy(selected = null, checked = emptySet()) }
            _messages.trySend(RESET_MESSAGE)
        }
    }

    fun search() {
        val s = _state.value
        val query = s.query.trim()
        if (query.isEmpty()) return
        searchJob?.cancel()
        recognizeJob?.cancel()
        _state.update { it.copy(search = SearchState.Searching, selected = null, recognition = RecognitionState.Idle) }
        searchJob = viewModelScope.launch {
            val result = try {
                val found = searchRepository.search(
                    query, s.form.current.artist.trim().ifEmpty { null }, s.form.current.album.trim().ifEmpty { null },
                    s.song?.duration?.toLong(),
                )
                if (found.isEmpty()) SearchState.NoResults else SearchState.Results(found)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                SearchState.Offline
            }
            _state.update { it.copy(search = result) }
        }
    }

    /** Recognizes the song from its audio; the matches become search results (candidates of the recognized recordings). */
    fun recognize() {
        val song = _state.value.song ?: return
        searchJob?.cancel()
        recognizeJob?.cancel()
        _state.update { it.copy(recognition = RecognitionState.Listening, selected = null) }
        recognizeJob = viewModelScope.launch {
            val result = try {
                recognizer.recognize(song.uri, song.duration.toLong())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RecognitionResult.Failed(e.message ?: "Recognition failed")
            }
            val next = when (result) {
                RecognitionResult.NotFound -> RecognitionState.NotFound
                RecognitionResult.NoKey -> RecognitionState.NoKey
                RecognitionResult.InvalidKey -> RecognitionState.InvalidKey
                RecognitionResult.Offline -> RecognitionState.Offline
                is RecognitionResult.Failed -> RecognitionState.Failed(result.message)
                is RecognitionResult.Found -> {
                    val found = recognizedCandidates(result.matches)
                    when {
                        found == null -> RecognitionState.Offline
                        found.isEmpty() -> RecognitionState.NotFound
                        else -> {
                            _state.update { it.copy(search = SearchState.Results(found)) }
                            RecognitionState.Idle
                        }
                    }
                }
            }
            _state.update { it.copy(recognition = next) }
        }
    }

    /** Stops a recognition in flight (the sheet was left or the user cancelled). */
    fun cancelRecognition() {
        recognizeJob?.cancel()
        _state.update { it.copy(recognition = RecognitionState.Idle) }
    }

    /**
     * Candidates of the best [MAX_RECOGNIZED] matches, scored by the recognizer's confidence, best first. A match whose
     * lookup finds nothing still offers its own title and artist. Null when every lookup failed for lack of a connection.
     */
    private suspend fun recognizedCandidates(matches: List<RecordingMatch>): List<MetadataCandidate>? {
        var failures = 0
        val found = matches.take(MAX_RECOGNIZED).flatMap { m ->
            val score = m.score * 100
            val looked = try {
                searchRepository.recordingCandidates(m.recordingId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                failures++
                null
            }
            // A failed lookup adds nothing; a lookup that found nothing falls back to what the recognizer said.
            (looked?.ifEmpty { ownCandidate(m) } ?: emptyList()).map { it.copy(score = score) }
        }
        return if (failures > 0 && found.isEmpty()) null else found.sortedByDescending { it.score }
    }

    private fun ownCandidate(m: RecordingMatch) =
        listOfNotNull(m.title?.let { MetadataCandidate(it, m.artist.orEmpty(), m.album.orEmpty(), ids = MetadataIds(recording = m.recordingId)) })

    fun select(candidate: MetadataCandidate?) {
        enrichJob?.cancel()
        _state.update { s ->
            s.copy(
                selected = candidate, checked = candidate?.let { defaultChecked(candidateDiff(s.form, it)) }.orEmpty(),
                enriching = candidate != null && !candidate.enriched, enrichFailed = false,
            )
        }
        if (candidate == null || candidate.enriched) return
        enrichJob = viewModelScope.launch {
            var failed = false
            val full = try {
                searchRepository.enrich(candidate)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                failed = true
                candidate
            }
            _state.update { s ->
                if (s.selected !== candidate) return@update s
                val had = s.diff.mapTo(hashSetOf()) { it.field }
                val next = s.copy(selected = full)
                // Rows the details added start checked; what the user toggled meanwhile stays as it is.
                next.copy(checked = s.checked + defaultChecked(next.diff).filter { it !in had }, enriching = false, enrichFailed = failed)
            }
        }
    }

    fun toggleChecked(field: MetadataField) = _state.update { it.copy(checked = toggleChecked(it.checked, it.diff, field)) }

    /** Applies the checked fields of the selected candidate; [all] applies every unlocked field instead. */
    fun apply(all: Boolean = false, onDone: () -> Unit = {}) {
        val s = _state.value
        if (s.enriching) { // apply the full details, not the search-level ones
            viewModelScope.launch { enrichJob?.join(); apply(all, onDone) }
            return
        }
        val candidate = s.selected ?: return
        val fields = (if (all) defaultChecked(s.diff) else s.checked) - s.form.locked
        if (fields.isEmpty() || s.applying) return
        _state.update { it.copy(applying = true) }
        viewModelScope.launch {
            try {
                metadata.save(candidatePatch(songId, candidate, fields - MetadataField.COVER), manual = false)
                _state.update { it.copy(form = it.form.applied(candidate, fields - MetadataField.COVER)) }
                var ok = true
                if (MetadataField.COVER in fields) ok = downloadCover(candidate)
                if (ok) _messages.trySend(APPLIED_MESSAGE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.trySend("Couldn't apply the metadata")
            } finally {
                _state.update { it.copy(applying = false, selected = null, checked = emptySet()) }
                onDone()
            }
        }
    }

    /** False (with a message) when the cover could not be fetched or stored; the saved text fields stay. */
    private suspend fun downloadCover(candidate: MetadataCandidate): Boolean {
        val urls = listOfNotNull(candidate.coverUrlLarge, candidate.coverUrl).distinct()
        var file: File? = null
        for (url in urls) {
            try { file = covers.download(url); break } catch (e: IOException) { /* try the next size */ }
        }
        if (file == null) { _messages.trySend(COVER_DOWNLOAD_ERROR); return false }
        return try {
            metadata.setCoverFromFile(songId, file)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _messages.trySend(COVER_DOWNLOAD_ERROR); false
        } finally {
            file.delete()
        }
    }

    /** A cover picked from the gallery, already copied to [file] (deleted afterwards). Follows the picker's album toggle. */
    fun setCover(file: File) {
        val whole = _state.value.picker?.wholeAlbum == true
        viewModelScope.launch {
            try {
                val stored = storeCover(file, whole)
                if (stored.first == 0) _messages.trySend(IMAGE_ERROR_MESSAGE) else _messages.trySend(coverMessage(stored))
                if (stored.first > 0) closePicker()
            } finally {
                file.delete()
            }
        }
    }

    /** Copies [file] as the cover of this song, or of every song of its album; returns (stored, wanted). */
    private suspend fun storeCover(file: File, wholeAlbum: Boolean): Pair<Int, Int> {
        val ids = if (wholeAlbum) albumSongIds() else listOf(songId)
        var stored = 0
        for (id in ids) {
            try {
                metadata.setCoverFromFile(id, file)
                stored++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) { /* keep going: one song failing must not leave the rest uncovered */ }
        }
        return stored to ids.size
    }

    private fun coverMessage(stored: Pair<Int, Int>) = when {
        stored.second == 1 -> COVER_APPLIED_MESSAGE
        stored.first == stored.second -> "Cover applied to ${stored.first} songs"
        else -> "Cover applied to ${stored.first} of ${stored.second} songs"
    }

    /** This song plus the other songs of its album (the song alone without an album). */
    private suspend fun albumSongIds(): List<Long> {
        val song = _state.value.song ?: return listOf(songId)
        if (song.albumId == 0L) return listOf(songId)
        return (listOf(songId) + songs.observeSongsByAlbum(song.albumId).first().map { it.id }).distinct()
    }

    // --- cover picker -----------------------------------------------------------------------------

    fun openPicker() {
        if (_state.value.song == null) return
        pickerJob?.cancel()
        _state.update { it.copy(picker = PickerState()) }
        pickerJob = viewModelScope.launch {
            val ids = albumSongIds()
            _state.update { it.copy(picker = it.picker?.copy(albumSongs = ids.size, wholeAlbum = ids.size > 1)) }
            loadTiles()
        }
    }

    fun retryPicker() {
        pickerJob?.cancel()
        _state.update { s -> s.copy(picker = s.picker?.copy(tiles = CoverTiles.Loading)) }
        pickerJob = viewModelScope.launch { loadTiles() }
    }

    /** The current search's candidates when there are some; otherwise a search of its own (a failure leaves none). */
    private suspend fun loadTiles() {
        val s = _state.value
        val title = s.form.current.title.trim()
        val artist = s.form.current.artist.trim().ifEmpty { null }
        val album = s.form.current.album.trim().ifEmpty { null }
        var failed = false
        val candidates = (s.search as? SearchState.Results)?.candidates ?: try {
            searchRepository.search(title, artist, album, s.song?.duration?.toLong())
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            failed = true
            emptyList()
        }
        val options = try {
            catalog.options(candidates, title, artist, album)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            failed = true
            emptyList<CoverOption>()
        }
        val tiles = when {
            options.isNotEmpty() -> CoverTiles.Ready(options)
            failed -> CoverTiles.Offline
            else -> CoverTiles.Empty
        }
        _state.update { it.copy(picker = it.picker?.copy(tiles = tiles)) }
    }

    fun closePicker() {
        pickerJob?.cancel()
        _state.update { it.copy(picker = null) }
    }

    fun previewCover(option: CoverOption?) = _state.update { s -> s.copy(picker = s.picker?.copy(selected = option)) }

    fun setWholeAlbum(on: Boolean) = _state.update { s -> s.copy(picker = s.picker?.copy(wholeAlbum = on)) }

    /** Downloads the previewed cover once (largest size, else the thumbnail) and sets it; a failure keeps the picker open. */
    fun applyPickedCover() {
        val picker = _state.value.picker ?: return
        val option = picker.selected ?: return
        if (picker.applying) return
        _state.update { it.copy(picker = it.picker?.copy(applying = true)) }
        viewModelScope.launch {
            var file: File? = null
            try {
                for (url in listOf(option.fullUrl, option.url).distinct()) {
                    try { file = covers.download(url); break } catch (e: IOException) { /* try the smaller one */ }
                }
                if (file == null) { _messages.trySend(COVER_DOWNLOAD_ERROR); return@launch }
                val stored = storeCover(file, picker.wholeAlbum)
                if (stored.first == 0) { _messages.trySend(COVER_DOWNLOAD_ERROR); return@launch }
                _messages.trySend(coverMessage(stored))
                _state.update { it.copy(picker = null) }
            } finally {
                file?.delete()
                _state.update { s -> s.copy(picker = s.picker?.copy(applying = false)) }
            }
        }
    }

    /** Removes only this song's cover override; the file's own cover shows again. */
    fun useFileCover() {
        viewModelScope.launch {
            try {
                metadata.clearCover(songId)
                // The song loaded with the override on already carries it as its artwork: ask for the file's own again.
                songs.getSongDataById(songId)?.let { fresh ->
                    baseCover = fresh.artworkImgUri
                    _state.update { it.copy(cover = coverOverride ?: baseCover) }
                }
                _state.update { it.copy(picker = null) }
                _messages.trySend(FILE_COVER_MESSAGE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.trySend("Couldn't change the cover")
            }
        }
    }

    fun coverPickFailed() { _messages.trySend(IMAGE_ERROR_MESSAGE) }
}
