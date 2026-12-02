package com.juandev.otobit.presentation.screens.artists

import com.juandev.otobit.presentation.screens.metadata.FileWrite
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.artists.DuplicateGroup
import com.juandev.otobit.core.artists.findArtistDuplicates
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class VariantUi(val name: String, val songs: Int, val selected: Boolean)

/** [suggested]: the group has variants that are only one character off (not preselected). */
data class GroupUi(val id: String, val variants: List<VariantUi>, val keep: String, val suggested: Boolean, val canMerge: Boolean)

data class MergeUiState(val groups: List<GroupUi> = emptyList(), val busy: Boolean = false, val notice: MergeNotice? = null)

private data class Edit(val selected: Set<String>? = null, val keep: String? = null)

/**
 * Finds artist names that look like one artist and lets [ArtistMerger] merge them (the files are not touched).
 * Songs already named [GroupUi.keep] are left alone.
 */
@HiltViewModel
class ArtistMergeViewModel internal constructor(
    songs: SongRepository,
    private val merger: ArtistMerger,
    detectOn: CoroutineDispatcher,
) : ViewModel() {

    @Inject
    constructor(songs: SongRepository, merger: ArtistMerger) : this(songs, merger, Dispatchers.Default)

    private val groups = songs.observeSongs()
        .map { list -> list.groupingBy { it.artist }.eachCount() }
        .distinctUntilChanged()
        .map { findArtistDuplicates(it) }
        .flowOn(detectOn)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val duplicateCount: StateFlow<Int> = groups.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val edits = MutableStateFlow<Map<String, Edit>>(emptyMap())
    val state: StateFlow<MergeUiState> = combine(groups, edits, merger.status) { gs, es, status ->
        MergeUiState(gs.map { it.toUi(es[it.id]) }, status.busy, status.notice)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MergeUiState())

    private fun DuplicateGroup.toUi(edit: Edit?): GroupUi {
        val selected = edit?.selected ?: variants.filter { isSafe(it.name) }.map { it.name }.toSet()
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
        val g = current(groupId)?.takeIf { it.canMerge && !state.value.busy } ?: return
        val keep = g.keep.trim()
        merger.merge(g.variants.filter { it.selected && it.name != keep }.map { it.name }.toSet(), keep)
        edits.update { it - groupId }
    }

    fun undo() = merger.undo()

    fun onFile(songId: Long, write: FileWrite) = merger.onFile(songId, write)
}
