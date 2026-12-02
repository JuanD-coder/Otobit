package com.juandev.otobit.presentation.screens.allsongs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.player.MusicPlayer
import com.juandev.otobit.domain.repository.ListeningRepository
import com.juandev.otobit.domain.repository.MetadataRepository
import com.juandev.otobit.domain.repository.SongRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Deletes songs from the device. Android deletes the files itself: the screen turns each [deleteRequests] list of URIs
 * into a `MediaStore.createDeleteRequest` and answers with [onAnswer]. What the app stores about a song is dropped only
 * once the song is really gone from the library.
 */
@HiltViewModel
class SongDeleteViewModel @Inject constructor(
    private val songs: SongRepository,
    private val metadata: MetadataRepository,
    private val listening: ListeningRepository,
    private val player: MusicPlayer,
) : ViewModel() {

    private val _requests = Channel<List<String>>(Channel.BUFFERED)
    val deleteRequests: Flow<List<String>> = _requests.receiveAsFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private var busy = false
    private var total = 0
    /** Not answered yet; the first [BATCH] of them are in the open request. */
    private var waiting: List<SongData> = emptyList()
    private var allowed: List<SongData> = emptyList()

    fun delete(ids: Collection<Long>) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            waiting = ids.mapNotNull { songs.getSongDataById(it) }
            allowed = emptyList()
            total = waiting.size
            askOrFinish()
        }
    }

    fun onAnswer(granted: Boolean) {
        if (granted) {
            allowed = allowed + waiting.take(BATCH)
            waiting = waiting.drop(BATCH)
        } else {
            waiting = emptyList()
        }
        askOrFinish()
    }

    /** The request could not even be shown. */
    fun requestUnavailable() {
        _messages.trySend("Couldn't ask for permission")
        onAnswer(false)
    }

    /** In parts: one request with every URI could exceed Binder's 1 MB transaction limit. */
    private fun askOrFinish() {
        if (waiting.isNotEmpty()) _requests.trySend(waiting.take(BATCH).map { it.uri }) else viewModelScope.launch {
            // The files are gone already: leaving the screen must not leave their data behind.
            withContext(NonCancellable) { finish() }
        }
    }

    private suspend fun finish() {
        try {
            songs.refreshLibrary()
            val gone = allowed.filter { songs.getSongDataById(it.id) == null }
            val forgotten = forget(gone.mapTo(HashSet()) { it.id })
            if (allowed.isNotEmpty()) {
                _messages.trySend(deletedMessage(gone.size, total) + if (forgotten) "" else ". Some saved info couldn't be removed")
            }
        } catch (e: Exception) {
            _messages.trySend("Couldn't refresh the library")
        } finally {
            allowed = emptyList()
            busy = false
        }
    }

    /** One failing step doesn't stop the others; false when any failed. */
    private suspend fun forget(ids: Set<Long>): Boolean {
        // Last first: removing one item shifts the indexes after it.
        val queue = runCatching {
            player.state.value.queue.filter { it.songId in ids }.map { it.index }.sortedDescending().forEach(player::removeQueueItem)
        }
        // ponytail: playlist rows and play history of a deleted song stay; every read joins with songs, so they never show.
        val stored = ids.flatMap { id -> listOf(runCatching { metadata.reset(id) }, runCatching { listening.removeFavorite(id) }) }
        return (stored + queue).all { it.isSuccess }
    }

    private companion object {
        const val BATCH = 500
    }
}

fun deletedMessage(deleted: Int, total: Int): String = when {
    deleted == 0 -> "Nothing was deleted"
    deleted < total -> "Deleted $deleted of $total songs"
    deleted == 1 -> "Song deleted"
    else -> "Deleted $deleted songs"
}
