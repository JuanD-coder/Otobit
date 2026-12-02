package com.juandev.otobit.presentation.screens.artists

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
private data class Undo(val songId: Long, val merged: String, val artist: String?, val locked: Boolean)

/**
 * Merges artist names by saving a manual artist override on each song, and puts the last merge back. It outlives the
 * Artists screen: leaving it neither stops a merge halfway nor forgets how to undo it.
 * ponytail: the undo of the last merge lives in memory, until the app's process ends.
 */
@Singleton
class ArtistMerger internal constructor(
    private val songs: SongRepository,
    private val metadata: MetadataRepository,
    private val scope: CoroutineScope,
) {
    @Inject
    constructor(songs: SongRepository, metadata: MetadataRepository) :
        this(songs, metadata, CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))

    private val _status = MutableStateFlow(MergeStatus())
    val status: StateFlow<MergeStatus> = _status.asStateFlow()

    /** Main thread only, like everything else here. */
    private var lastMerge: List<Undo> = emptyList()
    private var text = ""
    private var written = 0
    private var running = false
    /** Songs whose file is being written right now: Undo waits for them, also when the screen that asked is gone. */
    private val writing = mutableSetOf<Long>()

    /** Claims the run before any suspending work, so a double tap can't start two. */
    private fun start(block: suspend () -> String) {
        if (_status.value.busy) return
        running = true
        _status.update { it.copy(busy = true) }
        scope.launch {
            text = block()
            running = false
            publish()
        }
    }

    private fun publish() {
        val files = when {
            written == 0 -> ""
            lastMerge.isEmpty() -> ". The music files were changed too, so this can't be undone here"
            else -> ". ${if (written == 1) "1 music file was" else "$written music files were"} changed too; Undo covers the rest"
        }
        _status.value = MergeStatus(running || writing.isNotEmpty(), MergeNotice(text + files, lastMerge.map { it.songId }))
    }

    /** Gives the songs of every artist in [from] the artist [keep]. */
    fun merge(from: Set<String>, keep: String) = start {
        val done = mutableListOf<Undo>()
        var failed = 0
        val targets = try { songs.observeSongs().first().filter { it.artist in from } } catch (e: Exception) { null }
        for (song in targets.orEmpty()) try {
            if (songs.getSongDataById(song.id) == null) continue // deleted meanwhile
            val before = metadata.observeOverlay(song.id).first()
            metadata.save(MetadataOverlay(song.id, artist = keep), manual = true)
            done += Undo(song.id, keep, before?.artist, before != null && MetadataField.ARTIST in before.lockedFields)
        } catch (e: Exception) {
            failed++
        }
        val result = when {
            targets == null -> "Couldn't read the library"
            done.isEmpty() && failed == 0 -> "Nothing to merge"
            failed == 0 -> "Merged ${songCountLabel(done.size)} into $keep"
            else -> "Merged ${done.size} of ${done.size + failed} songs into $keep; $failed couldn't be changed"
        }
        if (done.isNotEmpty()) { lastMerge = done; written = 0 }
        if (done.isEmpty() && lastMerge.isNotEmpty()) "$result. Undo still applies to the merge into ${lastMerge.first().merged}" else result
    }

    /** Puts back what the last merge changed, except songs whose artist was edited since. Failed ones can be tried again. */
    fun undo() {
        val batch = lastMerge.takeIf { it.isNotEmpty() } ?: return
        start {
            var restored = 0
            var edited = 0
            val failed = mutableListOf<Undo>()
            for (u in batch) try {
                if (metadata.restoreArtist(u.songId, u.merged, u.artist, u.locked)) restored++ else edited++
            } catch (e: Exception) {
                failed += u
            }
            lastMerge = failed
            written = 0
            "Restored ${songCountLabel(restored)}" +
                (if (edited > 0) "; $edited ${if (edited == 1) "was" else "were"} edited since and left alone" else "") +
                (if (failed.isNotEmpty()) "; ${failed.size} couldn't be restored" else "")
        }
    }

    /** A written file has the merged artist too, and Undo doesn't change files: that song leaves it. */
    fun onFile(songId: Long, write: FileWrite) {
        if (write == FileWrite.STARTED) writing += songId else writing -= songId
        if (write == FileWrite.WRITTEN) {
            val left = lastMerge.filter { it.songId != songId }
            if (left.size < lastMerge.size) written++
            lastMerge = left
        }
        publish()
    }
}
