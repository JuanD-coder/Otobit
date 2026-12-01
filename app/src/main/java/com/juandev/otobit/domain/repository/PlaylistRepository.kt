package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.domain.model.SongData
import kotlinx.coroutines.flow.Flow

interface PlaylistRepository {
    fun observePlaylists(): Flow<List<Playlist>>
    fun observeSongs(playlistId: Long): Flow<List<SongData>>

    /** Returns the new playlist's id. */
    suspend fun create(name: String): Long
    /** Deletes the playlist and its copied cover file. */
    suspend fun delete(playlistId: Long)
    suspend fun rename(playlistId: Long, name: String)

    /** Stores the cover fields as given: an image path, a pattern seed, or both null for the collage. */
    suspend fun setCover(playlistId: Long, coverUri: String?, coverPattern: Int?)

    /** Copies the picked image into app storage (the picker's URI grant is temporary), then uses it as cover. */
    suspend fun setCoverImage(playlistId: Long, sourceUri: String)

    /** Rewrites positions so [songIds] come out in that order. */
    suspend fun reorder(playlistId: Long, songIds: List<Long>)
    suspend fun addSong(playlistId: Long, songId: Long)
    suspend fun removeSong(playlistId: Long, songId: Long)
}
