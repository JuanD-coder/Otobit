package com.juandev.otobit.presentation.screens.settings

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.R
import com.juandev.otobit.domain.repository.BackupException
import com.juandev.otobit.domain.repository.BackupInfo
import com.juandev.otobit.domain.repository.BackupRepository
import com.juandev.otobit.presentation.ui.components.OtobitDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

@HiltViewModel
class BackupViewModel @Inject constructor(private val backups: BackupRepository) : ViewModel() {
    private val _working = MutableStateFlow<String?>(null)
    /** What is being done, or null. */
    val working: StateFlow<String?> = _working
    private val _pending = MutableStateFlow<BackupInfo?>(null)
    /** The backup that waits for the user to confirm it. */
    val pending: StateFlow<BackupInfo?> = _pending
    private var uri: String? = null
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun create(uri: String) = run("Saving backup", "Couldn't save the backup") {
        backups.create(uri)
        _messages.trySend("Backup saved")
    }

    fun inspect(uri: String) = run("Reading backup", "Couldn't read the backup") {
        _pending.value = backups.inspect(uri)
        this.uri = uri
    }

    fun cancel() {
        _pending.value = null
        uri = null
    }

    fun confirm() {
        val from = uri ?: return
        cancel()
        run("Restoring backup", "Couldn't restore the backup") { _messages.trySend(restoredMessage(backups.restore(from))) }
    }

    private fun run(what: String, failure: String, block: suspend () -> Unit) {
        if (_working.value != null) return
        _working.value = what
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                _messages.trySend(e.message!!)
            } catch (e: Exception) {
                _messages.trySend(failure)
            } finally {
                _working.value = null
            }
        }
    }
}

private fun restoredMessage(missing: Int) =
    "Backup restored" + when (missing) { 0 -> ""; 1 -> ". 1 song isn't in your library"; else -> ". $missing songs aren't in your library" }

internal fun backupFileName(now: Long, zone: TimeZone = TimeZone.getDefault()): String =
    "otobit-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }.format(Date(now)) + ".zip"

@Composable
internal fun BackupPage(viewModel: BackupViewModel) {
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { if (it != null) viewModel.create(it.toString()) }
    // Any type: phones disagree on what a .zip is.
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) viewModel.inspect(it.toString()) }
    Section("Save a copy") {
        Explained(R.drawable.ic_chunky_export, "Create a backup", "Playlists, favorites, listening time, lyrics, edited info, pictures and settings, in one file. Keep it outside this phone")
        ActionPill("Create backup") { create.launch(backupFileName(System.currentTimeMillis())) }
    }
    Section("Bring it back") {
        Explained(R.drawable.ic_chunky_import, "Restore a backup", "Songs are found by their file or by how they look, also on another phone")
        ActionPill("Restore backup") { open.launch(arrayOf("*/*")) }
    }
    Section("Not in a backup") {
        Explained(R.drawable.ic_chunky_info, "Music files and keys", "Copy your music yourself. Spotify and AcoustID keys never leave this phone: set them again")
    }
}

@Composable
internal fun Explained(icon: Int, title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBubble(icon)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ActionPill(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { Pill(label, Modifier.weight(1f), selected = true, onClick = onClick) }
}

/** Asks before a restore, and stays in front while one runs. */
@Composable
internal fun BackupDialogs(viewModel: BackupViewModel) {
    val working by viewModel.working.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val info = pending
    working?.let { what -> OtobitDialog(onDismissRequest = {}, title = what) { LinearProgressIndicator(Modifier.fillMaxWidth()) } }
    if (info != null && working == null) {
        val day = DateUtils.formatDateTime(LocalContext.current, info.createdAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME)
        OtobitDialog(
            onDismissRequest = viewModel::cancel,
            title = "Restore this backup?",
            confirmButton = { Button(onClick = viewModel::confirm) { Text("Replace and restore") } },
            dismissButton = { TextButton(onClick = viewModel::cancel) { Text("Cancel") } },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("From $day", fontWeight = FontWeight.Bold)
                Text("Playlists: ${info.playlists} · Favorites: ${info.favorites} · Edited songs: ${info.edited} · Plays: ${info.plays}")
                Text("It replaces what Otobit has now, and that can't be undone. Your music files don't change.")
            }
        }
    }
}
