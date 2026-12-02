package com.juandev.otobit.domain.repository

import com.juandev.otobit.domain.model.LibraryChange
import com.juandev.otobit.domain.model.Album
import com.juandev.otobit.domain.model.Artist
import com.juandev.otobit.domain.model.SongData
import kotlinx.coroutines.flow.Flow

interface SongRepository {

    /** Library as stored locally; emits again after every [refreshLibrary]. */
    fun observeSongs(): Flow<List<SongData>>

    /** Re-reads MediaStore and syncs the local library with it. */
    suspend fun refreshLibrary(): LibraryChange

    /** Has the system look for music files it doesn't know yet, then [refreshLibrary]. Takes a while. */
    suspend fun rescan(): LibraryChange

    suspend fun getSongDataById(songId: Long): SongData?

    fun observeArtists(): Flow<List<Artist>>

    fun observeAlbums(): Flow<List<Album>>

    fun observeSongsByArtist(artist: String): Flow<List<SongData>>

    fun observeSongsByAlbum(albumId: Long): Flow<List<SongData>>

}
