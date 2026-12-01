package com.juandev.otobit.presentation.screens.metadata

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.metadata.MatchScorer
import com.juandev.otobit.core.metadata.MetadataCandidate
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.ArtistImageSource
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

const val COVER_DOWNLOAD_ERROR = "Couldn't download the cover"
const val SAVED_MESSAGE = "Saved"
const val APPLIED_MESSAGE = "Metadata applied"
const val RESET_MESSAGE = "Back to the file's tags"

data class EditorUiState(
    val song: SongData? = null,
    val form: EditorForm = EditorForm(),
    /** Effective cover: the overlay's, else the song's own. */
    val cover: String? = null,
    val query: String = "",
    val search: SearchState = SearchState.Idle,
    val selected: MetadataCandidate? = null,
    val checked: Set<MetadataField> = emptySet(),
    val applying: Boolean = false,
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
        )
        _state.update {
            it.copy(song = song, form = EditorForm.of(values, overlay), cover = coverOverride ?: baseCover, query = values.title)
        }
    }

    fun edit(field: MetadataField, text: String) = _state.update { it.copy(form = it.form.edit(field, text)) }

    fun toggleLock(field: MetadataField) = _state.update { it.copy(form = it.form.toggleLock(field)) }

    fun setQuery(text: String) = _state.update { it.copy(query = text) }

    fun save() {
        val form = _state.value.form
        if (!form.dirty) return
        viewModelScope.launch {
            try {
                if (form.changed.isNotEmpty()) metadata.save(form.patch(songId), manual = true)
                if (form.locked != form.lockedAfterManualSave) metadata.setLockedFields(songId, form.locked)
                _state.update { it.copy(form = it.form.saved()) }
                _messages.trySend(SAVED_MESSAGE)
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
        _state.update { it.copy(search = SearchState.Searching, selected = null) }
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

    fun select(candidate: MetadataCandidate?) = _state.update { s ->
        s.copy(selected = candidate, checked = candidate?.let { defaultChecked(candidateDiff(s.form, it)) }.orEmpty())
    }

    fun toggleChecked(field: MetadataField) = _state.update { it.copy(checked = toggleChecked(it.checked, it.diff, field)) }

    /** Applies the checked fields of the selected candidate; [all] applies every unlocked field instead. */
    fun apply(all: Boolean = false, onDone: () -> Unit = {}) {
        val s = _state.value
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

    /** A cover picked from the gallery, already copied to [file] (deleted afterwards). */
    fun setCover(file: File) {
        viewModelScope.launch {
            try {
                metadata.setCoverFromFile(songId, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.trySend(IMAGE_ERROR_MESSAGE)
            } finally {
                file.delete()
            }
        }
    }

    fun coverPickFailed() { _messages.trySend(IMAGE_ERROR_MESSAGE) }
}
