package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.MetadataOverlay
import kotlinx.coroutines.flow.Flow
import java.io.File

interface MetadataRepository {

    fun observeOverlay(songId: Long): Flow<MetadataOverlay?>

    /**
     * Merges [patch] into the song's overlay (see `merged`): a manual save locks the fields it sets,
     * an automatic one skips locked fields.
     */
    suspend fun save(patch: MetadataOverlay, manual: Boolean)

    /** Deletes the song's overlay and its cover file. */
    suspend fun reset(songId: Long)

    /** Copies [image] atomically to `covers/<songId>.jpg` in app storage and sets it as a manual cover. */
    suspend fun setCoverFromFile(songId: Long, image: File)
}
