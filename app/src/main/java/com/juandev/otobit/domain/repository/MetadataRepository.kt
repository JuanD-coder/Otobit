package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.MetadataOverlay
import com.juandev.otobit.domain.model.MetadataOverlay.Companion.SOURCE_MANUAL
import kotlinx.coroutines.flow.Flow
import java.io.File

interface MetadataRepository {

    fun observeOverlay(songId: Long): Flow<MetadataOverlay?>

    /** Every stored overlay (the songs with edited info). */
    suspend fun allOverlays(): List<MetadataOverlay>

    /**
     * Merges [patch] into the song's overlay (see `merged`): a manual save locks the fields it sets,
     * an automatic one skips locked fields.
     */
    suspend fun save(patch: MetadataOverlay, manual: Boolean)

    /** Deletes the song's overlay and its cover file. */
    suspend fun reset(songId: Long)

    /** Drops only the cover override: deletes the cover files, nulls the path and unlocks the cover. Other fields stay. */
    suspend fun clearCover(songId: Long)

    /** Replaces the locked fields (a lock toggled by hand); creates an empty overlay when the song has none. */
    suspend fun setLockedFields(songId: Long, locked: Set<com.juandev.otobit.domain.model.MetadataField>)

    /** Copies [image] atomically to `covers/<songId>.jpg` in app storage and sets it as a manual cover. */
    suspend fun setCoverFromFile(songId: Long, image: File)

    /**
     * Undo of an artist change: only if the song's artist override still is [expected], sets it back to [artist]
     * (null = no override) and its lock to [locked]; an overlay left with nothing is deleted. Other fields stay.
     * Returns false (and changes nothing) when the song has no overlay or was edited since.
     */
    suspend fun restoreArtist(songId: Long, expected: String, artist: String?, locked: Boolean): Boolean
}

/** What [MetadataRepository.restoreArtist] stores: null when it does not apply, an empty overlay when nothing is left. */
fun MetadataOverlay?.withArtistRestored(expected: String, artist: String?, locked: Boolean, now: Long): MetadataOverlay? {
    if (this == null || this.artist != expected) return null
    val field = com.juandev.otobit.domain.model.MetadataField.ARTIST
    return copy(artist = artist, lockedFields = if (locked) lockedFields + field else lockedFields - field, updatedAt = now)
}

fun MetadataOverlay.hasNothing(): Boolean = copy(source = SOURCE_MANUAL, updatedAt = 0L) == MetadataOverlay(songId)

