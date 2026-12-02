package com.juandev.otobit.presentation.screens.artists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.artists.DuplicateGroup
import com.juandev.otobit.core.artists.artistDuplicateKey
import com.juandev.otobit.core.artists.findArtistDuplicates
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.repository.MetadataRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VariantUi(val name: String, val songs: Int, val selected: Boolean)

/** [suggested]: the group has variants that are only one character off (not preselected). */
data class GroupUi(val id: String, val variants: List<VariantUi>, val keep: String, val suggested: Boolean, val canMerge: Boolean)

/** [songIds] are the songs the last merge changed; [undoable] while Undo still applies. */
data class MergeNotice(val text: String, val songIds: List<Long>, val undoable: Boolean)

data class MergeUiState(val groups: List<GroupUi> = emptyList(), val busy: Boolean = false, val notice: MergeNotice? = null)

private data class Edit(val selected: Set<String>? = null, val keep: String? = null)

/** What a merged song had before, to put it back: its artist override and whether that was locked. */
private data class Undo(val songId: Long, val merged: String, val artist: String?, val locked: Boolean)

/**
 * Finds artist names that look like one artist and merges them by saving a manual artist override on each song
 * (reversible with [undo]; the files are not touched). Songs already named [GroupUi.keep] are left alone.
 */
@HiltViewModel
class ArtistMergeViewModel @Inject constructor(
    private val songs: SongRepository,
    private val metadata: MetadataRepository,
) : ViewModel() {

    // ponytail: recomputed on the caller's thread on every library change; 5,000 artists take milliseconds.
    private val groups = songs.observeSongs()
        .map { list -> list.groupingBy { it.artist }.eachCount() }
        .distinctUntilChanged()
        .map { findArtistDuplicates(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val duplicateCount: StateFlow<Int> = groups.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val edits = MutableStateFlow<Map<String, Edit>>(emptyMap())
    private val status = MutableStateFlow(false to null as MergeNotice?)
    private var lastMerge: List<Undo> = emptyList()

    val state: StateFlow<MergeUiState> = combine(groups, edits, status) { gs, es, (busy, notice) ->
        MergeUiState(gs.map { it.toUi(es[it.id]) }, busy, notice)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MergeUiState())

    private fun DuplicateGroup.toUi(edit: Edit?): GroupUi {
        val selected = edit?.selected ?: variants.filter { artistDuplicateKey(it.name) == keepKey }.map { it.name }.toSet()
        val name = edit?.keep ?: keep
        val valid = name.isNotBlank() && name.trim() != "<unknown>"
        return GroupUi(
            id, variants.map { VariantUi(it.name, it.songs, it.name in selected) }, name, !strong,
            canMerge = valid && selected.any { it != name.trim() },
        )
    }

    private fun current(id: String) = state.value.groups.find { it.id == id }

    fun toggle(groupId: String, name: String) {
        val g = current(groupId) ?: return
        val now = g.variants.filter { it.selected }.map { it.name }.toSet()
        edits.update { it + (groupId to (it[groupId] ?: Edit()).copy(selected = if (name in now) now - name else now + name)) }
    }

    fun setKeep(groupId: String, name: String) {
        val g = current(groupId) ?: return
        val selected = g.variants.filter { it.selected }.map { it.name }.toSet()
        edits.update { it + (groupId to (it[groupId] ?: Edit()).copy(selected = selected, keep = name)) }
    }

    fun merge(groupId: String) {
        val g = current(groupId)?.takeIf { it.canMerge } ?: return
        // Claim the run before the suspending work, so a double tap can't merge twice.
        if (status.getAndUpdate { true to it.second }.first) return
        val keep = g.keep.trim()
        val from = g.variants.filter { it.selected && it.name != keep }.map { it.name }.toSet()
        viewModelScope.launch {
            val done = mutableListOf<Undo>(); var failed = 0
            try {
                for (song in songs.observeSongs().first().filter { it.artist in from }) {
                    try {
                        if (songs.getSongDataById(song.id) == null) continue      // deleted meanwhile
                        val before = metadata.observeOverlay(song.id).first()
                        metadata.save(MetadataOverlay(song.id, artist = keep), manual = true)
                        done += Undo(song.id, keep, before?.artist, before != null && MetadataField.ARTIST in before.lockedFields)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed++
                    }
                }
            } finally {
                lastMerge = done
                val text = when {
                    done.isEmpty() && failed == 0 -> "Nothing to merge"
                    failed == 0 -> "Merged ${songCountLabel(done.size)} into $keep"
                    else -> "Merged ${done.size} of ${done.size + failed} songs into $keep; $failed couldn't be changed"
                }
                status.value = false to MergeNotice(text, done.map { it.songId }, undoable = done.isNotEmpty())
                edits.update { it - groupId }
            }
        }
    }

    /** Puts back what the last merge changed, except songs whose artist was edited since. */
    fun undo() {
        val batch = lastMerge.takeIf { it.isNotEmpty() } ?: return
        if (status.getAndUpdate { true to it.second }.first) return
        lastMerge = emptyList()
        viewModelScope.launch {
            var restored = 0; var edited = 0; var failed = 0
            try {
                for (u in batch) try {
                    if (metadata.restoreArtist(u.songId, u.merged, u.artist, u.locked)) restored++ else edited++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed++
                }
            } finally {
                val text = "Restored ${songCountLabel(restored)}" +
                    (if (edited > 0) "; $edited ${if (edited == 1) "was" else "were"} edited since and left alone" else "") +
                    (if (failed > 0) "; $failed couldn't be restored" else "")
                status.value = false to MergeNotice(text, emptyList(), undoable = false)
            }
        }
    }
}
