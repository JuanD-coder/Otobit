package com.juandev.otobit.presentation.screens.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.R
import com.juandev.otobit.domain.model.LibraryChange
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

internal fun rescanMessage(change: LibraryChange): String = when {
    change.added == 0 && change.removed == 0 -> "No new music. ${songCountLabel(change.total)}"
    change.added == 0 -> "${songCountLabel(change.removed)} gone"
    else -> "${songCountLabel(change.added)} added" + if (change.removed > 0) ", ${change.removed} gone" else ""
}

@HiltViewModel
class RescanViewModel @Inject constructor(private val songs: SongRepository) : ViewModel() {
    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun rescan() {
        if (_scanning.value) return
        _scanning.value = true
        viewModelScope.launch {
            try {
                _messages.trySend(rescanMessage(songs.rescan()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.trySend("Couldn't look for music")
            } finally {
                _scanning.value = false
            }
        }
    }
}

@Composable
internal fun RescanSection(viewModel: RescanViewModel) {
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    Section("Library") {
        Explained(R.drawable.ic_chunky_refresh, "Look for new music", "Goes through the phone and its card for songs that don't show up yet")
        if (scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        else ActionPill("Rescan files", viewModel::rescan)
    }
}
