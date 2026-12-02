package com.juandev.otobit.presentation.screens.artists

import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.Serializable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.CoroutineDispatcher
import java.nio.file.StandardCopyOption
import java.nio.file.Files
import java.io.IOException
import java.io.File
import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import com.juandev.otobit.presentation.screens.metadata.FileWrite
import kotlinx.coroutines.flow.update
import com.juandev.otobit.core.player.songCountLabel
import com.juandev.otobit.domain.model.MetadataField
import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.repository.MetadataRepository
import com.juandev.otobit.domain.repository.SongRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** [songIds] are the songs Undo still covers, which are also the ones not written to their files. */
data class MergeNotice(val text: String, val songIds: List<Long>) {
    val undoable: Boolean get() = songIds.isNotEmpty()
}

data class MergeStatus(val busy: Boolean = false, val notice: MergeNotice? = null)

/** What a merged song had before, to put it back: its artist override and whether that was locked. */
@Serializable
private data class Undo(val songId: Long, val merged: String, val artist: String?, val locked: Boolean)

@Serializable
private data class Merge(val id: Long, val keep: String, val songs: List<Undo>)

/**
 * Merges artist names by saving a manual artist override on each song, and puts the last merges back, newest first.
 * It outlives the Artists screen: leaving it neither stops a merge halfway nor forgets how to undo it. What can be
 * undone is kept in [file], so it also outlives the app.
 */
@Singleton
class ArtistMerger internal constructor(
    private val songs: SongRepository,
    private val metadata: MetadataRepository,
    private val scope: CoroutineScope,
    private val file: File,
    private val io: CoroutineDispatcher,
) {
    @Inject
    constructor(songs: SongRepository, metadata: MetadataRepository, @ApplicationContext context: Context) : this(
        songs, metadata, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        File(context.filesDir, "artist_merges.json"), Dispatchers.IO,
    )

    private val _status = MutableStateFlow(MergeStatus())
    val status: StateFlow<MergeStatus> = _status.asStateFlow()

    /** Oldest first. Changed on the main thread only, like everything else here. */
    @Volatile private var history: List<Merge> = emptyList()
    private val storing = Mutex()
    private var text = ""
    /** The merge [text] is about. */
    private var told = NONE
    private var written = 0
    private var running = false
    /** Songs whose file is being written right now: Undo waits for them, also when the screen that asked is gone. */
    @Volatile private var writing: Set<Long> = emptySet()

    init {
        start {
            history = withContext(io) { runCatching { Json.decodeFromString<List<Merge>>(file.readText()) }.getOrDefault(emptyList()) }
            history.lastOrNull()?.let { told = it.id; "Last merge: ${songCountLabel(it.songs.size)} into ${it.keep}" }
        }
    }

    /** Claims the run before any suspending work, so a double tap can't start two. Null tells nothing. */
    private fun start(block: suspend () -> String?) {
        if (_status.value.busy) return
        running = true
        _status.update { it.copy(busy = true) }
        scope.launch {
            val said = block()
            running = false
            if (said == null) _status.update { it.copy(busy = false) } else { text = said; publish() }
        }
    }

    private fun publish() {
        val next = history.lastOrNull()
        val covered = next?.id == told
        val files = when {
            written == 0 -> ""
            !covered -> ". The music files were changed too, so this can't be undone here"
            else -> ". ${if (written == 1) "1 music file was" else "$written music files were"} changed too; Undo covers the rest"
        }
        val older = if (next != null && !covered) ". Undo still applies to the merge into ${next.keep}" else ""
        _status.value = MergeStatus(running || writing.isNotEmpty(), MergeNotice(text + files + older, next?.songs.orEmpty().map { it.songId }))
    }

    /** Stores what can be undone, without the songs whose file is being written: the app could close before that ends. */
    private suspend fun store() = withContext(io) {
        storing.withLock {
            val kept = history.map { m -> m.copy(songs = m.songs.filter { it.songId !in writing }) }.filter { it.songs.isNotEmpty() }
            try {
                val part = File(file.path + ".part")
                part.writeText(Json.encodeToString(kept))
                Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (e: IOException) {
                e.printStackTrace() // Undo still works until the app closes
            }
        }
    }

    /** Gives the songs of every artist in [from] the artist [keep]. */
    fun merge(from: Set<String>, keep: String) = start {
        val before = history
        val id = (before.maxOfOrNull { it.id } ?: NONE) + 1
        val planned = mutableListOf<Undo>()
        var failed = 0
        val targets = try { songs.observeSongs().first().filter { it.artist in from } } catch (e: Exception) { null }
        for (song in targets.orEmpty()) try {
            if (songs.getSongDataById(song.id) == null) continue // deleted meanwhile
            val old = metadata.observeOverlay(song.id).first()
            planned += Undo(song.id, keep, old?.artist, old != null && MetadataField.ARTIST in old.lockedFields)
        } catch (e: Exception) {
            failed++
        }
        // Stored before anything changes: the app could be closed halfway.
        if (planned.isNotEmpty()) { history = (before + Merge(id, keep, planned)).takeLast(MAX_MERGES); store() }
        val done = planned.filter { undo ->
            try { metadata.save(MetadataOverlay(undo.songId, artist = keep), manual = true); true } catch (e: Exception) { failed++; false }
        }
        if (done.isEmpty()) history = before
        else if (done.size < planned.size) history = history.map { if (it.id == id) it.copy(songs = done) else it }
        if (done.size < planned.size) store()
        told = if (done.isEmpty()) NONE else id
        written = 0
        when {
            targets == null -> "Couldn't read the library"
            done.isEmpty() && failed == 0 -> "Nothing to merge"
            failed == 0 -> "Merged ${songCountLabel(done.size)} into $keep"
            else -> "Merged ${done.size} of ${done.size + failed} songs into $keep; $failed couldn't be changed"
        }
    }

    /** Puts back what the last merge changed, except songs whose artist was edited since. Failed ones can be tried again. */
    fun undo() {
        val merge = history.lastOrNull() ?: return
        start {
            var restored = 0
            var edited = 0
            val failed = mutableListOf<Undo>()
            for (u in merge.songs) try {
                if (metadata.restoreArtist(u.songId, u.merged, u.artist, u.locked)) restored++ else edited++
            } catch (e: Exception) {
                failed += u
            }
            history = history.dropLast(1) + listOfNotNull(merge.copy(songs = failed).takeIf { failed.isNotEmpty() })
            store()
            told = if (failed.isEmpty()) NONE else merge.id
            written = 0
            "Restored ${songCountLabel(restored)}" +
                (if (edited > 0) "; $edited ${if (edited == 1) "was" else "were"} edited since and left alone" else "") +
                (if (failed.isNotEmpty()) "; ${failed.size} couldn't be restored" else "")
        }
    }

    /** A written file has the merged artist too, and Undo doesn't change files: that song leaves it. */
    fun onFile(songId: Long, write: FileWrite) {
        writing = if (write == FileWrite.STARTED) writing + songId else writing - songId
        if (write == FileWrite.WRITTEN && history.any { m -> m.songs.any { it.songId == songId } }) {
            written++
            history = history.map { m -> m.copy(songs = m.songs.filter { it.songId != songId }) }.filter { it.songs.isNotEmpty() }
        }
        publish()
        scope.launch { store() }
    }

    private companion object {
        const val NONE = 0L
        const val MAX_MERGES = 20
    }
}
