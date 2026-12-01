package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.MetadataOverlay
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
}
