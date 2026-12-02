package com.juandev.otobit.presentation.screens.playlist

import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.core.playlist.PlaylistEntry
import com.juandev.otobit.core.playlist.matchPlaylist
import com.juandev.otobit.core.playlist.readPlaylist
import com.juandev.otobit.core.playlist.writePlaylist
import com.juandev.otobit.data.audio.AudioFingerprinter
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.PlaylistFiles
import com.juandev.otobit.domain.repository.PlaylistRepository
import com.juandev.otobit.domain.repository.SongRepository
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A playlist on its way to or from a file. */
data class Transfer(val exporting: Boolean, val done: Int = 0, val total: Int = 0)

fun importedMessage(found: Int, missing: Int): String =
    "Imported ${songCountLabel(found)}" + when (missing) { 0 -> ""; 1 -> ". 1 isn't in your library"; else -> ". $missing aren't in your library" }

/** Writes playlists to M3U8 files and makes playlists out of them. */
@HiltViewModel
class PlaylistTransferViewModel(
    private val songs: SongRepository,
    private val playlists: PlaylistRepository,
    private val files: PlaylistFiles,
    private val fingerprinter: AudioFingerprinter,
    private val work: CoroutineDispatcher,
) : ViewModel() {

    @Inject
    constructor(songs: SongRepository, playlists: PlaylistRepository, files: PlaylistFiles, fingerprinter: AudioFingerprinter) :
        this(songs, playlists, files, fingerprinter, Dispatchers.Default)

    private val _transfer = MutableStateFlow<Transfer?>(null)
    /** Null while nothing is being read or written. */
    val transfer: StateFlow<Transfer?> = _transfer
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()
    private var job: Job? = null
    @Volatile private var skipping = false

    /** The rest of an export goes without fingerprints. */
    fun skip() { skipping = true }

    fun cancel() { job?.cancel() }

    fun export(playlistId: Long, uri: String) = run(Transfer(exporting = true), "Couldn't write the file") {
        val name = playlists.observePlaylists().first().find { it.id == playlistId }?.name ?: "Playlist"
        val list = playlists.observeSongs(playlistId).first()
        _transfer.update { it?.copy(total = list.size) }
        val entries = list.mapIndexed { i, song ->
            progress(i)
            PlaylistEntry.of(song, if (skipping) null else fingerprintOf(song))
        }
        files.write(uri, writePlaylist(name, entries))
        _messages.trySend("Exported ${songCountLabel(list.size)}")
    }

    fun import(uri: String) = run(Transfer(exporting = false), "Couldn't read the file") {
        val (fileName, text) = files.read(uri)
        val file = withContext(work) { readPlaylist(text, fileName) }
        _transfer.update { it?.copy(total = file.entries.size) }
        val found = withContext(work) { matchPlaylist(file.entries, songs.observeSongs().first(), ::fingerprintOf, ::progress) }
        when {
            file.entries.isEmpty() -> _messages.trySend("This file isn't a playlist")
            found.isEmpty() -> _messages.trySend("None of these songs are in your library")
            else -> {
                val id = playlists.create(file.name)
                found.forEach { playlists.addSong(id, it.id) }
                _messages.trySend(importedMessage(found.size, file.entries.size - found.size))
            }
        }
    }

    private fun progress(done: Int) = _transfer.update { it?.copy(done = done) }

    /** Null for a song whose file can't be decoded. */
    private suspend fun fingerprintOf(song: SongData): String? = try {
        fingerprinter.fingerprint(song.uri)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun run(start: Transfer, failure: String, block: suspend () -> Unit) {
        if (_transfer.value != null) return
        skipping = false
        _transfer.value = start
        job = viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.trySend(failure)
            } finally {
                _transfer.value = null
            }
        }
    }
}

/** Opens the system's file pickers for playlists. */
class PlaylistPickers(val export: (id: Long, name: String) -> Unit, val import: () -> Unit)

@Composable
fun rememberPlaylistPickers(viewModel: PlaylistTransferViewModel): PlaylistPickers {
    var exporting by rememberSaveable { mutableStateOf<Long?>(null) }
    // The type this phone gives to .m3u8: with any other the picker changes the extension.
    val type = remember { MimeTypeMap.getSingleton().getMimeTypeFromExtension("m3u8") ?: "application/octet-stream" }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(type)) { uri ->
        val id = exporting
        exporting = null
        if (uri != null && id != null) viewModel.export(id, uri.toString())
    }
    // Any type: phones disagree on what an .m3u8 is.
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) viewModel.import(uri.toString()) }
    return remember(create, open) {
        PlaylistPickers(
            export = { id, name -> exporting = id; create.launch(playlistFileName(name)) },
            import = { open.launch(arrayOf("*/*")) },
        )
    }
}

internal fun playlistFileName(name: String): String =
    name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_").trim().trim('.').take(80).ifBlank { "Playlist" } + ".m3u8"

/** Shown while a file is read or written. */
@Composable
fun PlaylistTransferDialog(viewModel: PlaylistTransferViewModel) {
    val transfer = viewModel.transfer.collectAsStateWithLifecycle().value ?: return
    OtobitDialog(
        onDismissRequest = {},
        title = if (transfer.exporting) "Exporting playlist" else "Importing playlist",
        dismissButton = {
            TextButton(onClick = if (transfer.exporting) viewModel::skip else viewModel::cancel) { Text(if (transfer.exporting) "Skip fingerprints" else "Cancel") }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (transfer.exporting) "Listening to each song, so it can be found on another phone even with another name." else "Looking for the songs in your library.")
            if (transfer.total == 0) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress = { transfer.done / transfer.total.toFloat() }, modifier = Modifier.fillMaxWidth())
            if (transfer.total > 0) Text("${transfer.done + 1} of ${transfer.total}")
        }
    }
}
