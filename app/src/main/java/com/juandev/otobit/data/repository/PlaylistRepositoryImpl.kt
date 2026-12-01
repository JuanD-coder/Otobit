package com.juandev.otobit.data.repository

import com.juandev.otobit.data.local.db.PlaylistDao
import com.juandev.otobit.data.local.db.PlaylistEntity
import com.juandev.otobit.data.local.db.toSongData
import com.juandev.otobit.domain.model.Playlist
import com.juandev.otobit.domain.model.SongData
import com.juandev.otobit.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class PlaylistRepositoryImpl @Inject constructor(
    private val playlistDao: PlaylistDao,
) : PlaylistRepository {

    override fun observePlaylists(): Flow<List<Playlist>> = playlistDao.observePlaylists().map { rows ->
        rows.map { Playlist(it.id, it.name, it.songCount) }
    }

    override fun observeSongs(playlistId: Long): Flow<List<SongData>> =
        playlistDao.observeSongs(playlistId).map { songs -> songs.map { it.toSongData() } }

    override suspend fun create(name: String): Long =
        playlistDao.insertPlaylist(PlaylistEntity(name = name.trim(), createdAt = System.currentTimeMillis()))

    override suspend fun delete(playlistId: Long) = playlistDao.deletePlaylist(playlistId)

    override suspend fun addSong(playlistId: Long, songId: Long) = playlistDao.addSong(playlistId, songId)

    override suspend fun removeSong(playlistId: Long, songId: Long) = playlistDao.removeSong(playlistId, songId)
}
