package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.domain.model.SongData
import kotlinx.coroutines.flow.Flow

interface PlaylistRepository {
    fun observePlaylists(): Flow<List<Playlist>>
    fun observeSongs(playlistId: Long): Flow<List<SongData>>

    /** Returns the new playlist's id. */
    suspend fun create(name: String): Long
    suspend fun delete(playlistId: Long)
    suspend fun addSong(playlistId: Long, songId: Long)
    suspend fun removeSong(playlistId: Long, songId: Long)
}
