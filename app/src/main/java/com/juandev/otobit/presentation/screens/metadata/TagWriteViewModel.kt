package com.juandev.otobit.presentation.screens.metadata

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

/**
 * Writes the edited info of songs into their files. Every file is tried first: with the "Media management apps" switch
 * on (or a grant from before) they simply work; the files Android refused are collected into one consent request, and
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

    /** Writes these songs' edited info; songs without edits are skipped. */
    fun saveSongs(ids: List<Long>, showSheet: Boolean = false) {
        // Claim the run atomically, before the suspending lookups, so two rapid calls can't both start a batch.
        if (_state.getAndUpdate { if (it.running != null) it else it.copy(running = TagWriteProgress(0, ids.size)) }.running != null) return
        viewModelScope.launch {
            val targets = try {
                ids.mapNotNull { id ->
                    val song = songs.getSongDataById(id) ?: return@mapNotNull null
                    val data = tagDataFrom(metadata.observeOverlay(id).first()) ?: return@mapNotNull null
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
            val blocked = targets.filter { results[it.songId] == TagWriteResult.NoAccess }
            if (blocked.isEmpty()) finish() else {
                pending = blocked
                _consent.trySend(blocked.map { it.uri })
            }
        }
    }

    /** Every song that has edited info (Settings > write to files). */
    fun saveAllEdited() {
        viewModelScope.launch { saveSongs(metadata.allOverlays().map { it.songId }, showSheet = true) }
    }

    /** The answer to the last consent request: retry the refused files, or give up on them. */
    fun onConsent(granted: Boolean) {
        val targets = pending
        pending = emptyList()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            if (granted) writeAll(targets, total = results.size) else targets.forEach {
                results[it.songId] = TagWriteResult.Failed("Permission to edit the file wasn't granted")
            }
            finish()
        }
    }

    /** The consent could not even be requested (no dialog was shown). */
    fun consentUnavailable() {
        val targets = pending
        pending = emptyList()
        targets.forEach { results[it.songId] = TagWriteResult.Failed("Couldn't ask for permission") }
        finish()
    }

    private suspend fun writeAll(targets: List<TagTarget>, total: Int) {
        for (t in targets) {
            results[t.songId] = try {
                writer.write(t.uri, t.path, t.data)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TagWriteResult.Failed(e.message ?: "Unknown error")
            }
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
}
