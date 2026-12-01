package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.SongData
import kotlinx.coroutines.flow.Flow

interface SongRepository {

    /** Library as stored locally; emits again after every [refreshLibrary]. */
    fun observeSongs(): Flow<List<SongData>>

    /** Re-reads MediaStore and syncs the local library with it. */
    suspend fun refreshLibrary()

    suspend fun getSongDataById(songId: Long): SongData?

}
