package com.juandev.otobit.presentation.screens.metadata

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.repository.MetadataRepository
import com.juandev.otobit.domain.repository.SongRepository
import com.juandev.otobit.domain.repository.TagData
import com.juandev.otobit.domain.repository.TagWriteResult
import com.juandev.otobit.domain.repository.TagWriter
import com.juandev.otobit.domain.repository.summarize
import com.juandev.otobit.domain.repository.tagDataFrom
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TagTarget(val songId: Long, val name: String, val uri: String, val path: String, val data: TagData)

data class TagWriteProgress(val done: Int, val total: Int)

data class TagWriteState(
    /** Set while files are being written. */
    val running: TagWriteProgress? = null,
    val results: List<Pair<Long, TagWriteResult>> = emptyList(),
    val names: Map<Long, String> = emptyMap(),
    /** The batch sheet (progress, then per-file results) is open. */
    val showSheet: Boolean = false,
)

enum class FileWrite { STARTED, WRITTEN, UNTOUCHED }

/**
 * Writes the edited info of songs into their files. Every file is tried first: with the "Media management apps" switch
 * on (or a grant from before) they simply work; the files Android refused are asked for in parts of [CONSENT_BATCH], and
 * the screen turns that [consentRequests] list of URIs into a `MediaStore.createWriteRequest` and answers with [onConsent].
 */
@HiltViewModel
class TagWriteViewModel @Inject constructor(
    private val songs: SongRepository,
    private val metadata: MetadataRepository,
    private val writer: TagWriter,
) : ViewModel() {

    private val _state = MutableStateFlow(TagWriteState())
    val state: StateFlow<TagWriteState> = _state.asStateFlow()

    private val _consent = Channel<List<String>>(Channel.BUFFERED)
    val consentRequests: Flow<List<String>> = _consent.receiveAsFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** Files waiting for the user's answer to the consent request, and the results so far. */
    private var pending: List<TagTarget> = emptyList()
    private val results = linkedMapOf<Long, TagWriteResult>()
    private var onFile: (Long, FileWrite) -> Unit = { _, _ -> }

    /**
     * Writes these songs' edited info, or just their artist with [artistOnly]; songs without edits are skipped.
     * [onFile] is told when a song's file starts being written and how that ended.
     */
    fun saveSongs(ids: List<Long>, showSheet: Boolean = false, artistOnly: Boolean = false, onFile: (Long, FileWrite) -> Unit = { _, _ -> }) {
        // Claim the run atomically, before the suspending lookups, so two rapid calls can't both start a batch.
        if (_state.getAndUpdate { if (it.running != null) it else it.copy(running = TagWriteProgress(0, ids.size)) }.running != null) return
        this.onFile = onFile
        viewModelScope.launch {
            val targets = try {
                ids.mapNotNull { id ->
                    val song = songs.getSongDataById(id) ?: return@mapNotNull null
                    val overlay = metadata.observeOverlay(id).first()
                    val data = tagDataFrom(if (artistOnly) MetadataOverlay(id, artist = overlay?.artist) else overlay) ?: return@mapNotNull null
                    TagTarget(id, song.title, song.uri, song.data, data)
                }
            } catch (e: Throwable) {
                _state.update { it.copy(running = null) }
                throw e
            }
            if (targets.isEmpty()) {
                _state.update { it.copy(running = null) }
                _messages.trySend(summarize(emptyList())); return@launch
            }
            results.clear()
            _state.value = TagWriteState(running = TagWriteProgress(0, targets.size), names = targets.associate { it.songId to it.name }, showSheet = showSheet)
            writeAll(targets, total = targets.size)
            pending = targets.filter { results[it.songId] == TagWriteResult.NoAccess }
            askOrFinish()
        }
    }

    /** Asks for the next part of [pending]: one request with every URI could exceed Binder's 1 MB transaction limit. */
    private fun askOrFinish() {
        if (pending.isEmpty()) finish() else _consent.trySend(pending.take(CONSENT_BATCH).map { it.uri })
    }

    /** Every song that has edited info (Settings > write to files). */
    fun saveAllEdited() {
        viewModelScope.launch { saveSongs(metadata.allOverlays().map { it.songId }, showSheet = true) }
    }

    /** The answer to the last consent request: retry its files and ask for the next part, or give up on all the rest. */
    fun onConsent(granted: Boolean) {
        if (!granted) return failPending("Permission to edit the file wasn't granted")
        val targets = pending.take(CONSENT_BATCH)
        if (targets.isEmpty()) return
        pending = pending.drop(CONSENT_BATCH)
        viewModelScope.launch {
            writeAll(targets, total = results.size)
            askOrFinish()
        }
    }

    /** The consent could not even be requested (no dialog was shown). */
    fun consentUnavailable() = failPending("Couldn't ask for permission")

    private fun failPending(reason: String) {
        val targets = pending
        pending = emptyList()
        if (targets.isEmpty()) return
        targets.forEach { results[it.songId] = TagWriteResult.Failed(reason) }
        finish()
    }

    private suspend fun writeAll(targets: List<TagTarget>, total: Int) {
        for (t in targets) {
            onFile(t.songId, FileWrite.STARTED)
            val result = try {
                writer.write(t.uri, t.path, t.data)
            } catch (e: CancellationException) {
                onFile(t.songId, FileWrite.WRITTEN) // the write itself can't be cut, so it may well have finished
                throw e
            } catch (e: Exception) {
                TagWriteResult.Failed(e.message ?: "Unknown error")
            }
            onFile(t.songId, if (result == TagWriteResult.Ok) FileWrite.WRITTEN else FileWrite.UNTOUCHED)
            results[t.songId] = result
            val done = results.values.count { it != TagWriteResult.NoAccess }
            _state.update { it.copy(running = TagWriteProgress(done, total), results = shown()) }
        }
    }

    /** NoAccess is only a step towards the consent request: it is shown as a failure only if it stays that way. */
    private fun shown() = results.entries.filter { it.value != TagWriteResult.NoAccess }.map { it.key to it.value }

    private fun finish() {
        val final = results.map { (id, r) -> id to if (r == TagWriteResult.NoAccess) TagWriteResult.Failed("No permission") else r }
        _state.update { it.copy(running = null, results = final) }
        _messages.trySend(summarize(final))
    }

    fun dismissSheet() = _state.update { it.copy(showSheet = false) }

    private companion object {
        const val CONSENT_BATCH = 500
    }
}
